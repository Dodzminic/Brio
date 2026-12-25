# Makes the jpackage-built Windows installer safe to uninstall and to upgrade from.
#
# jpackage's MSI deletes its whole install folder on uninstall (WixRemoveFolderEx on INSTALLDIR),
# including files it never installed. ReChord 1.21.35 and 1.21.37 let users pick that folder, so
# choosing a shared one such as AppData\Local and later uninstalling, or updating (which uninstalls
# the old version first), wiped other apps' data. This script, run on every built .msi and .exe:
#   1. drops the recursive delete, so uninstall removes only the files the installer put there;
#   2. gives every component a GUID of ReChord's own instead of jpackage's path-derived one;
#   3. before the old version is removed, deletes the registry value that old version's recursive
#      delete reads its folder from, so updating from 1.21.35/1.21.37 cannot wipe a custom folder.
#   4. makes the folder page safe to offer again; see Add-FolderChoice;
#   5. closes a running Brio before its files are touched; see Add-QuitFirst;
#   6. asks for administrator permission; see Add-AdminPrompt.
param(
    [Parameter(Mandatory = $true)][string]$Path,
    [Parameter(Mandatory = $true)][string]$RegistryKey,  # e.g. Software\ReChord contributors\ReChord
    [Parameter(Mandatory = $true)][string]$ProductName,
    [string]$LauncherName = $ProductName
)
$ErrorActionPreference = 'Stop'

function Invoke-Com($obj, [string]$member, [System.Reflection.BindingFlags]$kind, [object[]]$params = $null) {
    $obj.GetType().InvokeMember($member, $kind, $null, $obj, $params)
}
$call = [System.Reflection.BindingFlags]::InvokeMethod
$get = [System.Reflection.BindingFlags]::GetProperty
$set = [System.Reflection.BindingFlags]::SetProperty

function Invoke-Sql($db, [string]$sql, [object[]]$values = @(), [int]$Columns = 1) {
    $view = Invoke-Com $db 'OpenView' $call @($sql)
    if ($values.Count -gt 0) {
        $installer = New-Object -ComObject WindowsInstaller.Installer
        $record = Invoke-Com $installer 'CreateRecord' $call @($values.Count)
        for ($i = 0; $i -lt $values.Count; $i++) {
            if ($values[$i] -is [int]) { Invoke-Com $record 'IntegerData' $set @(($i + 1), $values[$i]) | Out-Null }
            else { Invoke-Com $record 'StringData' $set @(($i + 1), [string]$values[$i]) | Out-Null }
        }
        Invoke-Com $view 'Execute' $call @($record) | Out-Null
    } else {
        Invoke-Com $view 'Execute' $call | Out-Null
    }
    $rows = @()
    if ($sql -match '^\s*SELECT') {
        while ($r = Invoke-Com $view 'Fetch' $call) {
            if ($Columns -eq 1) { $rows += ,(Invoke-Com $r 'StringData' $get @(1)) }
            else {
                $fields = @(); for ($c = 1; $c -le $Columns; $c++) { $fields += Invoke-Com $r 'StringData' $get @([int]$c) }
                $rows += ,$fields
            }
        }
    }
    Invoke-Com $view 'Close' $call | Out-Null
    $rows
}

function Protect-Msi([string]$msi) {
    $installer = New-Object -ComObject WindowsInstaller.Installer
    $db = Invoke-Com $installer 'OpenDatabase' $call @($msi, 1)  # 1 = transact
    try { Update-Msi $db $msi; Add-FolderChoice $db; Add-QuitFirst $db; Add-AdminPrompt $db } finally {
        [System.Runtime.InteropServices.Marshal]::ReleaseComObject($db) | Out-Null
        [System.Runtime.InteropServices.Marshal]::ReleaseComObject($installer) | Out-Null
        # The COM views and records keep the file open until collected, and the exe step rewrites it next.
        [GC]::Collect(); [GC]::WaitForPendingFinalizers()
    }
}

