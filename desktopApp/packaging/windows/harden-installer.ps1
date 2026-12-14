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
param(
    [Parameter(Mandatory = $true)][string]$Path,
    [Parameter(Mandatory = $true)][string]$RegistryKey,  # e.g. Software\ReChord contributors\ReChord
    [Parameter(Mandatory = $true)][string]$ProductName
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
    try { Update-Msi $db $msi } finally {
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
