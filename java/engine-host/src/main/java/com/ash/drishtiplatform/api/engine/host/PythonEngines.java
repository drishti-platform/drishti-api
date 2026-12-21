/*
 * Drishti Engine · engines by contract, proven with a JDK only.
 *
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
 * All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL.
 *
 * This file is the confidential and proprietary property of Ashutosh Sinha.
 * Unauthorised copying, use, modification, distribution or disclosure of this
 * file, via any medium, is strictly prohibited except with the express prior
 * written permission of the copyright holder.
 *
 * See the LICENSE file in the root of this repository for the full terms.
 */
package com.ash.drishtiplatform.api.engine.host;

import com.ash.drishtiplatform.api.engine.Descriptor;
import com.ash.drishtiplatform.api.engine.Descriptors;
import com.ash.drishtiplatform.api.engine.Engine;
import com.ash.drishtiplatform.api.engine.text.Canonical;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The Python engines a module declares, with no JAR (section 17.9): the rows of its manifest, a descriptor file for each, and the module's Python
 * code. Read once at discovery: every file is hashed, one SHA-384 stands for all of it (the pin and the certificates name that digest), and
 * no author code runs. The bytes are not kept: when an engine starts they are read again and must hash as they did, so the code
 * that runs is the code that was checked, or the engine is refused in words.
 */
public final class PythonEngines {

    /** Where the descriptors are, relative to the module: {@code engines/descriptors/<id>.engine.yaml}. */
    public static final String DESCRIPTORS = "engines/descriptors/";
    /** The most bytes of code (unpacked wheels included) a module's Python engines may hold. */
    public static final long MAX_BYTES = 64L << 20;
    /** The most code files a module's Python engines may hold. */
    public static final int MAX_FILES = 5000;

    private static final String FORM = "drishti-python-engines 1";
    private static final Set<String> RESERVED = Set.of("con", "prn", "aux", "nul", "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
            "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9");
    /** Code-point order of the paths (a {@code String}'s own order differs above the basic plane). */
    private static final Comparator<String> CODE_POINTS = (a, b) -> Arrays.compare(a.codePoints().toArray(), b.codePoints().toArray());

    /** One engine of the manifest: its id and its entry point, {@code package.module:Class}. */
    public record Row(String id, String entry) {}

    /**
     * What a host read of a module's manifest.
     *
     * @param module   the module id
     * @param folder   the module's folder
     * @param rows     the engines it declares
     * @param path     its Python folders, relative to the module
     * @param wheels   the wheels it carries, relative to the module
     * @param sections the manifest's {@code engines} and {@code python} sections as parsed values, by name: part of the digest
     * @param sha256   the package's hash list (path to SHA-256), or null for a source folder that has none
     * @param problems what already blocks these engines (such as a library the node's Python lacks), empty for nothing
     */
    public record Source(String module, Path folder, List<Row> rows, List<String> path, List<String> wheels, Map<String, Object> sections,
            Map<String, String> sha256, List<Problem> problems) {

        public Source {
            folder = folder.toAbsolutePath().normalize();
            rows = List.copyOf(rows);
            path = List.copyOf(path);
            wheels = List.copyOf(wheels);
            problems = List.copyOf(problems);
        }
    }

    /** Makes the one generic engine that runs a Python class in a supervised worker; a host supplies it. */
    @FunctionalInterface
    public interface Maker {

        /** The engine of {@code descriptor} that runs {@code entry} ({@code package.module:Class}) of {@code code}. */
        Engine make(Descriptor descriptor, String entry, PythonEngines code) throws ReflectiveOperationException;
    }

    /** Why the code of a module cannot be used, in words. */
    private static final class Unusable extends IOException {
        private static final long serialVersionUID = 1L;

        Unusable(String words) {
            super(words);
        }
    }

    private final Source source;
    private final SortedMap<String, String> code;
    private final Map<String, String> descriptors;
    private final String digest;

    private PythonEngines(Source source, SortedMap<String, String> code, Map<String, String> descriptors, String digest) {
        this.source = source;
        this.code = code;
        this.descriptors = descriptors;
        this.digest = digest;
    }

    /** Reads and hashes the module's code and descriptors; an {@link IOException} says in words why they cannot be used. */
    static PythonEngines read(Source s) throws IOException {
        SortedMap<String, String> code = new TreeMap<>(CODE_POINTS);
        files(s).forEach((k, b) -> code.put(k, Canonical.sha384(b)));
        Map<String, String> descriptors = new LinkedHashMap<>();
        SortedMap<String, String> named = new TreeMap<>(CODE_POINTS);
        for (Row r : s.rows()) {
            String rel = DESCRIPTORS + r.id() + ".engine.yaml";
            if (!Files.isRegularFile(s.folder().resolve(rel), LinkOption.NOFOLLOW_LINKS)) {
                continue;                                               // that engine's own problem: the others are not affected
            }
            byte[] b = checked(s, rel);
            descriptors.put(r.id(), new String(b, StandardCharsets.UTF_8));
            named.put(rel, Canonical.sha384(b));
        }
        code.forEach((k, h) -> named.put("code/" + k, h));
        return new PythonEngines(s, Collections.unmodifiableSortedMap(code), descriptors, digest(s, named));
    }

