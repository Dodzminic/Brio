# Lists where a process' committed memory is, by kind and by size of the block it was reserved in.
param([int]$ProcessId, [int]$Top = 25)
Add-Type -TypeDefinition @"
using System; using System.Collections.Generic; using System.Linq; using System.Runtime.InteropServices;
public static class BrioRegions {
  [StructLayout(LayoutKind.Sequential)] struct MBI { public IntPtr Base, AllocBase; public uint AllocProtect; public uint Pad; public IntPtr Size; public uint State, Protect, Type; public uint Pad2; }
  [DllImport("kernel32", SetLastError=true)] static extern IntPtr OpenProcess(uint a, bool i, int p);
  [DllImport("kernel32")] static extern IntPtr VirtualQueryEx(IntPtr h, IntPtr a, out MBI m, IntPtr l);
  [DllImport("kernel32")] static extern bool CloseHandle(IntPtr h);
  public class R { public long Base, Commit, Reserve; public string Kind; public uint Protect; }
  public static List<R> Walk(int pid) {
    var h = OpenProcess(0x410, false, pid); if (h == IntPtr.Zero) throw new Exception("open " + Marshal.GetLastWin32Error());
    var all = new Dictionary<long, R>(); long at = 0; MBI m;
    while (VirtualQueryEx(h, new IntPtr(at), out m, new IntPtr(Marshal.SizeOf(typeof(MBI)))) != IntPtr.Zero) {
      long size = m.Size.ToInt64(); if (size <= 0) break;
      if (m.State != 0x10000) { long b = m.AllocBase.ToInt64(); R r;
        if (!all.TryGetValue(b, out r)) { r = new R { Base = b, Kind = m.Type == 0x20000 ? "private" : m.Type == 0x40000 ? "mapped" : "image", Protect = m.AllocProtect }; all[b] = r; }
        r.Reserve += size; if (m.State == 0x1000) r.Commit += size; }
      at = m.Base.ToInt64() + size; }
    CloseHandle(h); return all.Values.ToList(); }
}
"@
$r = [BrioRegions]::Walk($ProcessId)
$r | Group-Object Kind | ForEach-Object { [pscustomobject]@{ Kind = $_.Name; Blocks = $_.Count; CommitMB = [math]::Round(($_.Group | Measure-Object Commit -Sum).Sum / 1MB) } } | Format-Table -AutoSize
"Private blocks by reserved size"
$r | Where-Object Kind -eq 'private' | Group-Object { [math]::Round([math]::Log([math]::Max($_.Reserve, 4096), 2)) } | Sort-Object { [int]$_.Name } | ForEach-Object {
    [pscustomobject]@{ AboutSizeKB = [math]::Pow(2, [int]$_.Name) / 1KB; Blocks = $_.Count; CommitMB = [math]::Round(($_.Group | Measure-Object Commit -Sum).Sum / 1MB, 1) } } | Format-Table -AutoSize
"Largest private blocks"
$r | Where-Object Kind -eq 'private' | Sort-Object Commit -Descending | Select-Object -First $Top | ForEach-Object {
    '{0:x12}  commit {1,7:n1} MB  reserve {2,9:n1} MB  protect 0x{3:x}' -f $_.Base, ($_.Commit / 1MB), ($_.Reserve / 1MB), $_.Protect }
