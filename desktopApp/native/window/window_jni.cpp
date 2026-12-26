#define _WIN32_WINNT 0x0A00
#include <jni.h>

#define NOMINMAX
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <audioclient.h>
#include <cfgmgr32.h>
#include <devicetopology.h>
#include <devpropdef.h>
#include <dwmapi.h>
#include <endpointvolume.h>
// MSVC does not pull in DEFINE_PROPERTYKEY on its own; MinGW does.
#include <propkeydef.h>
#include <functiondiscoverykeys_devpkey.h>
#include <mmdeviceapi.h>
#include <propvarutil.h>
#include <shobjidl.h>
#include <windowsx.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cwchar>
#include <cwctype>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>
#include "exclusive_pcm.h"

namespace {

HWND g_window = nullptr;
WNDPROC g_original_proc = nullptr;

// The style and rectangle the window had before it went borderless fullscreen, kept so exiting can
// put the caption window back exactly where it was.
LONG_PTR g_fullscreen_style = 0;
RECT g_fullscreen_rect{};
bool g_fullscreen_active = false;
// The oversized monitor rectangle fullscreen is pinned to; WM_WINDOWPOSCHANGING forces every move
// and resize back to it so nothing — AWT, the shell, the taskbar raising itself — can uncover it.
RECT g_fullscreen_target{};

// Posted from Java to start a caption drag on the thread that owns the window; see frame_proc.
constexpr UINT WM_BITCHORD_DRAG = WM_APP + 0x42;
// SC_MOVE through the caption: the same move loop a real title bar starts.
constexpr WPARAM SC_DRAGMOVE = SC_MOVE | HTCAPTION;

// The taskbar thumbnail's previous / play-pause / next buttons. Kotlin hands over the icons and
// the state; frame_proc applies them on the window's own thread, where COM is already set up.
constexpr UINT WM_BITCHORD_THUMBS = WM_APP + 0x43;
constexpr UINT THUMB_PREVIOUS = 1;
constexpr UINT THUMB_PLAY_PAUSE = 2;
constexpr UINT THUMB_NEXT = 3;
std::mutex g_thumb_mutex;
HICON g_thumb_previous = nullptr;
HICON g_thumb_play = nullptr;
HICON g_thumb_pause = nullptr;
HICON g_thumb_next = nullptr;
bool g_thumb_playing = false;
bool g_thumb_wanted = false;
// Whether ThumbBarAddButtons has run for the current taskbar button: it may only run once, and
// everything after is an update. Explorer restarting gives the window a new button.
bool g_thumb_added = false;
UINT g_taskbar_created = 0;
// The last ITaskbarList3 answer, for Kotlin to log when it is a failure.
std::atomic<long> g_thumb_result{S_OK};
JavaVM* g_thumb_vm = nullptr;
// Looked up from Kotlin's own thread: on the AWT toolkit thread the click arrives on, FindClass
// searches the boot class loader and never finds the app's classes.
jclass g_thumb_class = nullptr;
jmethodID g_thumb_clicked = nullptr;

struct FindContext {
    const wchar_t* title;
    HWND found;
};

BOOL CALLBACK find_own_window(HWND window, LPARAM param) {
    auto* context = reinterpret_cast<FindContext*>(param);
    DWORD pid = 0;
    GetWindowThreadProcessId(window, &pid);
    if (pid != GetCurrentProcessId() || !IsWindowVisible(window)) return TRUE;

    wchar_t buffer[256] = {};
    GetWindowTextW(window, buffer, 255);
    if (wcscmp(buffer, context->title) != 0) return TRUE;
    context->found = window;
    return FALSE;
}

HWND find_window(JNIEnv* env, jstring title) {
    if (g_window != nullptr && IsWindow(g_window)) return g_window;
    const jchar* chars = env->GetStringChars(title, nullptr);
    const jsize length = env->GetStringLength(title);
    std::wstring wanted(reinterpret_cast<const wchar_t*>(chars), static_cast<size_t>(length));
    env->ReleaseStringChars(title, chars);
    FindContext context{wanted.c_str(), nullptr};
    EnumWindows(find_own_window, reinterpret_cast<LPARAM>(&context));
    return context.found;
}

int resize_border(HWND window, bool horizontal) {
    const UINT dpi = GetDpiForWindow(window);
    const int frame = GetSystemMetricsForDpi(horizontal ? SM_CXFRAME : SM_CYFRAME, dpi);
    const int padding = GetSystemMetricsForDpi(SM_CXPADDEDBORDER, dpi);
    return frame + padding;
}

void apply_thumb_buttons(HWND window) {
    THUMBBUTTON buttons[3] = {};
    {
        std::lock_guard<std::mutex> guard(g_thumb_mutex);
        if (!g_thumb_wanted) return;
        const HICON icons[3] = {g_thumb_previous, g_thumb_playing ? g_thumb_pause : g_thumb_play, g_thumb_next};
        const wchar_t* tips[3] = {L"Previous", g_thumb_playing ? L"Pause" : L"Play", L"Next"};
        const UINT ids[3] = {THUMB_PREVIOUS, THUMB_PLAY_PAUSE, THUMB_NEXT};
        for (int i = 0; i < 3; ++i) {
            buttons[i].dwMask = THB_ICON | THB_TOOLTIP | THB_FLAGS;
            buttons[i].iId = ids[i];
            buttons[i].hIcon = icons[i];
            buttons[i].dwFlags = THBF_ENABLED;
            wcsncpy_s(buttons[i].szTip, tips[i], _TRUNCATE);
        }
    }
    // The AWT toolkit thread this runs on already belongs to an apartment; this only makes sure.
    const HRESULT com = CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED);
    ITaskbarList3* taskbar = nullptr;
    HRESULT result = CoCreateInstance(CLSID_TaskbarList, nullptr, CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&taskbar));
    if (SUCCEEDED(result)) {
        result = taskbar->HrInit();
        if (SUCCEEDED(result)) {
            result = g_thumb_added
                ? taskbar->ThumbBarUpdateButtons(window, 3, buttons)
                : taskbar->ThumbBarAddButtons(window, 3, buttons);
            if (SUCCEEDED(result)) g_thumb_added = true;
        }
        taskbar->Release();
    }
    g_thumb_result = static_cast<long>(result);
    if (com == S_OK || com == S_FALSE) CoUninitialize();
}

void notify_thumb_clicked(int id) {
    JavaVM* vm = g_thumb_vm;
    if (vm == nullptr) return;
    JNIEnv* env = nullptr;
    bool attached = false;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        if (vm->AttachCurrentThreadAsDaemon(reinterpret_cast<void**>(&env), nullptr) != JNI_OK) return;
        attached = true;
    }
    if (g_thumb_class != nullptr && g_thumb_clicked != nullptr) {
        env->CallStaticVoidMethod(g_thumb_class, g_thumb_clicked, static_cast<jint>(id));
    }
    if (env->ExceptionCheck()) env->ExceptionClear();
    if (attached) vm->DetachCurrentThread();
}

/** A 32-bit icon from premultiplied BGRA pixels, as Java hands an ARGB int array over. */
HICON icon_from_pixels(const jint* pixels, int size) {
    BITMAPV5HEADER header{};
    header.bV5Size = sizeof(header);
    header.bV5Width = size;
    header.bV5Height = -size;
    header.bV5Planes = 1;
    header.bV5BitCount = 32;
    header.bV5Compression = BI_BITFIELDS;
    header.bV5RedMask = 0x00FF0000;
    header.bV5GreenMask = 0x0000FF00;
    header.bV5BlueMask = 0x000000FF;
    header.bV5AlphaMask = 0xFF000000;
    void* bits = nullptr;
    HDC screen = GetDC(nullptr);
    HBITMAP color = CreateDIBSection(
        screen, reinterpret_cast<BITMAPINFO*>(&header), DIB_RGB_COLORS, &bits, nullptr, 0);
    ReleaseDC(nullptr, screen);
    if (color == nullptr) return nullptr;
    std::memcpy(bits, pixels, static_cast<size_t>(size) * size * 4);
    HBITMAP mask = CreateBitmap(size, size, 1, 1, nullptr);
    ICONINFO info{TRUE, 0, 0, mask, color};
    HICON icon = CreateIconIndirect(&info);
    DeleteObject(mask);
    DeleteObject(color);
    return icon;
}

