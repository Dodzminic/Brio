import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.*;

/** Settings kept in a file of the test profile instead of the registry, so a measured copy never touches the real ones. */
public class PerfPreferences implements PreferencesFactory {
    static final Path FILE = Path.of(System.getProperty("brio.perf.home"), "prefs.properties");
    static final Properties ALL = new Properties();
    static { try (InputStream in = Files.newInputStream(FILE)) { ALL.load(in); } catch (IOException ignored) { } }
    static synchronized void save() { Path next = FILE.resolveSibling(FILE.getFileName() + ".new"); try { try (OutputStream out = Files.newOutputStream(next)) { ALL.store(out, null); } Files.move(next, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE); } catch (IOException e) { throw new UncheckedIOException(e); } }
    private static final Preferences ROOT = new Node(null, "");
    public Preferences systemRoot() { return ROOT; }
    public Preferences userRoot() { return ROOT; }
    static class Node extends AbstractPreferences {
        Node(AbstractPreferences parent, String name) { super(parent, name); }
        String prefix() { return absolutePath() + "|"; }
        protected void putSpi(String k, String v) { synchronized (ALL) { ALL.setProperty(prefix() + k, v); } save(); }
        protected String getSpi(String k) { return ALL.getProperty(prefix() + k); }
        protected void removeSpi(String k) { ALL.remove(prefix() + k); save(); }
        protected void removeNodeSpi() { }
        protected String[] keysSpi() { synchronized (ALL) { return ALL.stringPropertyNames().stream().filter(x -> x.startsWith(prefix())).map(x -> x.substring(prefix().length())).toArray(String[]::new); } }
        protected String[] childrenNamesSpi() { String p = absolutePath().equals("/") ? "/" : absolutePath() + "/"; Set<String> names = new TreeSet<>(); synchronized (ALL) { for (String x : ALL.stringPropertyNames()) { int bar = x.indexOf('|'); if (bar > 0) { String path = x.substring(0, bar); if (path.startsWith(p) && path.length() > p.length()) names.add(path.substring(p.length()).split("/")[0]); } } } return names.toArray(new String[0]); }
        protected AbstractPreferences childSpi(String name) { return new Node(this, name); }
        protected void syncSpi() { }
        protected void flushSpi() { }
    }
}