    /**
     * The digest: SHA-384 over fields, each preceded by its length as eight big-endian bytes: the form's name, the module id, the canonical JSON of
     * the manifest's {@code engines} and {@code python} sections, then for every file in code-point order of its path the path and the
     * SHA-384 of its bytes. Descriptors go under their own path, code under {@code code/<path on the worker>}.
     */
    private static String digest(Source s, SortedMap<String, String> named) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-384");
            field(md, FORM);
            field(md, s.module());
            field(md, Canonical.json(s.sections().getOrDefault("engines", Map.of())));
            field(md, Canonical.json(s.sections().getOrDefault("python", Map.of())));
            named.forEach((p, h) -> {
                field(md, p);
                field(md, h);
            });
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("the JDK has no SHA-384", e);
        }
    }

    private static void field(MessageDigest md, String text) {
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        md.update(ByteBuffer.allocate(8).putLong(b.length).array());
        md.update(b);
    }

    /** The code as the worker's folder holds it (path to bytes), within the caps, every name safe on every operating system. */
    private static SortedMap<String, byte[]> files(Source s) throws IOException {
        SortedMap<String, byte[]> out = new TreeMap<>(CODE_POINTS);
        Map<String, String> folded = new HashMap<>();
        long[] total = {0};
        for (String f : s.path()) {
            Path root = s.folder().resolve(f).normalize();
            if (!root.startsWith(s.folder()) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
                throw new Unusable("its Python folder " + f + " is not a folder of the module");
            }
            List<Path> found;
            try (Stream<Path> walk = Files.walk(root)) {
                found = walk.sorted().toList();
            }
            for (Path p : found) {
                String key = root.relativize(p).toString().replace(p.getFileSystem().getSeparator(), "/");
                if (Files.isSymbolicLink(p)) {
                    throw new Unusable(f + "/" + key + " is a symbolic link; a module holds its own files");
                }
                if (Files.isRegularFile(p) && !compiled(key)) {
                    room(total, Files.size(p));
                    put(out, folded, key, checked(s, s.folder().relativize(p).toString().replace(p.getFileSystem().getSeparator(), "/")));
                }
            }
        }
        for (String w : s.wheels()) {
            try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(checked(s, w)))) {
                for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                    if (!e.isDirectory() && !compiled(e.getName())) {
                        byte[] b = zip.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, MAX_BYTES - total[0] + 1));
                        room(total, b.length);
                        put(out, folded, e.getName(), b);
                    }
                }
            }
        }
        return out;
    }

    private static void room(long[] total, long more) throws Unusable {
        total[0] += more;
        if (total[0] > MAX_BYTES) {
            throw new Unusable("its Python code is more than " + (MAX_BYTES >> 20) + " MB, the most a module's engines may hold; keep data out of the Python folders");
        }
    }

    /** Python's own cache is never the author's code: not packed, not hashed, not run. */
    private static boolean compiled(String key) {
        return key.endsWith(".pyc") || key.startsWith("__pycache__/") || key.contains("/__pycache__/");
    }

    private static void put(SortedMap<String, byte[]> out, Map<String, String> folded, String key, byte[] bytes) throws Unusable {
        String wrong = unsafe(key);
        if (wrong != null) {
            throw new Unusable("the file name '" + key + "' " + wrong);
        }
        for (int i = key.indexOf('/'); ; i = key.indexOf('/', i + 1)) {     // each folder and the file: one spelling
            String part = i < 0 ? key : key.substring(0, i);
            String before = folded.putIfAbsent(Normalizer.normalize(part, Normalizer.Form.NFC).toLowerCase(Locale.ROOT), part);
            if (before != null && !before.equals(part)) {
                throw new Unusable("'" + before + "' and '" + part + "' are one name on a system that ignores case; rename one");
            }
            if (i < 0) {
                break;
            }
        }
        if (out.put(key, bytes) != null) {
            throw new Unusable("'" + key + "' is there twice (in two Python folders or wheels); keep one");
        }
        if (out.size() > MAX_FILES) {
            throw new Unusable("its Python code is more than " + MAX_FILES + " files, the most a module's engines may hold");
        }
    }

    /** Why {@code key} is not a relative path every operating system can hold, or null when it is. */
    static String unsafe(String key) {
        if (key.isEmpty() || key.startsWith("/")) {
            return "is not a path inside the module";
        }
        if (key.chars().anyMatch(c -> c < 32 || c == 127 || "\\:<>\"|?*".indexOf(c) >= 0)) {
            return "holds a character that is not allowed in a file name on every system";
        }
        for (String part : key.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                return "is not a path inside the module";
            }
            if (part.endsWith(".") || part.endsWith(" ")) {
                return "ends a name with a dot or a space, which Windows drops";
            }
            int dot = part.indexOf('.');
            if (RESERVED.contains((dot < 0 ? part : part.substring(0, dot)).strip().toLowerCase(Locale.ROOT))) {
                return "uses a name Windows reserves (" + part + ")";
            }
        }
        return null;
    }

    /** One file of the module, its bytes held against the package's hash list when there is one. */
    private static byte[] checked(Source s, String rel) throws IOException {
        Path p = s.folder().resolve(rel).normalize();
        if (!p.startsWith(s.folder()) || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) {
            throw new Unusable(rel + " is not a file of the module");
        }
        byte[] b;
        try (InputStream in = Files.newInputStream(p)) {
            b = in.readNBytes((int) MAX_BYTES + 1);
        }
        if (b.length > MAX_BYTES) {
            room(new long[] {0}, b.length);
        }
        if (s.sha256() != null) {
            String want = s.sha256().get(rel);
            if (want == null) {
                throw new Unusable(rel + " is not in the package's hash list");
            }
            try {
                if (!want.equalsIgnoreCase(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)))) {
                    throw new Unusable(rel + " is not the file the package's hash list names");
                }
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("the JDK has no SHA-256", e);
            }
        }
        return b;
    }

    /** The module that declares them. */
    public String module() {
        return source.module();
    }

    /** The SHA-384 that stands for the code, the descriptors and the manifest sections, lower-case hex. */
    public String digest() {
        return digest;
    }

    /** The code files on the worker's path, each with the SHA-384 of its bytes. */
    public SortedMap<String, String> code() {
        return code;
    }

    /** The descriptor file's text of {@code id}, or null when the module has none. */
    String descriptor(String id) {
        return descriptors.get(id);
    }

    Source source() {
        return source;
    }

    /** True when the code holds the module of {@code entry}. */
    boolean holds(String entry) {
        int c = entry.indexOf(':');
        String m = (c < 0 ? entry : entry.substring(0, c)).replace('.', '/');
        return code.containsKey(m + ".py") || code.containsKey(m + "/__init__.py");
    }

    /**
     * The code's bytes, read again and held against what was checked at discovery: a file changed, added or taken away since then is refused in words
     * (the module is installed again, or switched off and on, to take a change).
     */
    public SortedMap<String, byte[]> bytes() throws IOException {
        SortedMap<String, byte[]> now = files(source);
        for (Map.Entry<String, String> e : code.entrySet()) {
            byte[] b = now.get(e.getKey());
            if (b == null || !Canonical.sha384(b).equals(e.getValue())) {
                throw new Unusable("the Python file " + e.getKey() + " of module " + module() + (b == null ? " is gone" : " changed") + " since it was checked");
            }
        }
        for (String k : now.keySet()) {
            if (!code.containsKey(k)) {
                throw new Unusable("the Python file " + k + " of module " + module() + " was added since it was checked");
            }
        }
        return now;
    }

    /** The registrations: each row with its descriptor and what blocks it. */
    static List<EngineJar.Registered> registrations(Source s, PythonEngines read, String unusable, Provided provided) {
        List<EngineJar.Registered> out = new ArrayList<>();
        String file = "module " + s.module();
        for (Row r : s.rows()) {
            List<Problem> p = new ArrayList<>(s.problems());
            Descriptor d = null;
            String text = read == null ? null : read.descriptor(r.id());
            if (read == null) {
                p.add(new Problem("ENG-1007", r.id() + ": the Python code of " + file + " cannot be used: " + unusable));
            } else if (text == null) {
                p.add(new Problem("ENG-1003", file + ": " + r.id() + " has no descriptor " + DESCRIPTORS + r.id() + ".engine.yaml"));
            } else {
                try {
                    d = Descriptors.parse(text);
                    if (!d.id().equals(r.id())) {
                        p.add(new Problem("ENG-1003", file + ": " + DESCRIPTORS + r.id() + ".engine.yaml declares the id " + d.id()));
                        d = null;
                    } else {
                        if (d.worker() != null) {
                            p.add(new Problem("ENG-1003", file + ": the descriptor of " + r.id() + " names a worker; module.yaml's entry is the one place that does"));
                        }
                        p.addAll(EngineJar.compatibility(file, d, provided));
                    }
                } catch (IllegalArgumentException e) {
                    p.add(new Problem("ENG-1001", file + ": " + r.id() + ".engine.yaml: " + String.valueOf(e.getMessage()).replaceFirst("^ENG-1001 ", "")));
                }
                if (!read.holds(r.entry())) {
                    p.add(new Problem("ENG-1003", file + ": " + r.id() + ": its entry " + r.entry() + " names a Python module the package does not hold"));
                }
            }
            out.add(new EngineJar.Registered(r.id(), d == null ? "?" : d.version(), d == null ? "?" : d.publisher().name(), r.entry(), d, p, null));
        }
        return out;
    }
}