LRESULT CALLBACK frame_proc(HWND window, UINT message, WPARAM wparam, LPARAM lparam) {
    if (message == WM_BITCHORD_THUMBS) {
        apply_thumb_buttons(window);
        return 0;
    }
    if (g_taskbar_created != 0 && message == g_taskbar_created) {
        // A new taskbar button (Explorer restarted, or the first one): the buttons go on afresh.
        g_thumb_added = false;
        apply_thumb_buttons(window);
    }
    if (message == WM_COMMAND && HIWORD(wparam) == THBN_CLICKED) {
        notify_thumb_clicked(static_cast<int>(LOWORD(wparam)));
        return 0;
    }
    if (message == WM_NCCALCSIZE && wparam == TRUE) {
        // Keep the native overlapped-window styles but give the full surface to Compose. DWM still
        // owns the outer frame, shadow and transitions; only the standard caption is removed.
        if (IsZoomed(window)) {
            // A frameless client normally expands to the maximized window rectangle, which can
            // extend a few pixels into a taskbar docked at the top of the monitor. Use the monitor
            // work area for the client portion so the first row is never hidden behind the taskbar.
            MONITORINFO monitor{sizeof(MONITORINFO)};
            const HMONITOR handle = MonitorFromWindow(window, MONITOR_DEFAULTTONEAREST);
            if (handle != nullptr && GetMonitorInfoW(handle, &monitor) != FALSE) {
                auto* sizes = reinterpret_cast<NCCALCSIZE_PARAMS*>(lparam);
                sizes->rgrc[0] = monitor.rcWork;
            }
        }
        return 0;
    }

    if (message == WM_WINDOWPOSCHANGING && g_fullscreen_active && lparam != 0) {
        // While fullscreen, every attempted move or resize — AWT reasserting its own bounds, the
        // taskbar raising itself, a focus change — is rewritten to the pinned, oversized monitor
        // rectangle at the top of the z-order. This is what keeps the taskbar from peeking back.
        auto* pos = reinterpret_cast<WINDOWPOS*>(lparam);
        pos->hwndInsertAfter = HWND_TOPMOST;
        pos->flags &= ~static_cast<UINT>(SWP_NOZORDER | SWP_NOMOVE | SWP_NOSIZE);
        pos->x = g_fullscreen_target.left;
        pos->y = g_fullscreen_target.top;
        pos->cx = g_fullscreen_target.right - g_fullscreen_target.left;
        pos->cy = g_fullscreen_target.bottom - g_fullscreen_target.top;
        return 0;
    }

    if (message == WM_NCHITTEST && !IsZoomed(window) && !g_fullscreen_active) {
        POINT point{GET_X_LPARAM(lparam), GET_Y_LPARAM(lparam)};
        RECT bounds{};
        GetWindowRect(window, &bounds);
        const int border_x = resize_border(window, true);
        const int border_y = resize_border(window, false);
        const bool left = point.x < bounds.left + border_x;
        const bool right = point.x >= bounds.right - border_x;
        const bool top = point.y < bounds.top + border_y;
        const bool bottom = point.y >= bounds.bottom - border_y;
        if (top && left) return HTTOPLEFT;
        if (top && right) return HTTOPRIGHT;
        if (bottom && left) return HTBOTTOMLEFT;
        if (bottom && right) return HTBOTTOMRIGHT;
        if (left) return HTLEFT;
        if (right) return HTRIGHT;
        if (top) return HTTOP;
        if (bottom) return HTBOTTOM;
    }

    if (message == WM_BITCHORD_DRAG) {
        // Windows moves the window itself from here, as it does for a system caption: DWM slides
        // the composed surface, so nothing is exposed to be filled with the class brush (the white
        // band an AWT setLocation per mouse event left along the edges), and Aero Snap and
        // drag-to-restore come with it. The press that asked for this may already be over; a move
        // loop started without the button down would follow the cursor until the next click.
        const int primary = GetSystemMetrics(SM_SWAPBUTTON) ? VK_RBUTTON : VK_LBUTTON;
        if ((GetAsyncKeyState(primary) & 0x8000) == 0) return 0;
        // AWT captured the mouse on the press; the move loop needs it back.
        ReleaseCapture();
        DefWindowProcW(window, WM_SYSCOMMAND, SC_DRAGMOVE, 0);
        // The loop ate the release. AWT, and Compose behind it, still hold the press that started
        // the drag and would take the next one for part of it: a double click on the caption
        // never became one, and the first click anywhere after a drag went missing. Hand the
        // release back where the pointer now is.
        POINT cursor{};
        if (GetCursorPos(&cursor) != FALSE && ScreenToClient(window, &cursor) != FALSE) {
            PostMessageW(window, WM_LBUTTONUP, 0, MAKELPARAM(cursor.x, cursor.y));
        }
        return 0;
    }

    WNDPROC original = g_original_proc;
    if (message == WM_NCDESTROY) {
        g_window = nullptr;
        g_original_proc = nullptr;
    }
    return original != nullptr
        ? CallWindowProcW(original, window, message, wparam, lparam)
        : DefWindowProcW(window, message, wparam, lparam);
}

bool install_frame(HWND window) {
    if (window == nullptr) return false;
    if (window == g_window && g_original_proc != nullptr) return true;

    SetLastError(0);
    auto previous = reinterpret_cast<WNDPROC>(
        SetWindowLongPtrW(window, GWLP_WNDPROC, reinterpret_cast<LONG_PTR>(frame_proc)));
    if (previous == nullptr && GetLastError() != 0) return false;

    g_window = window;
    if (g_taskbar_created == 0) g_taskbar_created = RegisterWindowMessageW(L"TaskbarButtonCreated");
    g_original_proc = previous;

    LONG_PTR style = GetWindowLongPtrW(window, GWL_STYLE);
    style &= ~static_cast<LONG_PTR>(WS_POPUP);
    style |= WS_OVERLAPPED | WS_CAPTION | WS_SYSMENU | WS_THICKFRAME |
        WS_MINIMIZEBOX | WS_MAXIMIZEBOX;
    SetWindowLongPtrW(window, GWL_STYLE, style);

    // Ask DWM to own the non-client rendering and Windows 11 corner policy. Unlike an AWT shape,
    // these do not clip the surface and are automatically disabled when maximized or snapped.
    const DWMNCRENDERINGPOLICY policy = DWMNCRP_ENABLED;
    DwmSetWindowAttribute(
        window, DWMWA_NCRENDERING_POLICY, &policy, sizeof(policy));
#ifndef DWMWA_WINDOW_CORNER_PREFERENCE
#define DWMWA_WINDOW_CORNER_PREFERENCE 33
#endif
    const int rounded = 2;  // DWMWCP_ROUND; kept numeric so older SDKs can still build the bridge.
    DwmSetWindowAttribute(
        window, static_cast<DWMWINDOWATTRIBUTE>(DWMWA_WINDOW_CORNER_PREFERENCE),
        &rounded, sizeof(rounded));

    MARGINS margins{1, 1, 1, 1};
    DwmExtendFrameIntoClientArea(window, &margins);
    SetWindowPos(
        window, nullptr, 0, 0, 0, 0,
        SWP_FRAMECHANGED | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE);
    return true;
}

// Windows 11 22H2's system backdrop attribute and its values; numeric so older SDKs still build.
constexpr DWORD BACKDROP_ATTRIBUTE = 38;  // DWMWA_SYSTEMBACKDROP_TYPE
constexpr DWORD DARK_MODE_ATTRIBUTE = 20;  // DWMWA_USE_IMMERSIVE_DARK_MODE
constexpr int BACKDROP_NONE = 1;  // DWMSBT_NONE

/**
 * Puts DWM's own material behind the window: 2 Mica, 3 Acrylic, anything else none. The frame is
 * extended over the whole client so the material reaches everywhere Compose leaves transparent;
 * without a material it goes back to the one-pixel margin the frame needs for its shadow.
 *
 * Dark mode is what makes the material a dark tint rather than a light one. False when the system
 * has no backdrop attribute (before Windows 11 22H2), and the caller keeps the window opaque.
 */
bool set_backdrop(HWND window, int kind) {
    if (window == nullptr || !IsWindow(window)) return false;
    const BOOL dark = TRUE;
    DwmSetWindowAttribute(
        window, static_cast<DWMWINDOWATTRIBUTE>(DARK_MODE_ATTRIBUTE), &dark, sizeof(dark));
    const bool material = kind == 2 || kind == 3;
    const int type = material ? kind : BACKDROP_NONE;
    const HRESULT applied = DwmSetWindowAttribute(
        window, static_cast<DWMWINDOWATTRIBUTE>(BACKDROP_ATTRIBUTE), &type, sizeof(type));
    if (FAILED(applied)) return false;
    // Spread from the bottom edge: spread from the top (or everywhere, -1), DWM also paints its own caption
    // buttons, which show faintly beside Brio's.
    MARGINS margins = material ? MARGINS{0, 0, 0, 0x7FFF} : MARGINS{1, 1, 1, 1};
    DwmExtendFrameIntoClientArea(window, &margins);
    return true;
}

bool send_system_command(UINT command) {
    HWND window = g_window;
    return window != nullptr && IsWindow(window) &&
        PostMessageW(window, WM_SYSCOMMAND, command, 0) != 0;
}

/**
 * Fills the whole monitor — taskbar included — with a frameless window above it. A maximized window
 * can never cover a taskbar told to stay on top, so this is what the player's full-screen button
 * and F11 ask for. The window's own style and rectangle survive the trip and come back on exit.
 *
 * The popup is pushed a few pixels past every edge of the monitor, so DWM's rounded-corner cutout
 * and any sub-pixel seam where the surface used to stop land off-screen rather than showing the
 * desktop through them. WM_WINDOWPOSCHANGING pins that rectangle and the topmost band from then on.
 */
