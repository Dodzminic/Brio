import com.sun.jna.*;
import com.sun.jna.ptr.*;
import java.io.*;
import java.lang.instrument.Instrumentation;
import java.util.*;

/** Development only: reports how much of each Windows heap is in use and how much is empty. Argument: output file. */
public class NativeHeapReport {
    public static void agentmain(String args, Instrumentation i) { new Thread(() -> run(args), "perf-heaps").start(); }
    static void run(String args) {
        try (PrintWriter out = new PrintWriter(new FileWriter(args))) {
            try {
                Function getHeaps = Function.getFunction("kernel32", "GetProcessHeaps");
                Function summary = Function.getFunction("kernel32", "HeapSummary");
                Memory list = new Memory(8 * 256);
                int n = getHeaps.invokeInt(new Object[]{256, list});
                out.println("heaps " + n);
                for (int h = 0; h < n; h++) {
                    Pointer heap = list.getPointer(h * 8L);
                    Memory s = new Memory(40); s.clear(); s.setInt(0, 40);
                    if (summary.invokeInt(new Object[]{heap, 0, s}) == 0) { out.println(h + " no summary"); continue; }
                    long used = s.getLong(8), committed = s.getLong(16), reserved = s.getLong(24);
                    out.printf("heap %d used %.1f MB committed %.1f MB reserved %.1f MB%n", h, used / 1048576.0, committed / 1048576.0, reserved / 1048576.0);
                }
            } catch (Throwable t) { t.printStackTrace(out); }
            out.println("done");
        } catch (IOException ignored) { }
    }
}
