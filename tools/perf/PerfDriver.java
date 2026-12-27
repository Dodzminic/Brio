import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.instrument.Instrumentation;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.accessibility.*;
import javax.swing.SwingUtilities;

/**
 * Development only: drives a measured copy from inside, without moving the real mouse. It reads commands from
 * <home>/commands (one a line, appended by brio.sh) and answers each in <home>/answers.
 */
public class PerfDriver {
    static Path home; static PrintWriter answers; static volatile long firstWindow, started = System.nanoTime();
    public static void premain(String args, Instrumentation i) throws Exception {
        home = Path.of(System.getProperty("brio.perf.home"));
        Files.writeString(home.resolve("commands"), ""); 
        answers = new PrintWriter(new FileWriter(home.resolve("answers").toFile()), true);
        Thread t = new Thread(PerfDriver::loop, "perf-driver"); t.setDaemon(true); t.start();
    }
    static volatile String title = "Brio"; // The window the commands go to.
    static Window window() { for (Window w : Window.getWindows()) if (w instanceof Frame f && title.equals(f.getTitle()) && w.isDisplayable()) return w; return null; }
    static void loop() {
        try {
            while (window() == null || !window().isShowing()) Thread.sleep(20);
            firstWindow = System.nanoTime();
            answers.println("window " + ProcessHandle.current().info().startInstant().map(s -> System.currentTimeMillis() - s.toEpochMilli()).orElse(-1L) + " ms after start");
            int done = 0;
            while (true) {
                List<String> lines = Files.readAllLines(home.resolve("commands"));
                for (; done < lines.size(); done++) {
                    String line = lines.get(done).trim(); if (line.isEmpty()) continue;
                    String result; try { result = run(line); } catch (Throwable e) { result = "FAILED " + e; }
                    answers.println((done + 1) + " " + line + " -> " + result);
                }
                Thread.sleep(50);
            }
        } catch (Throwable e) { e.printStackTrace(answers); }
    }
    static String run(String line) throws Exception {
        String[] p = line.split(" ", 2); String arg = p.length > 1 ? p[1] : "";
        switch (p[0]) {
            case "wait": Thread.sleep(Long.parseLong(arg)); return "ok";
            case "tree": { StringBuilder b = new StringBuilder("\n"); onEdt(() -> { walk(window().getAccessibleContext(), 0, b, null, new ArrayList<>()); return null; }); return b.toString(); }
            case "click": { Accessible a = find(arg); if (a == null) return "FAILED not found"; Rectangle r = bounds(a); return clickAt(r.x + r.width / 2, r.y + r.height / 2); }
            case "at": { String[] xy = arg.split(" "); return clickAt(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])); }
            case "atwith": { // ctrl 300 400: a click with that key held.
                String[] v = arg.split(" "); int held = v[0].equals("shift") ? InputEvent.SHIFT_DOWN_MASK : InputEvent.CTRL_DOWN_MASK, x = Integer.parseInt(v[1]), y = Integer.parseInt(v[2]); Component c = target();
                int code = held == InputEvent.SHIFT_DOWN_MASK ? KeyEvent.VK_SHIFT : KeyEvent.VK_CONTROL;
                post(new KeyEvent(c, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), held, code, KeyEvent.CHAR_UNDEFINED)); Thread.sleep(40);
                for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED}) post(new MouseEvent(c, id, System.currentTimeMillis(), held | (id == MouseEvent.MOUSE_PRESSED ? InputEvent.BUTTON1_DOWN_MASK : 0), x, y, 1, false, MouseEvent.BUTTON1)); Thread.sleep(40);
                post(new KeyEvent(c, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED)); return "ok"; }
            case "right": { Accessible a = find(arg); if (a == null) return "FAILED not found"; Rectangle r = bounds(a); Component c = target(); int x = r.x + r.width / 2, y = r.y + r.height / 2; for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED}) { post(new MouseEvent(c, id, System.currentTimeMillis(), id == MouseEvent.MOUSE_PRESSED ? InputEvent.BUTTON3_DOWN_MASK : 0, x, y, 1, false, MouseEvent.BUTTON3)); Thread.sleep(40); } return x + "," + y; }
            case "wheel": { String[] v = arg.split(" "); int n = Integer.parseInt(v[0]), by = Integer.parseInt(v[1]); Component c = target(); for (int k = 0; k < n; k++) { post(new MouseWheelEvent(c, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, (v.length > 2 ? Integer.parseInt(v[2]) : c.getWidth() * 6 / 10), c.getHeight() / 2, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, by)); Thread.sleep(16); } return "ok"; }
            case "hover": { String[] xy = arg.split(" "); Component c = target(); post(new MouseEvent(c, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0, Integer.parseInt(xy[0]), Integer.parseInt(xy[1]), 0, false)); return "ok"; }
            case "turn": { // x y radius fromDegrees toDegrees ms [hold]: drags round a point, as a hand turns a reel; clockwise is positive.
                String[] v = arg.split(" "); double x = Double.parseDouble(v[0]), y = Double.parseDouble(v[1]), r = Double.parseDouble(v[2]), a = Double.parseDouble(v[3]), b = Double.parseDouble(v[4]); int n = Integer.parseInt(v[5]) / 16; Component c = target();
                for (int k = 0; k <= n + 1; k++) { double d = Math.toRadians(a + (b - a) * Math.min(k, n) / n); int px = (int) Math.round(x + r * Math.cos(d)), py = (int) Math.round(y + r * Math.sin(d)); if (k > n && v.length > 6) break;
                    post(new MouseEvent(c, k == 0 ? MouseEvent.MOUSE_PRESSED : k > n ? MouseEvent.MOUSE_RELEASED : MouseEvent.MOUSE_DRAGGED, System.currentTimeMillis(), k > n ? 0 : InputEvent.BUTTON1_DOWN_MASK, px, py, 1, false, k == 0 || k > n ? MouseEvent.BUTTON1 : 0)); Thread.sleep(16); } return "ok"; }
            case "release": { String[] xy = arg.split(" "); post(new MouseEvent(target(), MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, Integer.parseInt(xy[0]), Integer.parseInt(xy[1]), 1, false, MouseEvent.BUTTON1)); return "ok"; }
            case "key": { String[] v = arg.split(" "); int code = KeyEvent.class.getField("VK_" + v[0]).getInt(null); int mods = v.length > 1 && v[1].equals("ctrl") ? InputEvent.CTRL_DOWN_MASK : v.length > 1 && v[1].equals("alt") ? InputEvent.ALT_DOWN_MASK : 0; Component c = target(); post(new KeyEvent(c, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), mods, code, KeyEvent.CHAR_UNDEFINED)); post(new KeyEvent(c, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), mods, code, KeyEvent.CHAR_UNDEFINED)); return "ok"; }
            // hold SPACE 20: one press kept down, as Windows repeats it, then let go.
            case "hold": { String[] v = arg.split(" "); int code = KeyEvent.class.getField("VK_" + v[0]).getInt(null); Component c = target(); for (int i = 0; i < Integer.parseInt(v[1]); i++) { post(new KeyEvent(c, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED)); Thread.sleep(i == 0 ? 500 : 33); } post(new KeyEvent(c, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED)); return "ok"; }
            case "type": { Component c = target(); for (char ch : arg.toCharArray()) { post(new KeyEvent(c, KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED, ch)); Thread.sleep(60); } return "ok"; }
            case "files": { String[] v = arg.split(" ", 3); return dropFiles(Integer.parseInt(v[0]), Integer.parseInt(v[1]), List.of(new File(v[2]))); } // As if dropped from Explorer.
            case "window": title = arg; return window() == null ? "FAILED no such window" : window().getBounds().toString();
            case "close": { Window w = window(); post(new WindowEvent(w, WindowEvent.WINDOW_CLOSING)); return "ok"; }
            case "minimize": onEdt(() -> { ((Frame) window()).setExtendedState(Frame.ICONIFIED); return null; }); return "ok";
            case "restore": onEdt(() -> { ((Frame) window()).setExtendedState(Frame.NORMAL); return null; }); return "ok";
            case "size": { String[] v = arg.split(" "); onEdt(() -> { window().setSize(Integer.parseInt(v[0]), Integer.parseInt(v[1])); return null; }); return "ok"; }
            case "play": { Class<?> k = Class.forName("com.music.bitchord.desktop.DesktopKeys"); Object o = k.getField("INSTANCE").get(null); Object f = k.getMethod("getPlayFiles").invoke(o); List<Path> files; try (var s = Files.walk(Path.of(arg))) { files = s.filter(Files::isRegularFile).filter(x -> !x.toString().endsWith(".jpg")).sorted().toList(); } onEdt(() -> { for (var m : f.getClass().getMethods()) if (m.getName().equals("invoke") && m.getParameterCount() == 1) { m.setAccessible(true); m.invoke(f, files); break; } return null; }); return "ok " + files.size(); }
            case "gc": System.gc(); Thread.sleep(1500); System.gc(); return "used " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576 + " MB";
            case "shot": { Window w = window(); Rectangle r = w.getBounds(); BufferedImage im = new Robot().createScreenCapture(r); javax.imageio.ImageIO.write(im, "png", new File(arg)); return r.toString(); }
            case "front": onEdt(() -> { window().toFront(); return null; }); return "ok";
            case "edt": { // How long the drawing thread keeps something waiting, sampled for the given ms.
                long end = System.nanoTime() + Long.parseLong(arg) * 1_000_000; long[] worst = {0}; int n = 0, slow = 0, bad = 0; double sum = 0;
                while (System.nanoTime() < end) { long t = System.nanoTime(); SwingUtilities.invokeAndWait(() -> { }); double ms = (System.nanoTime() - t) / 1e6; sum += ms; n++; if (ms > 33) slow++; if (ms > 100) bad++; worst[0] = Math.max(worst[0], (long) ms); Thread.sleep(4); }
                return String.format("samples %d mean %.2f ms over33 %d over100 %d worst %d ms", n, sum / n, slow, bad, worst[0]); }
            case "quit": Runtime.getRuntime().halt(0);
            case "style": { // One of the player styles, the poster's edge left as it is.
                Class<?> e = Class.forName("com.music.bitchord.desktop.DesktopPlayerStyle"), k = Class.forName("com.music.bitchord.desktop.DesktopNowPlayingStyle"), d = Class.forName("com.music.bitchord.desktop.PosterEdge");
                Object v = e.getMethod("valueOf", String.class).invoke(null, arg), o = k.getField("INSTANCE").get(null), edge = Class.forName("kotlinx.coroutines.flow.StateFlow").getMethod("getValue").invoke(k.getMethod("getPosterEdge").invoke(o));
                onEdt(() -> { k.getMethod("set", e, d).invoke(o, v, edge); return null; }); return "ok"; }
            case "picker": { // The Player style dialog.
                Class<?> k = Class.forName("com.music.bitchord.desktop.DesktopNowPlayingStyle"); Object f = k.getMethod("getPickerOpen").invoke(k.getField("INSTANCE").get(null));
                onEdt(() -> { Class.forName("kotlinx.coroutines.flow.MutableStateFlow").getMethod("setValue", Object.class).invoke(f, true); return null; }); return "ok"; }
            case "look": { // Changes the appearance at once, as Settings does.
                Class<?> e = Class.forName("com.music.bitchord.desktop.DesktopLook"), k = Class.forName("com.music.bitchord.desktop.DesktopAppearanceSettings"); Object v = e.getMethod("valueOf", String.class).invoke(null, arg);
                onEdt(() -> { k.getMethod("setLook", e).invoke(k.getField("INSTANCE").get(null), v); return null; }); return "ok"; }
            case "frames": return frames(Long.parseLong(arg));
            case "prof": return prof(Long.parseLong(arg));
            case "mem": return mem();
            case "drop": { // art, coil, skia, gpu: empties one cache, to see what it was holding
                switch (arg) {
                    case "art": { Object c = Class.forName("com.music.bitchord.desktop.DesktopArtworkCache").getField("INSTANCE").get(null); Object l = field(c, "images"); l.getClass().getMethod("clear").invoke(l); break; }
                    case "coil": { Object l = coil(); Object m = l.getClass().getMethod("getMemoryCache").invoke(l); if (m != null) { var k = Class.forName("coil3.memory.MemoryCache").getMethod("clear"); k.invoke(m); } break; }
                    case "skia": onEdt(() -> skia("purgeAllCaches")); break;
                    case "gpu": onEdt(() -> { Object d = direct(); var set = d.getClass().getMethod("setResourceCacheLimit", long.class); long was = (Long) d.getClass().getMethod("getResourceCacheLimit").invoke(d); set.invoke(d, 0L); set.invoke(d, was); return null; }); break;
                    default: return "FAILED unknown";
                }
                System.gc(); Thread.sleep(700); System.gc(); Thread.sleep(700); return mem(); }
            default: return "FAILED unknown";
        }
    }
    interface Job<T> { T get() throws Exception; }
    /** Every drawing surface, with how often and how long each drew over the given time. */
    static String frames(long ms) throws Exception {
        List<Component> layers = new ArrayList<>(); for (Window w : Window.getWindows()) if (w.isDisplayable()) layers(w, layers);
        StringBuilder out = new StringBuilder(); List<Object[]> kept = new ArrayList<>();
        for (Component l : layers) { var get = l.getClass().getMethod("getRenderDelegate"); Object was = get.invoke(l); if (was == null) continue; var set = l.getClass().getMethod("setRenderDelegate", get.getReturnType()); List<double[]> times = Collections.synchronizedList(new ArrayList<>());
            Object proxy = java.lang.reflect.Proxy.newProxyInstance(was.getClass().getClassLoader(), new Class<?>[]{get.getReturnType()}, (p, m, a) -> { long t = System.nanoTime(); try { m.setAccessible(true); return m.invoke(was, a); } catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); } finally { if (a != null && a.length >= 4) times.add(new double[]{t / 1e6, (System.nanoTime() - t) / 1e6}); } });
            onEdt(() -> { set.invoke(l, proxy); return null; }); kept.add(new Object[]{l, set, was, times}); }
        Thread.sleep(ms);
        for (Object[] k : kept) { onEdt(() -> { ((java.lang.reflect.Method) k[1]).invoke(k[0], k[2]); return null; }); @SuppressWarnings("unchecked") List<double[]> t = new ArrayList<>((List<double[]>) k[3]); Component c = (Component) k[0]; double sum = 0, worst = 0, gap = 0; int late = 0; for (int i = 0; i < t.size(); i++) { sum += t.get(i)[1]; worst = Math.max(worst, t.get(i)[1]); if (i > 0) { double g = t.get(i)[0] - t.get(i - 1)[0]; gap = Math.max(gap, g); if (g > 25) late++; } }
            Window w = SwingUtilities.getWindowAncestor(c); out.append(String.format("[%s %dx%d showing=%s] %.1f frames/s draw mean %.2f worst %.1f ms, gaps>25ms %d longest %.0f ms; ", w instanceof Frame f ? f.getTitle() : w == null ? "?" : w.getClass().getSimpleName(), c.getWidth(), c.getHeight(), c.isShowing(), t.size() * 1000.0 / ms, t.isEmpty() ? 0 : sum / t.size(), worst, late, gap)); }
        return out.toString();
    }
    static void layers(Container c, List<Component> into) { for (Component k : c.getComponents()) { boolean is = false; for (Class<?> t = k.getClass(); t != null; t = t.getSuperclass()) if (t.getName().equals("org.jetbrains.skiko.SkiaLayer")) is = true; if (is) into.add(k); else if (k instanceof Container q) layers(q, into); } }
    /** Looks at the drawing threads every few ms and counts which of our functions they were in. */
    static String prof(long ms) throws Exception {
        Map<String, Integer> ours = new HashMap<>(), leaf = new HashMap<>(); int n = 0, busy = 0; long end = System.nanoTime() + ms * 1_000_000;
        while (System.nanoTime() < end) { n++; for (var e : Thread.getAllStackTraces().entrySet()) { if (!e.getKey().getName().startsWith("AWT-EventQueue")) continue; StackTraceElement[] st = e.getValue(); if (st.length == 0 || st[0].getMethodName().equals("park") || st[0].getMethodName().startsWith("wait")) continue; busy++; Set<String> seen = new HashSet<>(); for (StackTraceElement f : st) { String c = f.getClassName(); if (c.contains("bitchord") || c.contains("haze") || c.contains("RenderNode") || c.contains("Recomposer") || c.contains("measureAndLayout")) seen.add(c.replaceAll("^com.music.bitchord.", "") + "." + f.getMethodName()); } for (String s : seen) ours.merge(s, 1, Integer::sum); leaf.merge(st[0].getClassName() + "." + st[0].getMethodName(), 1, Integer::sum); } Thread.sleep(5); }
        StringBuilder b = new StringBuilder("samples " + n + " busy " + busy + "\n"); for (var m : List.of(ours, leaf)) { m.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(m == ours ? 40 : 14).forEach(x -> b.append("  ").append(x.getValue()).append(' ').append(x.getKey()).append('\n')); b.append("  --\n"); } return b.toString();
    }
    static Object field(Object o, String name) throws Exception { for (Class<?> t = o.getClass(); t != null; t = t.getSuperclass()) for (var f : t.getDeclaredFields()) if (f.getName().equals(name)) { f.setAccessible(true); return f.get(o); } throw new NoSuchFieldException(name); }
    static Object skia(String call) throws Exception { Object c = Class.forName("org.jetbrains.skia.Graphics").getField("Companion").get(null); return c.getClass().getMethod(call).invoke(c); }
    static Component layer(Container c) { for (Component k : c.getComponents()) { for (Class<?> t = k.getClass(); t != null; t = t.getSuperclass()) if (t.getName().equals("org.jetbrains.skiko.SkiaLayer")) return k; if (k instanceof Container q) { Component f = layer(q); if (f != null) return f; } } return null; }
    static Object direct() throws Exception { return field(field(field(field(layer((Container) window()), "redrawerManager"), "redrawer"), "contextHandler"), "context"); }
    static Object coil() throws Exception { Class<?> s = Class.forName("coil3.SingletonImageLoader"); Object ctx = Class.forName("coil3.PlatformContext").getField("INSTANCE").get(null); return s.getMethod("get", Class.forName("coil3.PlatformContext")).invoke(s.getField("INSTANCE").get(null), ctx); }
    static String mem() throws Exception {
        long private_ = 0, heapUsed = 0, heapCommitted = 0;
        var F = Class.forName("com.sun.jna.Function"); var get = F.getMethod("getFunction", String.class, String.class); var M = Class.forName("com.sun.jna.Memory"); var ptr = Class.forName("com.sun.jna.Pointer");
        Object h = F.getMethod("invokePointer", Object[].class).invoke(get.invoke(null, "kernel32", "GetProcessHeap"), (Object) new Object[0]);
        Object s = M.getConstructor(long.class).newInstance(40L); M.getMethod("clear").invoke(s); ptr.getMethod("setInt", long.class, int.class).invoke(s, 0L, 40);
        F.getMethod("invokeInt", Object[].class).invoke(get.invoke(null, "kernel32", "HeapSummary"), (Object) new Object[]{h, 0, s});
        var gl = ptr.getMethod("getLong", long.class); heapUsed = (Long) gl.invoke(s, 8L); heapCommitted = (Long) gl.invoke(s, 16L);
        Object c = Class.forName("com.music.bitchord.desktop.DesktopArtworkCache").getField("INSTANCE").get(null); Object l = field(c, "images");
        long art = (Long) l.getClass().getMethod("getHeldBytes").invoke(l); int n = ((java.util.Map<?, ?>) field(l, "entries")).size();
        Object m = coil(); m = m.getClass().getMethod("getMemoryCache").invoke(m); var mc = Class.forName("coil3.memory.MemoryCache");
        Runtime r = Runtime.getRuntime();
        return String.format("winheap used %d of %d MB | java used %d of %d MB | artwork %d MB (%d) | coil %d MB | skia cpu %d MB font %d MB", heapUsed >> 20, heapCommitted >> 20, (r.totalMemory() - r.freeMemory()) >> 20, r.totalMemory() >> 20, art >> 20, n,
            m == null ? 0 : (Long) mc.getMethod("getSize").invoke(m) >> 20, ((Number) skia("getResourceCacheTotalUsed")).longValue() >> 20, ((Number) skia("getFontCacheUsed")).longValue() >> 20);
    }
    static <T> T onEdt(Job<T> job) throws Exception { Object[] r = new Object[2]; SwingUtilities.invokeAndWait(() -> { try { r[0] = job.get(); } catch (Exception e) { r[1] = e; } }); if (r[1] != null) throw (Exception) r[1]; @SuppressWarnings("unchecked") T t = (T) r[0]; return t; }
    static void post(AWTEvent e) { Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(e); }
    static java.awt.dnd.DropTarget dropTarget(Component c) { if (c.getDropTarget() != null) return c.getDropTarget(); if (c instanceof Container k) for (Component q : k.getComponents()) { java.awt.dnd.DropTarget t = dropTarget(q); if (t != null) return t; } return null; }
    static String dropFiles(int x, int y, List<File> files) throws Exception { return onEdt(() -> {
        java.awt.dnd.DropTarget t = dropTarget(window()); if (t == null) return "FAILED takes no drops";
        java.awt.datatransfer.Transferable what = new java.awt.datatransfer.Transferable() {
            public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() { return new java.awt.datatransfer.DataFlavor[] { java.awt.datatransfer.DataFlavor.javaFileListFlavor }; }
            public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor f) { return f.equals(java.awt.datatransfer.DataFlavor.javaFileListFlavor); }
            public Object getTransferData(java.awt.datatransfer.DataFlavor f) { return files; } };
        Point at = new Point(x, y); int copy = java.awt.dnd.DnDConstants.ACTION_COPY; boolean[] took = {false};
        class Drag extends java.awt.dnd.DropTargetDragEvent { Drag() { super(t.getDropTargetContext(), at, copy, copy); } public java.awt.datatransfer.Transferable getTransferable() { return what; } public void acceptDrag(int a) { } public void rejectDrag() { } }
        class Drop extends java.awt.dnd.DropTargetDropEvent { Drop() { super(t.getDropTargetContext(), at, copy, copy); } public java.awt.datatransfer.Transferable getTransferable() { return what; } public void acceptDrop(int a) { } public void rejectDrop() { } public void dropComplete(boolean ok) { took[0] = ok; } }
        t.dragEnter(new Drag()); t.dragOver(new Drag()); t.drop(new Drop()); return took[0] ? "taken" : "FAILED not taken"; }); }
    static Component target() { Component c = skia((Container) window()); if (c == null) throw new IllegalStateException("no drawing surface"); return c; }
    static Component skia(Container c) { for (Component k : c.getComponents()) { Class<?> t = k.getClass(); while (t != null) { if (t.getName().equals("org.jetbrains.skiko.SkiaLayer")) { return inner((Container) k); } t = t.getSuperclass(); } if (k instanceof Container q) { Component f = skia(q); if (f != null) return f; } } return null; }
    static Component inner(Container layer) { for (Component k : layer.getComponents()) if (k.getMouseListeners().length > 0) return k; return layer; }
    static String clickAt(int x, int y) throws Exception { Component c = target(); long t = System.currentTimeMillis();
        post(new MouseEvent(c, MouseEvent.MOUSE_MOVED, t, 0, x, y, 0, false)); Thread.sleep(40);
        post(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, t + 40, InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1)); Thread.sleep(40);
        post(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, t + 80, 0, x, y, 1, false, MouseEvent.BUTTON1)); return x + "," + y; }
    static Rectangle bounds(Accessible a) throws Exception { return onEdt(() -> { AccessibleComponent c = a.getAccessibleContext().getAccessibleComponent(); Point p = c.getLocationOnScreen(); Point o = target().getLocationOnScreen(); Dimension d = c.getSize(); return new Rectangle(p.x - o.x, p.y - o.y, d.width, d.height); }); }
    static Accessible find(String name) throws Exception { return onEdt(() -> { List<Accessible> hits = new ArrayList<>(); walk(window().getAccessibleContext(), 0, null, name, hits); return hits.isEmpty() ? null : hits.get(0); }); }
    static void walk(AccessibleContext c, int depth, StringBuilder out, String name, List<Accessible> hits) {
        if (c == null || depth > 60) return;
        for (int k = 0; k < c.getAccessibleChildrenCount(); k++) { Accessible a = c.getAccessibleChild(k); if (a == null) continue; AccessibleContext x = a.getAccessibleContext(); if (x == null) continue;
            String n = x.getAccessibleName(), d = x.getAccessibleDescription();
            if (out != null && ((n != null && !n.isBlank()) || (d != null && !d.isBlank()))) out.append(" ".repeat(Math.min(depth, 12))).append(x.getAccessibleRole()).append(" | ").append(n).append(" | ").append(d).append('\n');
            if (name != null && (name.equals(n) || name.equals(d))) hits.add(a);
            walk(x, depth + 1, out, name, hits); }
    }
}