bool set_fullscreen(HWND window, bool on) {
    if (window == nullptr || !IsWindow(window)) return false;

    if (on) {
        if (g_fullscreen_active) return true;
        MONITORINFO monitor{sizeof(MONITORINFO)};
        const HMONITOR handle = MonitorFromWindow(window, MONITOR_DEFAULTTONEAREST);
        if (handle == nullptr || GetMonitorInfoW(handle, &monitor) == FALSE) return false;

        g_fullscreen_style = GetWindowLongPtrW(window, GWL_STYLE);
        if (GetWindowRect(window, &g_fullscreen_rect) == FALSE) return false;
        constexpr int OVERSHOOT = 8;
        g_fullscreen_target = RECT{
            monitor.rcMonitor.left - OVERSHOOT,
            monitor.rcMonitor.top - OVERSHOOT,
            monitor.rcMonitor.right + OVERSHOOT,
            monitor.rcMonitor.bottom + OVERSHOOT,
        };

        // Corners squared off and no extended frame: the material and the rounded-corner mask are
        // what left the see-through ring around the edges. The flag goes up first so the enabling
        // SetWindowPos below is itself clamped to the pinned rectangle.
        g_fullscreen_active = true;
        const int square = 1;  // DWMWCP_DONOTROUND
        DwmSetWindowAttribute(
            window, static_cast<DWMWINDOWATTRIBUTE>(DWMWA_WINDOW_CORNER_PREFERENCE),
            &square, sizeof(square));
        const MARGINS no_frame{0, 0, 0, 0};
        DwmExtendFrameIntoClientArea(window, &no_frame);

        SetWindowLongPtrW(window, GWL_STYLE, WS_POPUP | (g_fullscreen_style & WS_VISIBLE));
        SetWindowPos(
            window, HWND_TOPMOST,
            g_fullscreen_target.left, g_fullscreen_target.top,
            g_fullscreen_target.right - g_fullscreen_target.left,
            g_fullscreen_target.bottom - g_fullscreen_target.top,
            SWP_FRAMECHANGED | SWP_SHOWWINDOW);
        return true;
    }

    if (!g_fullscreen_active) return true;
    g_fullscreen_active = false;
    const int rounded = 2;  // DWMWCP_ROUND
    DwmSetWindowAttribute(
        window, static_cast<DWMWINDOWATTRIBUTE>(DWMWA_WINDOW_CORNER_PREFERENCE),
        &rounded, sizeof(rounded));

    SetWindowLongPtrW(window, GWL_STYLE, g_fullscreen_style);
    SetWindowPos(
        window, HWND_NOTOPMOST,
        g_fullscreen_rect.left, g_fullscreen_rect.top,
        g_fullscreen_rect.right - g_fullscreen_rect.left,
        g_fullscreen_rect.bottom - g_fullscreen_rect.top,
        SWP_FRAMECHANGED | SWP_SHOWWINDOW);
    // Hand the frame's own shadow margin and any material back; DesktopWindowBackdrop.apply()
    // re-asserts the chosen material over the top of this on the Kotlin side.
    const MARGINS shadow_frame{1, 1, 1, 1};
    DwmExtendFrameIntoClientArea(window, &shadow_frame);
    return true;
}

// ---- Shared-mode Windows audio --------------------------------------------
//
// One render stream, owned by the playback thread through the JNI calls below. What Kotlin asks
// for is kept (g_audio_wanted: an endpoint id, a legacy device name, or blank for the system
// default) separately from the endpoint actually open, because the two drift apart: Windows'
// default moves when the user picks another output in the flyout, and a chosen DAC can be
// unplugged and plugged back in. An IMMNotificationClient flags those moments, and the next write
// moves the stream to wherever the request now resolves — keeping the played-frame count, so the
// position Kotlin derives from it does not jump.

std::mutex g_audio_mutex;
IAudioClient* g_audio_client = nullptr;
IAudioRenderClient* g_audio_render = nullptr;
UINT32 g_audio_buffer_frames = 0;
// The format Kotlin opened with; kept across reroutes so a rebuilt stream takes the same samples.
int g_audio_rate = 0;
UINT32 g_audio_channels = 0;
UINT32 g_audio_bytes_per_sample = 0;
bool g_audio_float = false;
bool g_want_exclusive = false;
bool g_audio_exclusive = false;
// DSD over PCM: the samples are DSD bits, for the one device the listener set up for it. Never
// another device, never the shared mixer, never scaled; see [brio::write_dop].
bool g_dop = false;
bool g_dop_odd = false;
// The buffer length asked for, in ms; 0 leaves it to Brio's own values.
int g_buffer_ms = 0;
constexpr int kExclusiveBufferMs = 100;
// 200 ms keeps network/decoder jitter away from the device without making controls sluggish.
constexpr int kSharedBufferMs = 200;
// Why the last request for exclusive output went to the shared mixer; Kotlin mirrors these numbers.
enum Refusal { REFUSED_NONE = 0, REFUSED_CHANNELS, REFUSED_FORMAT, REFUSED_IN_USE, REFUSED_NOT_ALLOWED, REFUSED_STALLED, REFUSED_OTHER };
std::atomic<int> g_exclusive_refusal{REFUSED_NONE};
brio::Pcm g_wire{};
// Whether playback wants the stream running — independent of there being a client right now.
bool g_audio_started = false;
uint64_t g_audio_submitted_frames = 0;
uint64_t g_audio_played_offset = 0;
std::wstring g_audio_wanted;
std::wstring g_audio_endpoint_id;
std::wstring g_audio_device_name;
// How Windows reaches the device ("USB", "HDAUDIO", "BTHENUM"...), whatever the user named it.
std::wstring g_audio_device_bus;
// The format Windows set for the device in Sound settings ("16 bit, 48000 Hz"): shared mode mixes
// every app and converts the result to this before the DAC. Zero when Windows did not say.
int g_audio_device_rate = 0;
int g_audio_device_bits = 0;
bool g_audio_device_float = false;
std::wstring g_audio_error;

// Set from the notification thread; read by the playback thread on its next write.
std::atomic<bool> g_audio_reroute{false};
// The stream itself is dead (the device was unplugged or Windows changed its format), so the next
// reroute rebuilds it even when the endpoint is the same one.
std::atomic<bool> g_audio_rebuild{false};
// GetTickCount64() when playback last lost its stream, 0 while one is running. Read without the
// lock, so Kotlin can ask without waiting on the playback thread.
std::atomic<uint64_t> g_audio_lost_since{0};
// How many times a dead stream was rebuilt; Kotlin logs each one.
std::atomic<uint32_t> g_audio_rebuilds{0};
// Times Windows found the buffer empty mid-play: each one is heard as a click or a stutter.
std::atomic<uint32_t> g_audio_underruns{0};
// Whether audio has been handed over since the stream last started empty on purpose (a start,
// flush, drain or rebuild), so an empty buffer before that is not counted as running dry.
bool g_audio_primed = false;

void mark_audio_lost() {
    uint64_t expected = 0;
    g_audio_lost_since.compare_exchange_strong(expected, GetTickCount64());
}
IMMDeviceEnumerator* g_audio_enumerator = nullptr;
bool g_audio_watching = false;
JavaVM* g_vm = nullptr;

class ComScope {
public:
    ComScope() : result(CoInitializeEx(nullptr, COINIT_MULTITHREADED)) {}
    ~ComScope() {
        if (result == S_OK || result == S_FALSE) CoUninitialize();
    }
    bool ready() const { return SUCCEEDED(result) || result == RPC_E_CHANGED_MODE; }
    HRESULT result;
};

void set_audio_error(const wchar_t* operation, HRESULT result) {
    wchar_t code[32] = {};
    swprintf(code, 31, L"0x%08lX", static_cast<unsigned long>(result));
    g_audio_error = operation;
    g_audio_error += L" failed (";
    g_audio_error += code;
    g_audio_error += L")";
}

/** Tells Kotlin the device list changed. Never enumerates here: the callback thread must not. */
void notify_devices_changed() {
    JavaVM* vm = g_vm;
    if (vm == nullptr) return;
    JNIEnv* env = nullptr;
    bool attached = false;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        if (vm->AttachCurrentThreadAsDaemon(reinterpret_cast<void**>(&env), nullptr) != JNI_OK) return;
        attached = true;
    }
    jclass type = env->FindClass("com/music/bitchord/desktop/DesktopWindowsAudio");
    if (type != nullptr) {
        jmethodID method = env->GetStaticMethodID(type, "onDevicesChanged", "()V");
        if (method != nullptr) env->CallStaticVoidMethod(type, method);
        env->DeleteLocalRef(type);
    }
    if (env->ExceptionCheck()) env->ExceptionClear();
    if (attached) vm->DetachCurrentThread();
}

/** Lives as long as the process; registered once with the shared enumerator. */
class EndpointWatcher final : public IMMNotificationClient {
public:
    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID id, void** out) override {
        if (out == nullptr) return E_POINTER;
        if (id == __uuidof(IUnknown) || id == __uuidof(IMMNotificationClient)) {
            *out = static_cast<IMMNotificationClient*>(this);
            return S_OK;
        }
        *out = nullptr;
        return E_NOINTERFACE;
    }
    ULONG STDMETHODCALLTYPE AddRef() override { return 1; }
    ULONG STDMETHODCALLTYPE Release() override { return 1; }

    HRESULT STDMETHODCALLTYPE OnDefaultDeviceChanged(EDataFlow flow, ERole, LPCWSTR) override {
        // Fires once per role; the reroute resolves the multimedia default and is a no-op when
        // the stream is already there, so reacting to every role costs nothing.
        if (flow == eRender) g_audio_reroute = true;
        return S_OK;
    }
    HRESULT STDMETHODCALLTYPE OnDeviceAdded(LPCWSTR) override { return changed(); }
    HRESULT STDMETHODCALLTYPE OnDeviceRemoved(LPCWSTR) override { return changed(); }
    HRESULT STDMETHODCALLTYPE OnDeviceStateChanged(LPCWSTR, DWORD) override { return changed(); }
    HRESULT STDMETHODCALLTYPE OnPropertyValueChanged(LPCWSTR, const PROPERTYKEY) override { return S_OK; }