function Update-Msi($db, [string]$msi) {
    if ((Invoke-Sql $db "SELECT ``Action`` FROM ``CustomAction`` WHERE ``Action``='RcForgetOldInstallDir'").Count -gt 0) {
        Write-Host "harden-installer: $msi already patched"
        return
    }
    $removals = Invoke-Sql $db 'SELECT `WixRemoveFolderEx` FROM `WixRemoveFolderEx`'
    if ($removals.Count -eq 0) { throw "harden-installer: no WixRemoveFolderEx row in $msi; jpackage changed, check the patch" }
    Invoke-Sql $db 'DELETE FROM `WixRemoveFolderEx`' | Out-Null

    # jpackage derives each component's GUID from the file's path inside the app (runtime\bin\java.dll…),
    # so every jpackage app shares them: BitChord and ReChord had 258 in common, and Windows Installer
    # then treats those files as one shared part, leaving them behind or removing them for the wrong app.
    # Re-derive each from the old GUID and the product name: stable across ReChord builds, ReChord's own.
    $md5 = [System.Security.Cryptography.MD5]::Create()
    foreach ($row in (Invoke-Sql $db 'SELECT `Component`, `ComponentId` FROM `Component`' -Columns 2)) {
        $component, $guid = $row
        if (-not $guid) { continue }
        $bytes = $md5.ComputeHash([System.Text.Encoding]::UTF8.GetBytes("$ProductName|$guid"))
        $bytes[6] = ($bytes[6] -band 0x0F) -bor 0x30  # name-based (version 3) UUID
        $bytes[8] = ($bytes[8] -band 0x3F) -bor 0x80
        $hex = -join ($bytes | ForEach-Object { $_.ToString('X2') })
        $own = '{' + $hex.Substring(0, 8) + '-' + $hex.Substring(8, 4) + '-' + $hex.Substring(12, 4) + '-' + $hex.Substring(16, 4) + '-' + $hex.Substring(20, 12) + '}'
        Invoke-Sql $db 'UPDATE `Component` SET `ComponentId` = ? WHERE `Component` = ?' @($own, $component) | Out-Null
    }

    # Type 51 sets a property; type 50 + 64 runs the exe that property names and ignores its exit code
    # (the key is often absent). Sequenced just before RemoveExistingProducts (798), which uninstalls
    # the old version: that uninstall's AppSearch then finds no folder to delete recursively.
    Invoke-Sql $db 'INSERT INTO `CustomAction` (`Action`, `Type`, `Source`, `Target`) VALUES (?, ?, ?, ?)' @('RcSetRegExe', 51, 'RC_REG_EXE', '[SystemFolder]reg.exe') | Out-Null
    Invoke-Sql $db 'INSERT INTO `CustomAction` (`Action`, `Type`, `Source`, `Target`) VALUES (?, ?, ?, ?)' @('RcForgetOldInstallDir', 114, 'RC_REG_EXE', "delete `"HKCU\$RegistryKey`" /f") | Out-Null
    Invoke-Sql $db 'INSERT INTO `InstallExecuteSequence` (`Action`, `Condition`, `Sequence`) VALUES (?, ?, ?)' @('RcSetRegExe', 'JP_UPGRADABLE_FOUND', 796) | Out-Null
    Invoke-Sql $db 'INSERT INTO `InstallExecuteSequence` (`Action`, `Condition`, `Sequence`) VALUES (?, ?, ?)' @('RcForgetOldInstallDir', 'JP_UPGRADABLE_FOUND', 797) | Out-Null
    Invoke-Com $db 'Commit' $call | Out-Null
    Write-Host "harden-installer: patched $msi"
}

# Lets people choose the install folder without the harm that once did: the page offers the usual
# folder, and whatever is picked
#   1. ends in a folder of the app's own, so its files never mix with others' (D:\ becomes D:\Brio);
#   2. is not one only administrators can write to, as Brio is still installed for one user;
#   3. is remembered, for the next update to go to and for uninstall to find. jpackage's components
#      are keyed on the registry, so Windows Installer cannot tell from them where the files are.
function Add-FolderChoice($db) {
    if ((Invoke-Sql $db "SELECT ``Action`` FROM ``CustomAction`` WHERE ``Action``='RcKeepInstallDir'").Count -gt 0) { return }
    if ((Invoke-Sql $db "SELECT ``Dialog`` FROM ``Dialog`` WHERE ``Dialog``='InstallDirDlg'").Count -eq 0) { return }

    # Remembered beside what jpackage writes under Software\<vendor>\<name>\<version>.
    $row = Invoke-Sql $db 'SELECT `Key`, `Component_`, `Name` FROM `Registry`' -Columns 3 |
        Where-Object { $_[2] -eq 'ProductCode' -and $_[1] -like 'cfile*' } | Select-Object -First 1
    if (-not $row) { throw 'harden-installer: no file component with a registry key; jpackage changed, check the patch' }
    $key = Split-Path $row[0]
    Invoke-Sql $db 'INSERT INTO `Registry` (`Registry`, `Root`, `Key`, `Name`, `Value`, `Component_`) VALUES (?, ?, ?, ?, ?, ?)' @('RcInstallDir', 1, $key, 'InstallDir', '[INSTALLDIR]', $row[1]) | Out-Null
    # Type 0 + 16: a folder, and only if it is still there, in the 64-bit registry.
    Invoke-Sql $db 'INSERT INTO `RegLocator` (`Signature_`, `Root`, `Key`, `Name`, `Type`) VALUES (?, ?, ?, ?, ?)' @('RcInstallDirSearch', 1, $key, 'InstallDir', 16) | Out-Null
    Invoke-Sql $db 'INSERT INTO `AppSearch` (`Property`, `Signature_`) VALUES (?, ?)' @('RC_KNOWN_DIR', 'RcInstallDirSearch') | Out-Null
    Invoke-Sql $db 'INSERT INTO `CustomAction` (`Action`, `Type`, `Source`, `Target`) VALUES (?, ?, ?, ?)' @('RcKeepInstallDir', 51, 'INSTALLDIR', '[RC_KNOWN_DIR]') | Out-Null
    foreach ($table in 'InstallUISequence', 'InstallExecuteSequence') {
        Invoke-Sql $db "INSERT INTO ``$table`` (``Action``, ``Condition``, ``Sequence``) VALUES (?, ?, ?)" @('RcKeepInstallDir', 'RC_KNOWN_DIR AND NOT INSTALLDIR', 790) | Out-Null
    }
    # Where an update starts out: its own old folder, which needs no warning about not being empty.
    Invoke-Sql $db 'INSERT INTO `CustomAction` (`Action`, `Type`, `Source`, `Target`) VALUES (?, ?, ?, ?)' @('RcOfferedDir', 51, 'RC_OFFERED_DIR', '[INSTALLDIR]') | Out-Null
    Invoke-Sql $db 'INSERT INTO `InstallUISequence` (`Action`, `Condition`, `Sequence`) VALUES (?, ?, ?)' @('RcOfferedDir', '', 1001) | Out-Null

    # An empty folder property would match everything, hence each one's own check.
    $locked = '(' + (('ProgramFiles64Folder', 'ProgramFilesFolder', 'WindowsFolder' | ForEach-Object { "($_ AND INSTALLDIR ~<< $_)" }) -join ' OR ') + ')'
    $next = Invoke-Sql $db "SELECT ``Event``, ``Argument``, ``Condition``, ``Ordering`` FROM ``ControlEvent`` WHERE ``Dialog_``='InstallDirDlg' AND ``Control_``='Next'" -Columns 4
    if (($next | Where-Object { $_[0] -eq 'NewDialog' }).Count -lt 3) { throw 'harden-installer: the folder page changed, check the patch' }
    Invoke-Sql $db "DELETE FROM ``ControlEvent`` WHERE ``Dialog_``='InstallDirDlg' AND ``Control_``='Next'" | Out-Null
    $events = foreach ($e in $next) {
        $when = $e[2]
        if ($e[0] -eq 'NewDialog') { $when = "($when) AND NOT $locked" }
        if ($e[1] -eq 'InstallDirNotEmptyDlg') { $when += ' AND NOT (JP_UPGRADABLE_FOUND AND INSTALLDIR ~= RC_OFFERED_DIR)' }
        $order = [int]$e[3]
        if ($order -gt 1) { $order += 10 }
        ,@($e[0], $e[1], $when, $order)
    }
    $events += ,@('[INSTALLDIR]', "[INSTALLDIR]$ProductName\", "NOT (INSTALLDIR ~>> `"\$ProductName\`")", 2)
    $events += ,@('SetTargetPath', 'INSTALLDIR', '1', 3)
    $events += ,@('SpawnDialog', 'RcLockedDirDlg', $locked, 4)

    Invoke-Sql $db 'INSERT INTO `Dialog` (`Dialog`, `HCentering`, `VCentering`, `Width`, `Height`, `Attributes`, `Title`, `Control_First`, `Control_Default`, `Control_Cancel`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)' @('RcLockedDirDlg', 50, 50, 260, 85, 7, '[ProductName] Setup', 'OK', 'OK', 'OK') | Out-Null
    $control = 'INSERT INTO `Control` (`Dialog_`, `Control`, `Type`, `X`, `Y`, `Width`, `Height`, `Attributes`, `Text`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)'
    Invoke-Sql $db $control @('RcLockedDirDlg', 'Text', 'Text', 20, 12, 220, 36, 3, 'Windows keeps this folder for administrators. Please choose another one, such as a folder on your other drive.') | Out-Null
    Invoke-Sql $db $control @('RcLockedDirDlg', 'OK', 'PushButton', 102, 57, 56, 17, 3, 'OK') | Out-Null
    $insert = 'INSERT INTO `ControlEvent` (`Dialog_`, `Control_`, `Event`, `Argument`, `Condition`, `Ordering`) VALUES (?, ?, ?, ?, ?, ?)'
    Invoke-Sql $db $insert @('RcLockedDirDlg', 'OK', 'EndDialog', 'Return', '1', 1) | Out-Null
    foreach ($e in $events) { Invoke-Sql $db $insert (@('InstallDirDlg', 'Next') + $e) | Out-Null }

    Invoke-Sql $db "UPDATE ``Control`` SET ``Text`` = ? WHERE ``Dialog_``='InstallDirDlg' AND ``Control``='FolderLabel'" @("Install [ProductName] to: (it always gets its own `"$ProductName`" folder, so D:\ becomes D:\$ProductName)") | Out-Null
    Invoke-Com $db 'Commit' $call | Out-Null
    Write-Host 'harden-installer: the install folder can be chosen'
}

# Uninstalling 1.22.10 with it open in the tray reported success but left it running with a third of
# its files behind: Windows cannot close the launcher, which has no window, and then closes neither.
# So the installed version closes itself first. The registry names the program that knows --quit;
# versions before this one have no such value and are never started, as they would open instead.
#
# The old version is still removed before the update's own transaction (798). Moved inside it, a failed
# update brought the files back but not the entry in Installed apps: Windows cannot restore that for one user.
function Add-QuitFirst($db) {
    if ((Invoke-Sql $db "SELECT ``Action`` FROM ``CustomAction`` WHERE ``Action``='RcQuitRunning'").Count -gt 0) { return }
    $row = Invoke-Sql $db 'SELECT `Key`, `Component_`, `Name` FROM `Registry`' -Columns 3 |
        Where-Object { $_[2] -eq 'ProductCode' -and $_[1] -like 'cfile*' } | Select-Object -First 1
    if (-not $row) { throw 'harden-installer: no file component with a registry key; jpackage changed, check the patch' }
    $key = Split-Path $row[0]
    $launcher = Invoke-Sql $db 'SELECT `FileName` FROM `File`' | ForEach-Object { ($_ -split '\|')[-1] } | Where-Object { $_ -eq "$LauncherName.exe" }
    if (-not $launcher) { throw "harden-installer: no $LauncherName.exe in the package" }
    Invoke-Sql $db 'INSERT INTO `Registry` (`Registry`, `Root`, `Key`, `Name`, `Value`, `Component_`) VALUES (?, ?, ?, ?, ?, ?)' @('RcQuitExe', 1, $key, 'QuitExe', "[INSTALLDIR]$LauncherName.exe", $row[1]) | Out-Null
    # Type 2 + 16: the value as it is, from the 64-bit registry.
    Invoke-Sql $db 'INSERT INTO `RegLocator` (`Signature_`, `Root`, `Key`, `Name`, `Type`) VALUES (?, ?, ?, ?, ?)' @('RcQuitExeSearch', 1, $key, 'QuitExe', 18) | Out-Null
    Invoke-Sql $db 'INSERT INTO `AppSearch` (`Property`, `Signature_`) VALUES (?, ?)' @('RC_QUIT_EXE', 'RcQuitExeSearch') | Out-Null
    Invoke-Sql $db 'INSERT INTO `CustomAction` (`Action`, `Type`, `Source`, `Target`) VALUES (?, ?, ?, ?)' @('RcQuitRunning', 114, 'RC_QUIT_EXE', '--quit') | Out-Null
    Invoke-Sql $db 'INSERT INTO `InstallExecuteSequence` (`Action`, `Condition`, `Sequence`) VALUES (?, ?, ?)' @('RcQuitRunning', 'RC_QUIT_EXE AND NOT UPGRADINGPRODUCTCODE', 795) | Out-Null
    Invoke-Com $db 'Commit' $call | Out-Null
    Write-Host 'harden-installer: closes a running copy first'
}

# Removing files from a drive other than C: makes Windows Installer change the owner of its backup files,
# which it may not do for a user without administrator rights: error 1926, once for every file. jpackage
# marks a per-user package as needing no such rights (bit 8); without the mark Windows asks for them.
# Brio is still installed for the current user only. See docs/brio-reliability-report.md.
function Add-AdminPrompt($db) {
    $summary = Invoke-Com $db 'SummaryInformation' $get @(1)
    $flags = [int](Invoke-Com $summary 'Property' $get @(15))
    if (-not ($flags -band 8)) { return }
    Invoke-Com $summary 'Property' $set @(15, ($flags -band (-bnot 8))) | Out-Null
    Invoke-Com $summary 'Persist' $call | Out-Null
    Invoke-Com $db 'Commit' $call | Out-Null
    Write-Host 'harden-installer: asks for administrator permission'
}

Add-Type @'
using System; using System.IO; using System.Runtime.InteropServices;
public static class RcExeMsi {
  [DllImport("kernel32", SetLastError=true, CharSet=CharSet.Unicode)] static extern IntPtr LoadLibraryEx(string f, IntPtr h, uint fl);
  [DllImport("kernel32")] static extern bool FreeLibrary(IntPtr m);
  [DllImport("kernel32", CharSet=CharSet.Unicode)] static extern IntPtr FindResource(IntPtr m, string n, IntPtr t);
  [DllImport("kernel32")] static extern IntPtr LoadResource(IntPtr m, IntPtr r);
  [DllImport("kernel32")] static extern IntPtr LockResource(IntPtr r);
  [DllImport("kernel32")] static extern uint SizeofResource(IntPtr m, IntPtr r);
  delegate bool LangProc(IntPtr m, IntPtr t, IntPtr n, ushort lang, IntPtr p);
  [DllImport("kernel32", CharSet=CharSet.Unicode)] static extern bool EnumResourceLanguages(IntPtr m, IntPtr t, string n, LangProc cb, IntPtr p);
  [DllImport("kernel32", SetLastError=true, CharSet=CharSet.Unicode)] static extern IntPtr BeginUpdateResource(string f, bool del);
  [DllImport("kernel32", SetLastError=true, CharSet=CharSet.Unicode)] static extern bool UpdateResource(IntPtr h, IntPtr t, string n, ushort lang, byte[] d, uint size);
  [DllImport("kernel32", SetLastError=true)] static extern bool EndUpdateResource(IntPtr h, bool discard);
  static readonly IntPtr RCDATA = (IntPtr)10;
  public static ushort Extract(string exe, string msiOut) {
    IntPtr m = LoadLibraryEx(exe, IntPtr.Zero, 2);
    if (m == IntPtr.Zero) throw new Exception("cannot open " + exe);
    try {
      IntPtr r = FindResource(m, "MSI", RCDATA);
      if (r == IntPtr.Zero) throw new Exception("no MSI resource in " + exe);
      uint size = SizeofResource(m, r);
      byte[] data = new byte[size];
      Marshal.Copy(LockResource(LoadResource(m, r)), data, 0, (int)size);
      File.WriteAllBytes(msiOut, data);
      ushort found = 0;
      EnumResourceLanguages(m, RCDATA, "MSI", (a, b, c, lang, d) => { found = lang; return false; }, IntPtr.Zero);
      return found;
    } finally { FreeLibrary(m); }
  }
  public static void Replace(string exe, string msi, ushort lang) {
    byte[] data = File.ReadAllBytes(msi);
    IntPtr h = BeginUpdateResource(exe, false);
    if (h == IntPtr.Zero) throw new Exception("BeginUpdateResource failed " + Marshal.GetLastWin32Error());
    if (!UpdateResource(h, RCDATA, "MSI", lang, data, (uint)data.Length)) { EndUpdateResource(h, true); throw new Exception("UpdateResource failed " + Marshal.GetLastWin32Error()); }
    if (!EndUpdateResource(h, false)) throw new Exception("EndUpdateResource failed " + Marshal.GetLastWin32Error());
  }
}
'@

$file = (Resolve-Path $Path).Path
if ($file -like '*.msi') {
    Protect-Msi $file
} elseif ($file -like '*.exe') {
    $tmp = Join-Path ([System.IO.Path]::GetTempPath()) ("rc-harden-" + [guid]::NewGuid() + ".msi")
    try {
        $lang = [RcExeMsi]::Extract($file, $tmp)
        Protect-Msi $tmp
        [RcExeMsi]::Replace($file, $tmp, $lang)
        Write-Host "harden-installer: replaced the MSI inside $file"
    } finally { Remove-Item $tmp -ErrorAction SilentlyContinue }
} else {
    throw "harden-installer: expected an .msi or .exe, got $file"
}