private:
    static HRESULT changed() {
        g_audio_reroute = true;
        notify_devices_changed();
        return S_OK;
    }
};

EndpointWatcher g_audio_watcher;

/**
 * The enumerator every audio call shares, created once and kept with the notification client
 * registered on it. CoIncrementMTAUsage keeps the multithreaded apartment — and so the enumerator
 * — alive between calls, which each enter and leave it.
 */
IMMDeviceEnumerator* enumerator_locked() {
    if (g_audio_enumerator != nullptr) return g_audio_enumerator;
    static CO_MTA_USAGE_COOKIE mta = nullptr;
    if (mta == nullptr) CoIncrementMTAUsage(&mta);
    const HRESULT status = CoCreateInstance(
        __uuidof(MMDeviceEnumerator), nullptr, CLSCTX_ALL,
        __uuidof(IMMDeviceEnumerator), reinterpret_cast<void**>(&g_audio_enumerator));
    if (FAILED(status) || g_audio_enumerator == nullptr) {
        g_audio_enumerator = nullptr;
        set_audio_error(L"Audio endpoint discovery", status);
        return nullptr;
    }
    if (!g_audio_watching) {
        g_audio_watching = SUCCEEDED(g_audio_enumerator->RegisterEndpointNotificationCallback(&g_audio_watcher));
    }
    return g_audio_enumerator;
}

/** Drops the stream itself; the format, request and running state survive for a rebuild. */
void release_client_locked() {
    g_audio_exclusive = false;
    g_wire = {};
    g_audio_primed = false;
    if (g_audio_client != nullptr) g_audio_client->Stop();
    if (g_audio_render != nullptr) {
        g_audio_render->Release();
        g_audio_render = nullptr;
    }
    if (g_audio_client != nullptr) {
        g_audio_client->Release();
        g_audio_client = nullptr;
    }
    g_audio_buffer_frames = 0;
    g_audio_endpoint_id.clear();
    g_audio_device_name.clear();
    g_audio_device_bus.clear();
}

void release_audio_locked() {
    release_client_locked();
    g_want_exclusive = false;
    g_dop = false;
    g_audio_rate = 0;
    g_audio_channels = 0;
    g_audio_bytes_per_sample = 0;
    g_audio_float = false;
    g_audio_started = false;
    g_audio_submitted_frames = 0;
    g_audio_played_offset = 0;
    g_audio_wanted.clear();
    g_audio_reroute = false;
    g_audio_rebuild = false;
    g_audio_lost_since = 0;
}

std::wstring property_string(IMMDevice* device, const PROPERTYKEY& key) {
    IPropertyStore* store = nullptr;
    if (FAILED(device->OpenPropertyStore(STGM_READ, &store)) || store == nullptr) return L"";
    PROPVARIANT value;
    PropVariantInit(&value);
    std::wstring result;
    if (SUCCEEDED(store->GetValue(key, &value)) && value.vt == VT_LPWSTR && value.pwszVal != nullptr) {
        result = value.pwszVal;
    }
    PropVariantClear(&value);
    store->Release();
    return result;
}

/** Reads [g_audio_device_rate] and its kin from the endpoint's PKEY_AudioEngine_DeviceFormat. */
void read_device_format_locked(IMMDevice* device) {
    // PKEY_AudioEngine_DeviceFormat, spelled out so no extra GUID library is needed.
    static const PROPERTYKEY device_format_key = {
        {0xf19f064d, 0x082c, 0x4e27, {0xbc, 0x73, 0x68, 0x82, 0xa1, 0xbb, 0x8e, 0x4c}}, 0};
    g_audio_device_rate = 0;
    g_audio_device_bits = 0;
    g_audio_device_float = false;
    IPropertyStore* store = nullptr;
    if (FAILED(device->OpenPropertyStore(STGM_READ, &store)) || store == nullptr) return;
    PROPVARIANT value;
    PropVariantInit(&value);
    if (SUCCEEDED(store->GetValue(device_format_key, &value)) && value.vt == VT_BLOB &&
        value.blob.pBlobData != nullptr && value.blob.cbSize >= sizeof(WAVEFORMATEX)) {
        const auto* wave = reinterpret_cast<const WAVEFORMATEX*>(value.blob.pBlobData);
        g_audio_device_rate = static_cast<int>(wave->nSamplesPerSec);
        g_audio_device_bits = wave->wBitsPerSample;
        g_audio_device_float = wave->wFormatTag == WAVE_FORMAT_IEEE_FLOAT;
        if (wave->wFormatTag == WAVE_FORMAT_EXTENSIBLE && value.blob.cbSize >= sizeof(WAVEFORMATEXTENSIBLE)) {
            const auto* extended = reinterpret_cast<const WAVEFORMATEXTENSIBLE*>(wave);
            if (extended->Samples.wValidBitsPerSample > 0) g_audio_device_bits = extended->Samples.wValidBitsPerSample;
            // Every KSDATAFORMAT subtype GUID carries its WAVE_FORMAT tag in Data1.
            g_audio_device_float = extended->SubFormat.Data1 == WAVE_FORMAT_IEEE_FLOAT;
        }
    }
    PropVariantClear(&value);
    store->Release();
}

std::wstring endpoint_id(IMMDevice* device) {
    LPWSTR id = nullptr;
    std::wstring result;
    if (SUCCEEDED(device->GetId(&id)) && id != nullptr) {
        result = id;
        CoTaskMemFree(id);
    }
    return result;
}

std::wstring lower(std::wstring value) {
    std::transform(value.begin(), value.end(), value.begin(), [](wchar_t c) {
        return static_cast<wchar_t>(towlower(c));
    });
    return value;
}

/** Endpoint ids look like `{0.0.0.00000000}.{guid}`; anything else is a name from before them. */
bool is_endpoint_id(const std::wstring& value) {
    return value.size() > 2 && value[0] == L'{' && value.find(L"}.{") != std::wstring::npos;
}

IMMDevice* default_device(IMMDeviceEnumerator* enumerator) {
    IMMDevice* device = nullptr;
    return SUCCEEDED(enumerator->GetDefaultAudioEndpoint(eRender, eMultimedia, &device)) ? device : nullptr;
}

bool is_active(IMMDevice* device) {
    DWORD state = 0;
    return SUCCEEDED(device->GetState(&state)) && state == DEVICE_STATE_ACTIVE;
}

/**
 * A device stored by name before ids were used. Only an exact name counts: the old substring match
 * let every "Speakers (…)" request land on whichever endpoint described itself as "Speakers" first.
 */
IMMDevice* device_named(IMMDeviceEnumerator* enumerator, const std::wstring& wanted) {
    IMMDeviceCollection* devices = nullptr;
    if (FAILED(enumerator->EnumAudioEndpoints(eRender, DEVICE_STATE_ACTIVE, &devices)) || devices == nullptr) {
        return nullptr;
    }
    const std::wstring needle = lower(wanted);
    UINT count = 0;
    devices->GetCount(&count);
    IMMDevice* match = nullptr;
    for (UINT index = 0; index < count && match == nullptr; ++index) {
        IMMDevice* candidate = nullptr;
        if (FAILED(devices->Item(index, &candidate)) || candidate == nullptr) continue;
        if (lower(property_string(candidate, PKEY_Device_FriendlyName)) == needle) {
            match = candidate;
        } else {
            candidate->Release();
        }
    }
    devices->Release();
    return match;
}

/**
 * Where [wanted] should play right now: that endpoint while it is plugged in, otherwise the
 * system default — headphones get unplugged, and that should not stop playback.
 */
IMMDevice* resolve_device_locked(const std::wstring& wanted) {
    IMMDeviceEnumerator* enumerator = enumerator_locked();
    if (enumerator == nullptr) return nullptr;
    if (!wanted.empty()) {
        IMMDevice* device = nullptr;
        if (is_endpoint_id(wanted)) {
            if (FAILED(enumerator->GetDevice(wanted.c_str(), &device))) device = nullptr;
        } else {
            device = device_named(enumerator, wanted);
        }
        if (device != nullptr && is_active(device)) return device;
        if (device != nullptr) device->Release();
    }
    return default_device(enumerator);
}

bool activate_locked(IMMDevice* device) {
    HRESULT status = device->Activate(
        __uuidof(IAudioClient), CLSCTX_ALL, nullptr,
        reinterpret_cast<void**>(&g_audio_client));
    if (FAILED(status) || g_audio_client == nullptr) {
        g_audio_client = nullptr;
        set_audio_error(L"Opening the audio endpoint", status);
        return false;
    }

    return true;
}

int refusal_for(HRESULT status) {
    switch (status) {
        case AUDCLNT_E_DEVICE_IN_USE: return REFUSED_IN_USE;
        case AUDCLNT_E_EXCLUSIVE_MODE_NOT_ALLOWED: return REFUSED_NOT_ALLOWED;
        case S_FALSE:
        case AUDCLNT_E_UNSUPPORTED_FORMAT: return REFUSED_FORMAT;
        default: return REFUSED_OTHER;
    }
}

/** Asks [client] whether the device takes stereo [pcm] at [rate] in exclusive mode; [wave] is the form it accepts. */
HRESULT exclusive_supports(IAudioClient* client, int rate, brio::Pcm pcm, WAVEFORMATEXTENSIBLE& wave) {
    wave = {};
    auto& fmt = wave.Format;
    fmt.wFormatTag = WAVE_FORMAT_EXTENSIBLE;
    fmt.nChannels = 2;
    fmt.nSamplesPerSec = rate;
    fmt.wBitsPerSample = static_cast<WORD>(pcm.bytes * 8);
    fmt.nBlockAlign = static_cast<WORD>(2 * pcm.bytes);
    fmt.nAvgBytesPerSec = fmt.nSamplesPerSec * fmt.nBlockAlign;
    fmt.cbSize = sizeof(wave) - sizeof(fmt);
    wave.Samples.wValidBitsPerSample = static_cast<WORD>(pcm.bits);
    wave.dwChannelMask = 3; // front left and front right
    const WORD tag = pcm.floating ? WAVE_FORMAT_IEEE_FLOAT : WAVE_FORMAT_PCM;
    wave.SubFormat = GUID{tag, 0, 0x0010, {0x80,0,0,0xaa,0,0x38,0x9b,0x71}};
    HRESULT status = client->IsFormatSupported(AUDCLNT_SHAREMODE_EXCLUSIVE, &fmt, nullptr);
    // Some stereo drivers only accept the short WAVEFORMATEX form.
    if (status != S_OK && pcm.bits == pcm.bytes * 8) {
        fmt.wFormatTag = tag;
        fmt.cbSize = 0;
        const HRESULT brief = client->IsFormatSupported(AUDCLNT_SHAREMODE_EXCLUSIVE, &fmt, nullptr);
        if (brief == S_OK) status = brief;
    }
    return status;
}

HRESULT initialize_exclusive_buffer(const WAVEFORMATEXTENSIBLE& wave, REFERENCE_TIME length) {
    return g_audio_client->Initialize(AUDCLNT_SHAREMODE_EXCLUSIVE, 0, length, 0, &wave.Format, nullptr);
}

/** A client that failed to initialize cannot be tried again; this is a new one on the same device. */
bool fresh_client_locked(IMMDevice* device) {
    if (g_audio_client != nullptr) {
        g_audio_client->Release();
        g_audio_client = nullptr;
    }
    return activate_locked(device);
}

// Exclusive push mode uses the same padding-driven writer as shared mode. Never allow
// auto-conversion here. Negotiate at the decoder's rate or let the shared mixer handle it.
bool initialize_exclusive_locked(IMMDevice* device) {
    if (g_audio_channels != 2) {
        g_exclusive_refusal = REFUSED_CHANNELS;
        return false;
    }
    if (!activate_locked(device)) {
        g_exclusive_refusal = REFUSED_OTHER;
        return false;
    }
    WAVEFORMATEXTENSIBLE wave{};
    HRESULT answer = S_FALSE;
    const auto accept = [&](brio::Pcm pcm) {
        const HRESULT status = exclusive_supports(g_audio_client, g_audio_rate, pcm, wave);
        if (status == S_OK) {
            g_wire = pcm;
            return true;
        }
        // "In use" or "not allowed" says more than the plain "no" the other formats may get.
        if (refusal_for(status) != REFUSED_FORMAT) answer = status;
        return false;
    };
    const bool supported = g_dop ? brio::choose_dop(accept) : brio::choose_pcm(g_audio_float, accept);
    if (!supported) {
        g_exclusive_refusal = refusal_for(answer);
        return false;
    }
    const auto length = [](int ms) { return static_cast<REFERENCE_TIME>(ms) * 10'000; };
    const int wanted = g_buffer_ms > 0 ? g_buffer_ms : kExclusiveBufferMs;
    HRESULT status = initialize_exclusive_buffer(wave, length(wanted));
    if (status == AUDCLNT_E_BUFFER_SIZE_NOT_ALIGNED) {
        // The driver says which length fits; ask again for exactly that one.
        UINT32 frames = 0;
        if (SUCCEEDED(g_audio_client->GetBufferSize(&frames)) && frames > 0 && fresh_client_locked(device)) {
            status = initialize_exclusive_buffer(
                wave, static_cast<REFERENCE_TIME>(10'000'000.0 * frames / g_audio_rate + 0.5));
        }
    }
    if (FAILED(status) && wanted != kExclusiveBufferMs && refusal_for(status) == REFUSED_OTHER && fresh_client_locked(device)) {
        // A length the driver cannot do must not cost the listener exclusive output.
        status = initialize_exclusive_buffer(wave, length(kExclusiveBufferMs));
    }
    if (FAILED(status)) g_exclusive_refusal = refusal_for(status);
    return SUCCEEDED(status);
}

bool initialize_shared_locked(IMMDevice* device) {
    if (!activate_locked(device)) return false;
    WAVEFORMATEX format{};
    format.wFormatTag = g_audio_float ? WAVE_FORMAT_IEEE_FLOAT : WAVE_FORMAT_PCM;
    format.nChannels = static_cast<WORD>(g_audio_channels);
    format.nSamplesPerSec = static_cast<DWORD>(g_audio_rate);
    format.wBitsPerSample = static_cast<WORD>(g_audio_bytes_per_sample * 8);
    format.nBlockAlign = static_cast<WORD>(g_audio_channels * g_audio_bytes_per_sample);
    format.nAvgBytesPerSec = format.nSamplesPerSec * format.nBlockAlign;
    format.cbSize = 0;

#ifndef AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM
#define AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM 0x80000000
#endif
#ifndef AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY
#define AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY 0x08000000
#endif
    const DWORD flags = AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM | AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY;
    const int wanted = g_buffer_ms > 0 ? g_buffer_ms : kSharedBufferMs;
    HRESULT status = g_audio_client->Initialize(
        AUDCLNT_SHAREMODE_SHARED, flags, static_cast<REFERENCE_TIME>(wanted) * 10'000, 0, &format, nullptr);
    if (FAILED(status)) {
        set_audio_error(L"Starting WASAPI shared mode", status);
        release_client_locked();
        return false;
    }
    g_wire = {static_cast<int>(g_audio_bytes_per_sample), static_cast<int>(g_audio_bytes_per_sample * 8), g_audio_float};
    return true;
}

bool start_format_locked(IMMDevice* device, bool exclusive) {
    if (!(exclusive ? initialize_exclusive_locked(device) : initialize_shared_locked(device))) return false;
    HRESULT status = g_audio_client->GetBufferSize(&g_audio_buffer_frames);
    if (SUCCEEDED(status)) {
        status = g_audio_client->GetService(
            __uuidof(IAudioRenderClient), reinterpret_cast<void**>(&g_audio_render));
    }
    if (SUCCEEDED(status) && g_audio_started) status = g_audio_client->Start();
    if (FAILED(status) || g_audio_render == nullptr) {
        set_audio_error(L"Starting the WASAPI render stream", status);
        release_client_locked();
        return false;
    }
    g_audio_endpoint_id = endpoint_id(device);
    g_audio_device_name = property_string(device, PKEY_Device_FriendlyName);
    // PKEY_Device_EnumeratorName, spelled out like the format key below.
    static const PROPERTYKEY enumerator_key = {
        {0xa45c254e, 0xdf1c, 0x4efd, {0x80, 0x20, 0x67, 0xd1, 0x46, 0xa8, 0x50, 0xe0}}, 24};
    g_audio_device_bus = property_string(device, enumerator_key);
    g_audio_exclusive = exclusive;
    if (exclusive) {
        g_audio_device_rate = g_audio_rate;
        g_audio_device_bits = g_wire.bits;
        g_audio_device_float = g_wire.floating;
    } else {
        read_device_format_locked(device);
    }
    return true;
}

bool start_client_locked(IMMDevice* device) {
    if (g_dop && endpoint_id(device) != g_audio_wanted) {
        g_exclusive_refusal = REFUSED_OTHER;
        g_audio_error = L"The device set up for DSD is not there";
        return false;
    }
    if (g_want_exclusive) {
        if (start_format_locked(device, true)) {
            g_exclusive_refusal = REFUSED_NONE;
            return true;
        }
        if (g_exclusive_refusal == REFUSED_NONE) g_exclusive_refusal = REFUSED_OTHER;
        // An IAudioClient cannot be initialized twice, even after a failed attempt.
        release_client_locked();
    }
    if (g_dop) {
        if (g_audio_error.empty()) g_audio_error = L"The device did not take DSD over PCM";
        return false;
    }
    return start_format_locked(device, false);
}

uint64_t played_frames_locked() {
    if (g_audio_client == nullptr) return g_audio_played_offset;
    UINT32 padding = 0;
    if (FAILED(g_audio_client->GetCurrentPadding(&padding))) padding = 0;
    const uint64_t queued = std::min<uint64_t>(padding, g_audio_submitted_frames);
    return g_audio_played_offset + g_audio_submitted_frames - queued;
}

void remember_played_and_reset_locked() {
    g_audio_played_offset = played_frames_locked();
    g_audio_submitted_frames = 0;
}

/**
 * Moves the stream to wherever the request resolves now. What was queued on the old endpoint is
 * dropped — a fifth of a second at most — and only what was actually heard is counted as played.
 */
void reroute_locked() {
    g_audio_reroute = false;
    const bool rebuild = g_audio_rebuild.exchange(false);
    if (g_audio_channels == 0) return;
    IMMDevice* device = resolve_device_locked(g_audio_wanted);
    // Same endpoint and a stream that still works: nothing to do. A dead stream on the same
    // endpoint (a format change, the same headphones plugged back in) must be rebuilt, or every
    // write finds it dead again and loops here forever.
    if (!rebuild && device != nullptr && g_audio_client != nullptr &&
        endpoint_id(device) == g_audio_endpoint_id) {
        device->Release();
        return;
    }
    remember_played_and_reset_locked();
    release_client_locked();
    if (device == nullptr) {
        g_audio_error = L"Windows has no audio endpoint to play on";
        mark_audio_lost();
        return;
    }
    if (start_client_locked(device)) {
        g_audio_lost_since = 0;
        if (rebuild) g_audio_rebuilds++;
    } else {
        mark_audio_lost();
    }
    device->Release();
}

/** Called with the lock held after the stream reported itself dead; see [reroute_locked]. */
void stream_died_locked(std::unique_lock<std::mutex>& guard, int& deaths) {
    g_audio_reroute = true;
    g_audio_rebuild = true;
    // Windows can keep invalidating fresh streams for a moment while it applies a new format.
    // Wait outside the lock between tries so the window and the controls never wait on this, and
    // after about two seconds give up on this endpoint until the next write tries again.
    if (++deaths > 1) {
        guard.unlock();
        Sleep(20);
        guard.lock();
    }
    if (deaths > 100) {
        release_client_locked();
        mark_audio_lost();
    }
}

int open_audio(const std::wstring& wanted, int sample_rate, int channels, int bytes_per_sample, bool floating, bool exclusive, int buffer_ms, bool dop) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    release_audio_locked();
    g_audio_error.clear();

    ComScope com;
    if (!com.ready()) {
        set_audio_error(L"COM initialization", com.result);
        return 0;
    }

    IMMDevice* device = resolve_device_locked(wanted);
    if (device == nullptr) {
        if (g_audio_error.empty()) g_audio_error = L"Windows has no audio endpoint to play on";
        return 0;
    }
    g_audio_wanted = wanted;
    g_audio_rate = sample_rate;
    g_audio_channels = static_cast<UINT32>(channels);
    g_audio_bytes_per_sample = static_cast<UINT32>(bytes_per_sample);
    g_audio_float = floating;
    g_want_exclusive = exclusive || dop;
    g_dop = dop;
    g_exclusive_refusal = REFUSED_NONE;
    g_buffer_ms = std::clamp(buffer_ms, 0, 1000);
    g_audio_started = true;
    const bool opened = start_client_locked(device);
    device->Release();
    if (!opened) {
        release_audio_locked();
        return 0;
    }
    g_audio_reroute = false;
    g_audio_rebuild = false;
    g_audio_lost_since = 0;
    return static_cast<int>(g_audio_buffer_frames * g_audio_channels * g_wire.bytes);
}

int write_audio(const float* samples, int sample_count, float gain) {
    if (samples == nullptr || sample_count <= 0) return 0;
    std::unique_lock<std::mutex> guard(g_audio_mutex);
    ComScope com;
    if (!com.ready() || g_audio_channels == 0) return 0;

    const UINT32 total_frames = static_cast<UINT32>(sample_count) / g_audio_channels;
    UINT32 frame_at = 0;
    ULONGLONG last_progress = GetTickCount64();
    int deaths = 0;
    const int channels = g_audio_channels;
    while (frame_at < total_frames) {
        // The lock is let go while waiting on a dead stream; if the output was closed or reopened
        // meanwhile, this block belongs to a format that is gone.
        if (g_audio_channels != channels) break;
        // Past the limit, this block is let go below; the next write tries the device again.
        if ((g_audio_reroute || g_audio_client == nullptr) && deaths <= 100) reroute_locked();
        if (g_audio_client == nullptr) {
            // Nowhere to play. Let the rest of the block pass in real time, counted as played, so
            // the track neither races ahead nor wedges this thread until a device appears.
            const UINT32 skipped = total_frames - frame_at;
            g_audio_played_offset += skipped;
            frame_at = total_frames;
            const int rate = g_audio_rate > 0 ? g_audio_rate : 48'000;
            guard.unlock();
            Sleep(static_cast<DWORD>(std::max<uint64_t>(1, uint64_t{skipped} * 1000 / rate)));
            guard.lock();
            break;
        }
        UINT32 padding = 0;
        HRESULT status = g_audio_client->GetCurrentPadding(&padding);
        if (status == AUDCLNT_E_DEVICE_INVALIDATED) {
            // Unplugged, or Windows changed the device's format, since the last write.
            stream_died_locked(guard, deaths);
            continue;
        }
        if (FAILED(status)) {
            set_audio_error(L"Reading WASAPI buffer state", status);
            break;
        }
        if (padding == 0 && g_audio_primed && g_audio_started) g_audio_underruns++;
        // On some exclusive endpoints filling every frame leaves GetCurrentPadding stuck
        // at capacity. Keep a quarter of the ring free, including on large FFmpeg writes.
        const UINT32 limit = g_audio_exclusive ? g_audio_buffer_frames - g_audio_buffer_frames / 4
                                               : g_audio_buffer_frames;
        const UINT32 available = padding < limit ? limit - padding : 0;
        if (available == 0) {
            // A driver may accept the format and never advance. Do not trap pause/quit
            // behind an endless write. Retry once through the mixer, then signal loss.
            if (GetTickCount64() - last_progress > 600) {
                if (!g_audio_exclusive) {
                    mark_audio_lost();
                    g_audio_rebuild = true;
                    g_audio_reroute = true;
                    return -1;
                }
                g_exclusive_refusal = REFUSED_STALLED;
                if (g_dop) {
                    // There is no other way to send DSD: let go of the device and say it is lost.
                    release_client_locked();
                    mark_audio_lost();
                    return -1;
                }
                g_want_exclusive = false;
                g_audio_rebuild = true;
                g_audio_reroute = true;
                last_progress = GetTickCount64();
                continue;
            }
            guard.unlock();
            Sleep(2);
            guard.lock();
            continue;
        }
        const UINT32 frames = std::min(available, total_frames - frame_at);
        BYTE* target = nullptr;
        status = g_audio_render->GetBuffer(frames, &target);
        if (status == AUDCLNT_E_DEVICE_INVALIDATED) {
            stream_died_locked(guard, deaths);
            continue;
        }
        if (FAILED(status) || target == nullptr) {
            set_audio_error(L"Acquiring the WASAPI buffer", status);
            break;
        }
        const size_t first = static_cast<size_t>(frame_at) * g_audio_channels;
        const size_t values = static_cast<size_t>(frames) * g_audio_channels;
        if (g_dop) {
            brio::write_dop(target, samples + first, frames, gain != 1.0f, g_wire, g_dop_odd);
        } else if (g_wire.floating) {
            auto* output = reinterpret_cast<float*>(target);
            for (size_t index = 0; index < values; ++index) {
                output[index] = std::clamp(samples[first + index] * gain, -1.0f, 1.0f);
            }
        } else if (g_audio_exclusive) {
            brio::write_pcm(target, samples + first, values, gain, g_wire);
        } else if (g_audio_bytes_per_sample == 2) {
            auto* output = reinterpret_cast<int16_t*>(target);
            for (size_t index = 0; index < values; ++index) {
                const float value = std::clamp(samples[first + index] * gain, -1.0f, 1.0f);
                output[index] = static_cast<int16_t>(value * 32767.0f);
            }
        } else {
            auto* output = reinterpret_cast<int32_t*>(target);
            for (size_t index = 0; index < values; ++index) {
                const double value = std::clamp(static_cast<double>(samples[first + index] * gain), -1.0, 1.0);
                output[index] = static_cast<int32_t>(value * 2147483647.0);
            }
        }
        status = g_audio_render->ReleaseBuffer(frames, 0);
        if (SUCCEEDED(status)) g_audio_primed = true;
        if (status == AUDCLNT_E_DEVICE_INVALIDATED) {
            stream_died_locked(guard, deaths);
            continue;
        }
        if (FAILED(status)) {
            set_audio_error(L"Submitting the WASAPI buffer", status);
            break;
        }
        frame_at += frames;
        last_progress = GetTickCount64();
        g_audio_submitted_frames += frames;
    }
    if (frame_at != total_frames) return -1;
    return static_cast<int>(frame_at * g_audio_channels * g_wire.bytes);
}

/** The device node behind [endpoint], as Windows' device tree names it; blank when there is none to find. */
std::wstring device_instance(IMMDevice* endpoint) {
    IDeviceTopology* topology = nullptr;
    if (FAILED(endpoint->Activate(__uuidof(IDeviceTopology), CLSCTX_ALL, nullptr, reinterpret_cast<void**>(&topology))) ||
        topology == nullptr) return L"";
    std::wstring path;
    IConnector* connector = nullptr;
    if (SUCCEEDED(topology->GetConnector(0, &connector)) && connector != nullptr) {
        LPWSTR id = nullptr;
        if (SUCCEEDED(connector->GetDeviceIdConnectedTo(&id)) && id != nullptr) {
            path = id;
            CoTaskMemFree(id);
        }
        connector->Release();
    }
    topology->Release();
    // "{2}.\\?\usb#vid_…": the interface path follows the first dot.
    const size_t at = path.find(L"\\\\?\\");
    if (at == std::wstring::npos) return L"";
    path = path.substr(at);
    static const DEVPROPKEY instance_key = {
        {0x78c34fc8, 0x104a, 0x4aca, {0x9e, 0xa4, 0x52, 0x4d, 0x52, 0x99, 0x6e, 0x57}}, 256};
    wchar_t value[MAX_DEVICE_ID_LEN + 1] = {};
    ULONG size = sizeof(value) - sizeof(wchar_t);
    DEVPROPTYPE type = 0;
    if (CM_Get_Device_Interface_PropertyW(path.c_str(), &instance_key, &type,
            reinterpret_cast<PBYTE>(value), &size, 0) != CR_SUCCESS) return L"";
    return value;
}

std::wstring node_string(DEVINST node, const DEVPROPKEY& key) {
    wchar_t value[512] = {};
    ULONG size = sizeof(value) - sizeof(wchar_t);
    DEVPROPTYPE type = 0;
    if (CM_Get_DevNode_PropertyW(node, &key, &type, reinterpret_cast<PBYTE>(value), &size, 0) != CR_SUCCESS ||
        type != DEVPROP_TYPE_STRING) return L"";
    return value;
}

jobjectArray list_devices(JNIEnv* env) {
    std::vector<std::wstring> values;
    {
        std::lock_guard<std::mutex> guard(g_audio_mutex);
        ComScope com;
        IMMDeviceEnumerator* enumerator = com.ready() ? enumerator_locked() : nullptr;
        IMMDeviceCollection* devices = nullptr;
        if (enumerator != nullptr &&
            SUCCEEDED(enumerator->EnumAudioEndpoints(eRender, DEVICE_STATE_ACTIVE, &devices)) &&
            devices != nullptr) {
            UINT count = 0;
            devices->GetCount(&count);
            for (UINT index = 0; index < count; ++index) {
                IMMDevice* device = nullptr;
                if (FAILED(devices->Item(index, &device)) || device == nullptr) continue;
                values.push_back(endpoint_id(device));
                values.push_back(property_string(device, PKEY_Device_FriendlyName));
                device->Release();
            }
            devices->Release();
        }
    }
    jclass string_type = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(static_cast<jsize>(values.size()), string_type, nullptr);
    for (size_t index = 0; index < values.size(); ++index) {
        jstring value = env->NewString(
            reinterpret_cast<const jchar*>(values[index].c_str()), static_cast<jsize>(values[index].size()));
        env->SetObjectArrayElement(result, static_cast<jsize>(index), value);
        env->DeleteLocalRef(value);
    }
    return result;
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsFrame_nativeInstall(
    JNIEnv* env, jclass, jstring title) {
    return install_frame(find_window(env, title)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_music_bitchord_desktop_DesktopTaskbarButtons_nativeIconSize(JNIEnv*, jclass) {
    HWND window = g_window;
    const UINT dpi = window != nullptr ? GetDpiForWindow(window) : 96;
    return static_cast<jint>(GetSystemMetricsForDpi(SM_CXSMICON, dpi));
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopTaskbarButtons_nativeSetIcons(
    JNIEnv* env, jclass type, jintArray previous, jintArray play, jintArray pause, jintArray next, jint size) {
    if (g_thumb_vm == nullptr) env->GetJavaVM(&g_thumb_vm);
    if (g_thumb_class == nullptr) {
        g_thumb_class = static_cast<jclass>(env->NewGlobalRef(type));
        g_thumb_clicked = env->GetStaticMethodID(type, "onClicked", "(I)V");
    }
    const jsize needed = size * size;
    jintArray arrays[4] = {previous, play, pause, next};
    HICON made[4] = {};
    for (int i = 0; i < 4; ++i) {
        if (arrays[i] == nullptr || env->GetArrayLength(arrays[i]) < needed) return JNI_FALSE;
        jint* pixels = env->GetIntArrayElements(arrays[i], nullptr);
        made[i] = icon_from_pixels(pixels, static_cast<int>(size));
        env->ReleaseIntArrayElements(arrays[i], pixels, JNI_ABORT);
    }
    std::lock_guard<std::mutex> guard(g_thumb_mutex);
    HICON* slots[4] = {&g_thumb_previous, &g_thumb_play, &g_thumb_pause, &g_thumb_next};
    for (int i = 0; i < 4; ++i) {
        if (*slots[i] != nullptr) DestroyIcon(*slots[i]);
        *slots[i] = made[i];
    }
    return JNI_TRUE;
}

JNIEXPORT jint JNICALL
Java_com_music_bitchord_desktop_DesktopTaskbarButtons_nativeLastResult(JNIEnv*, jclass) {
    return static_cast<jint>(g_thumb_result.load());
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopTaskbarButtons_nativeShow(JNIEnv*, jclass, jboolean playing) {
    HWND window = g_window;
    if (window == nullptr || !IsWindow(window)) return JNI_FALSE;
    {
        std::lock_guard<std::mutex> guard(g_thumb_mutex);
        g_thumb_wanted = true;
        g_thumb_playing = playing == JNI_TRUE;
    }
    return PostMessageW(window, WM_BITCHORD_THUMBS, 0, 0) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsFrame_nativeMinimize(JNIEnv*, jclass) {
    return send_system_command(SC_MINIMIZE) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsFrame_nativeSetBackdrop(JNIEnv*, jclass, jint kind) {
    return set_backdrop(g_window, static_cast<int>(kind)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsFrame_nativeStartDrag(JNIEnv*, jclass) {
    HWND window = g_window;
    return window != nullptr && IsWindow(window) &&
        PostMessageW(window, WM_BITCHORD_DRAG, 0, 0) != 0
        ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsFrame_nativeToggleMaximize(JNIEnv*, jclass) {
    HWND window = g_window;
    if (window == nullptr || !IsWindow(window)) return JNI_FALSE;
    return send_system_command(IsZoomed(window) ? SC_RESTORE : SC_MAXIMIZE)
        ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsFrame_nativeSetFullscreen(JNIEnv*, jclass, jboolean on) {
    return set_fullscreen(g_window, on == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeOpen(
    JNIEnv* env,
    jclass,
    jstring device,
    jint sample_rate,
    jint channels,
    jint bytes_per_sample,
    jboolean floating,
    jboolean exclusive,
    jint buffer_ms,
    jboolean dop) {
    if (g_vm == nullptr) env->GetJavaVM(&g_vm);
    const jchar* chars = env->GetStringChars(device, nullptr);
    const jsize length = env->GetStringLength(device);
    std::wstring wanted(reinterpret_cast<const wchar_t*>(chars), static_cast<size_t>(length));
    env->ReleaseStringChars(device, chars);
    return static_cast<jint>(open_audio(
        wanted,
        static_cast<int>(sample_rate),
        static_cast<int>(channels),
        static_cast<int>(bytes_per_sample),
        floating == JNI_TRUE,
        exclusive == JNI_TRUE,
        static_cast<int>(buffer_ms),
        dop == JNI_TRUE));
}

JNIEXPORT jobjectArray JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeDevices(JNIEnv* env, jclass) {
    if (g_vm == nullptr) env->GetJavaVM(&g_vm);
    return list_devices(env);
}

JNIEXPORT jint JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeWrite(
    JNIEnv* env, jclass, jfloatArray samples, jint count, jfloat gain) {
    if (samples == nullptr || count <= 0) return 0;
    const jsize available = env->GetArrayLength(samples);
    const jint safe_count = std::min(count, static_cast<jint>(available));
    jboolean copied = JNI_FALSE;
    auto* values = env->GetFloatArrayElements(samples, &copied);
    if (values == nullptr) return 0;
    const int written = write_audio(values, static_cast<int>(safe_count), static_cast<float>(gain));
    env->ReleaseFloatArrayElements(samples, values, JNI_ABORT);
    return static_cast<jint>(written);
}

JNIEXPORT jlong JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeFramesPlayed(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    ComScope com;
    return static_cast<jlong>(played_frames_locked());
}

/** Device rate, valid bits, float flag, exclusive flag, container bytes and buffer capacity. */
JNIEXPORT jintArray JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeDeviceFormat(JNIEnv* env, jclass) {
    jint values[6];
    {
        std::lock_guard<std::mutex> guard(g_audio_mutex);
        const bool open = g_audio_client != nullptr;
        values[0] = open ? g_audio_device_rate : 0;
        values[1] = open ? g_audio_device_bits : 0;
        values[2] = open && g_audio_device_float ? 1 : 0;
        values[3] = open && g_audio_exclusive ? 1 : 0;
        values[4] = open ? g_wire.bytes : 0;
        values[5] = open ? static_cast<jint>(g_audio_buffer_frames * g_audio_channels * g_wire.bytes) : 0;
    }
    jintArray result = env->NewIntArray(6);
    if (result != nullptr) env->SetIntArrayRegion(result, 0, 6, values);
    return result;
}

/** Why exclusive output was not used for the open stream; see [Refusal]. Never locks. */
JNIEXPORT jint JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeExclusiveRefusal(JNIEnv*, jclass) {
    return static_cast<jint>(g_exclusive_refusal.load());
}

/**
 * What the driver says it takes in exclusive stereo: a status (0 answered, else a [Refusal]), the
 * Windows mix rate and channel count, then for each asked rate a bit per format (1 = 16-bit,
 * 2 = 24 packed, 4 = 24 in 32, 8 = 32, 16 = float). Asked on a client of its own that is never
 * started, so nothing playing is touched.
 */
JNIEXPORT jintArray JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeProbe(JNIEnv* env, jclass, jstring device, jintArray rates) {
    const jchar* chars = env->GetStringChars(device, nullptr);
    std::wstring wanted(reinterpret_cast<const wchar_t*>(chars), static_cast<size_t>(env->GetStringLength(device)));
    env->ReleaseStringChars(device, chars);
    std::vector<jint> asked(static_cast<size_t>(env->GetArrayLength(rates)));
    env->GetIntArrayRegion(rates, 0, static_cast<jsize>(asked.size()), asked.data());
    std::vector<jint> values(3 + asked.size(), 0);
    values[0] = REFUSED_OTHER;
    ComScope com;
    IMMDevice* endpoint = nullptr;
    if (com.ready()) {
        std::lock_guard<std::mutex> guard(g_audio_mutex);
        endpoint = resolve_device_locked(wanted);
    }
    IAudioClient* client = nullptr;
    if (endpoint != nullptr) {
        endpoint->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr, reinterpret_cast<void**>(&client));
        endpoint->Release();
    }
    if (client != nullptr) {
        WAVEFORMATEX* mix = nullptr;
        if (SUCCEEDED(client->GetMixFormat(&mix)) && mix != nullptr) {
            values[1] = static_cast<jint>(mix->nSamplesPerSec);
            values[2] = mix->nChannels;
            CoTaskMemFree(mix);
        }
        const brio::Pcm formats[] = {{2, 16, false}, {3, 24, false}, {4, 24, false}, {4, 32, false}, {4, 32, true}};
        values[0] = REFUSED_NONE;
        for (size_t r = 0; r < asked.size(); ++r) {
            for (int f = 0; f < 5; ++f) {
                WAVEFORMATEXTENSIBLE wave{};
                const HRESULT status = exclusive_supports(client, asked[r], formats[f], wave);
                if (status == S_OK) values[3 + r] |= 1 << f;
                else if (refusal_for(status) == REFUSED_IN_USE || refusal_for(status) == REFUSED_NOT_ALLOWED) {
                    values[0] = refusal_for(status);
                }
            }
        }
        client->Release();
    }
    jintArray result = env->NewIntArray(static_cast<jsize>(values.size()));
    if (result != nullptr) env->SetIntArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

/**
 * What Windows knows about a device, in a fixed order, blank where it does not say: name, adapter,
 * bus, maker, driver provider, driver version, hardware volume ("1"/"0"), Windows' volume in percent,
 * muted ("1"/"0") and the endpoint's id.
 */
JNIEXPORT jobjectArray JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeDetails(JNIEnv* env, jclass, jstring device) {
    const jchar* chars = env->GetStringChars(device, nullptr);
    std::wstring wanted(reinterpret_cast<const wchar_t*>(chars), static_cast<size_t>(env->GetStringLength(device)));
    env->ReleaseStringChars(device, chars);
    std::vector<std::wstring> values(10);
    ComScope com;
    IMMDevice* endpoint = nullptr;
    if (com.ready()) {
        std::lock_guard<std::mutex> guard(g_audio_mutex);
        endpoint = resolve_device_locked(wanted);
    }
    if (endpoint != nullptr) {
        static const PROPERTYKEY adapter_key = {
            {0x026e516e, 0xb814, 0x414b, {0x83, 0xcd, 0x85, 0x6d, 0x6f, 0xef, 0x48, 0x22}}, 2};
        static const PROPERTYKEY bus_key = {
            {0xa45c254e, 0xdf1c, 0x4efd, {0x80, 0x20, 0x67, 0xd1, 0x46, 0xa8, 0x50, 0xe0}}, 24};
        static const DEVPROPKEY maker_key = {
            {0xa45c254e, 0xdf1c, 0x4efd, {0x80, 0x20, 0x67, 0xd1, 0x46, 0xa8, 0x50, 0xe0}}, 13};
        static const DEVPROPKEY version_key = {
            {0xa8b865dd, 0x2e3d, 0x4094, {0xad, 0x97, 0xe5, 0x93, 0xa7, 0x0c, 0x75, 0xd6}}, 3};
        static const DEVPROPKEY provider_key = {
            {0xa8b865dd, 0x2e3d, 0x4094, {0xad, 0x97, 0xe5, 0x93, 0xa7, 0x0c, 0x75, 0xd6}}, 9};
        values[0] = property_string(endpoint, PKEY_Device_FriendlyName);
        values[1] = property_string(endpoint, adapter_key);
        values[2] = property_string(endpoint, bus_key);
        std::wstring instance = device_instance(endpoint);
        DEVINST node = 0;
        if (!instance.empty() && CM_Locate_DevNodeW(&node, instance.data(), CM_LOCATE_DEVNODE_NORMAL) == CR_SUCCESS) {
            values[3] = node_string(node, maker_key);
            values[4] = node_string(node, provider_key);
            values[5] = node_string(node, version_key);
        }
        IAudioEndpointVolume* volume = nullptr;
        if (SUCCEEDED(endpoint->Activate(__uuidof(IAudioEndpointVolume), CLSCTX_ALL, nullptr,
                reinterpret_cast<void**>(&volume))) && volume != nullptr) {
            DWORD support = 0;
            float level = 0;
            BOOL muted = FALSE;
            if (SUCCEEDED(volume->QueryHardwareSupport(&support))) {
                values[6] = (support & ENDPOINT_HARDWARE_SUPPORT_VOLUME) ? L"1" : L"0";
            }
            if (SUCCEEDED(volume->GetMasterVolumeLevelScalar(&level))) {
                // Hundredths by hand: a decimal comma must not reach the reader.
                values[7] = std::to_wstring(static_cast<int>(level * 100.0f + 0.5f));
            }
            if (SUCCEEDED(volume->GetMute(&muted))) values[8] = muted ? L"1" : L"0";
            volume->Release();
        }
        values[9] = endpoint_id(endpoint);
        endpoint->Release();
    }
    jobjectArray result = env->NewObjectArray(static_cast<jsize>(values.size()), env->FindClass("java/lang/String"), nullptr);
    for (size_t index = 0; index < values.size(); ++index) {
        jstring value = env->NewString(
            reinterpret_cast<const jchar*>(values[index].c_str()), static_cast<jsize>(values[index].size()));
        env->SetObjectArrayElement(result, static_cast<jsize>(index), value);
        env->DeleteLocalRef(value);
    }
    return result;
}

/** How many times the output ran dry mid-play so far. Never locks. */
JNIEXPORT jint JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeUnderruns(JNIEnv*, jclass) {
    return static_cast<jint>(g_audio_underruns.load());
}

/** How many dead streams were rebuilt so far. Never locks. */
JNIEXPORT jint JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeRebuilds(JNIEnv*, jclass) {
    return static_cast<jint>(g_audio_rebuilds.load());
}

/** How long playback has had nowhere to play, in ms; 0 while it has a stream. Never locks. */
JNIEXPORT jlong JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeLostMillis(JNIEnv*, jclass) {
    const uint64_t since = g_audio_lost_since.load();
    return since == 0 ? 0 : static_cast<jlong>(GetTickCount64() - since);
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativePause(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    ComScope com;
    if (!g_audio_started) return;
    g_audio_started = false;
    g_audio_primed = false;
    if (g_audio_client != nullptr) g_audio_client->Stop();
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeResume(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    if (g_audio_started && !g_audio_reroute) return;
    ComScope com;
    // A device change while paused is acted on here, before anything is heard on the old one.
    if (g_audio_reroute) reroute_locked();
    if (!g_audio_started) {
        g_audio_started = true;
        if (g_audio_client != nullptr) g_audio_client->Start();
    }
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeFlush(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    ComScope com;
    if (g_audio_client == nullptr) return;
    g_audio_client->Stop();
    g_audio_primed = false;
    remember_played_and_reset_locked();
    g_audio_client->Reset();
    if (g_audio_started) g_audio_client->Start();
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeDrain(JNIEnv*, jclass) {
    const auto deadline = GetTickCount64() + 1000;
    while (GetTickCount64() < deadline) {
        {
            std::lock_guard<std::mutex> guard(g_audio_mutex);
            ComScope com;
            if (g_audio_client == nullptr) return;
            UINT32 padding = 0;
            if (FAILED(g_audio_client->GetCurrentPadding(&padding)) || padding == 0) {
                // Emptied on purpose at the end of a track, not run dry.
                g_audio_primed = false;
                return;
            }
        }
        Sleep(2);
    }
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeClose(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    ComScope com;
    release_audio_locked();
}

JNIEXPORT jstring JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeDeviceName(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    return env->NewString(
        reinterpret_cast<const jchar*>(g_audio_device_name.c_str()),
        static_cast<jsize>(g_audio_device_name.size()));
}

JNIEXPORT jstring JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeDeviceBus(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    return env->NewString(
        reinterpret_cast<const jchar*>(g_audio_device_bus.c_str()),
        static_cast<jsize>(g_audio_device_bus.size()));
}

JNIEXPORT jstring JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsAudio_nativeLastError(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> guard(g_audio_mutex);
    return env->NewString(
        reinterpret_cast<const jchar*>(g_audio_error.c_str()),
        static_cast<jsize>(g_audio_error.size()));
}

// Windows' Settings > Accessibility > Visual effects > "Animation effects" switch, off = reduce motion.
JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_desktop_DesktopWindowsFrame_nativeAnimationsOff(JNIEnv*, jclass) {
    BOOL on = TRUE;
    if (!SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, &on, 0)) return JNI_FALSE;
    return on ? JNI_FALSE : JNI_TRUE;
}

}  // extern "C"

