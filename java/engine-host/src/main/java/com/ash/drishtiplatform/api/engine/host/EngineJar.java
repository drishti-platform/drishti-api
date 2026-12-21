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

import com.ash.drishtiplatform.api.engine.Assembling;
import com.ash.drishtiplatform.api.engine.Descriptor;
import com.ash.drishtiplatform.api.engine.Descriptors;
import com.ash.drishtiplatform.api.engine.Engine;
import com.ash.drishtiplatform.api.engine.text.Canonical;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * One engine JAR as a host meets it (sections 17.2, 17.3, 17.4 rule 2, 17.5): its registrations, descriptors and classes read as files,
 * each registration matched to its descriptor file, each descriptor checked against what the host provides. Discovery loads no class of
 * the JAR and so runs none of its code (no static initialiser, no constructor, no {@code descriptor()}): a registered class is matched to
 * the descriptor whose id its class file names as a string constant (an engine names it for {@link Descriptors#of}), or, when one class
 * and one descriptor are left, to that one. The checks that need the class ({@code descriptor()} equals the file: {@code ENG-1003}; the
 * capability {@code partition} and {@code Assembling}: {@code ENG-1004}) are made where the engine is first created ({@link #create}).
 * The findings are words with codes; nothing here throws for a bad JAR.
 */
public final class EngineJar implements AutoCloseable {

    /** The services file that registers engine classes. */
    public static final String SERVICES = "META-INF/services/com.ash.drishtiplatform.api.engine.Engine";

    /** One engine the JAR registers. {@code problems}: why it is blocked (empty: it may start). Its class is loaded only when asked for. */
    public static final class Registered {

        private final String id;
        private final String version;
        private final String publisher;
        private final String className;
        private final Descriptor descriptor;
        private final List<Problem> problems;
        private final ClassLoader loader;
        private volatile Class<? extends Engine> type;

        Registered(String id, String version, String publisher, String className, Descriptor descriptor, List<Problem> problems,
                ClassLoader loader) {
            this.id = id;
            this.version = version;
            this.publisher = publisher;
            this.className = className;
            this.descriptor = descriptor;
            this.problems = List.copyOf(problems);
            this.loader = loader;
        }

        /** The descriptor id ({@code ?} when the registration could not be matched). */
        public String id() {
            return id;
        }

        public String version() {
            return version;
        }

        public String publisher() {
            return publisher;
        }

        /** The registered class's name, as the services file gives it; for a Python engine its entry, {@code package.module:Class} (null when no class is registered for the descriptor). */
        public String className() {
            return className;
        }

        /** The descriptor file's content (null when none matched). */
        public Descriptor descriptor() {
            return descriptor;
        }

        public List<Problem> problems() {
            return problems;
        }

        /** True when no check failed. */
        public boolean ok() {
            return problems.isEmpty();
        }

        /**
         * The registered class, loaded by the JAR's loader on the first call and not initialised (no static initialiser runs); null when
         * it cannot be loaded, and for a Python engine (it has no class of its own). Discovery never calls it: a host asks only where it creates or inspects the engine.
         */
        public Class<? extends Engine> type() {
            Class<? extends Engine> t = type;
            if (t == null && className != null && loader != null) {
                try {
                    t = Class.forName(className, false, loader).asSubclass(Engine.class);
                    type = t;
                } catch (ClassNotFoundException | LinkageError | ClassCastException e) {
                    return null;
                }
            }
            return t;
        }

        @Override
        public String toString() {
            return id + " " + version + " (" + className + ")" + (problems.isEmpty() ? "" : " " + problems);
        }
    }

    /** Why an engine was not created: the code ({@code ENG-1003}, {@code ENG-1004}) and one sentence. */
    public static final class Refused extends ReflectiveOperationException {

        private final transient Problem problem;

        Refused(Problem problem, Throwable cause) {
            super(problem.toString(), cause);
            this.problem = problem;
        }

        public String code() {
            return problem.code();
        }

        public Problem problem() {
            return problem;
        }
    }

    private final Path path;
    private final String sha384;
    private final EngineJarLoader loader;
    /** What loads and runs the engine classes: {@link #loader} for a JAR, the host's own loader for the class-path source. */
    private final ClassLoader code;
    private final boolean classPath;
    private final List<String> classes;
    private final List<String> bundled;
    private final List<String> services;
    private final Map<String, String> descriptorFiles;
    private final List<Registered> engines;
    private final List<Problem> problems;
    private final List<String> functionIndex;
    /** The module folder of the Python source ({@link #python}), else null; its code (null when unusable) and what makes its engines. */
    private final Path module;
    private final PythonEngines python;
    private final PythonEngines.Maker maker;

    private EngineJar(Path path, String sha384, EngineJarLoader loader, ClassLoader code, boolean classPath, List<String> classes,
            List<String> bundled, List<String> services, Map<String, String> descriptorFiles, List<Registered> engines, List<Problem> problems, List<String> functionIndex) {
        this(path, sha384, loader, code, classPath, classes, bundled, services, descriptorFiles, engines, problems, functionIndex, null, null, null);
    }

    private EngineJar(Path path, String sha384, EngineJarLoader loader, ClassLoader code, boolean classPath, List<String> classes,
            List<String> bundled, List<String> services, Map<String, String> descriptorFiles, List<Registered> engines, List<Problem> problems, List<String> functionIndex,
            Path module, PythonEngines python, PythonEngines.Maker maker) {
        this.path = path;
        this.sha384 = sha384;
        this.loader = loader;
        this.code = code;
        this.classPath = classPath;
        this.classes = classes;
        this.bundled = bundled;
        this.services = services;
        this.descriptorFiles = descriptorFiles;
        this.engines = engines;
        this.problems = problems;
        this.functionIndex = functionIndex;
        this.module = module;
        this.python = python;
        this.maker = maker;
    }

    /**
     * Opens {@code jar} with platform classes from {@code host}, against what the host provides; reads files only. A JAR that cannot be
     * read gives an EngineJar with no engines and an {@code ENG-1007} problem.
     */
    public static EngineJar open(Path jar, ClassLoader host, Provided provided) {
        String file = jar.getFileName().toString();
        List<String> classes = new ArrayList<>();
        List<String> bundled = new ArrayList<>();
        List<String> services = new ArrayList<>();
        Map<String, String> descriptors = new TreeMap<>();
        Map<String, Set<String>> literals = new LinkedHashMap<>();
        List<Problem> problems = new ArrayList<>();
        List<String> exits = new ArrayList<>();
        List<String> index = new ArrayList<>();
        String sha;
        try {
            sha = Canonical.sha384(Files.readAllBytes(jar));
            try (JarFile jf = new JarFile(jar.toFile())) {
                Enumeration<JarEntry> en = jf.entries();
                while (en.hasMoreElements()) {
                    JarEntry e = en.nextElement();
                    String n = e.getName();
                    if (n.endsWith(".class") && !n.endsWith("module-info.class") && !n.startsWith("META-INF/")) {
                        String cn = n.substring(0, n.length() - 6).replace('/', '.');
                        classes.add(cn);
                        exitsOf(jf, e, cn, exits);
                        if (Platform.isPlatform(cn)) {
                            bundled.add(cn);
                        }
                    } else if (n.startsWith(Descriptors.FOLDER) && n.endsWith(".engine.yaml")) {
                        try (InputStream in = jf.getInputStream(e)) {
                            descriptors.put(n, new String(in.readAllBytes(), StandardCharsets.UTF_8));
                        }
                    } else if (n.equals(DeclaredFunctions.INDEX)) {
                        try (InputStream in = jf.getInputStream(e)) {
                            new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().forEach(index::add);
                        }
                    } else if (n.equals(SERVICES)) {
                        try (InputStream in = jf.getInputStream(e)) {
                            new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(l -> l.replaceAll("#.*", "").strip())
                                    .filter(l -> !l.isEmpty()).forEach(services::add);
                        }
                    }
                }
                for (String cn : services) {
                    JarEntry e = jf.getJarEntry(cn.replace('.', '/') + ".class");
                    if (e != null) {
                        try (InputStream in = jf.getInputStream(e)) {
                            literals.put(cn, ClassConstants.strings(in.readAllBytes()));
                        }
                    }
                }
            }
        } catch (IOException | SecurityException e) {
            problems.add(new Problem("ENG-1007", file + " is not readable as an engine JAR: " + e.getClass().getSimpleName()));
            return new EngineJar(jar, null, null, null, false, List.of(), List.of(), List.of(), Map.of(), List.of(), problems, List.of());
        }
        Collections.sort(classes);
        if (!exits.isEmpty()) {
            Collections.sort(exits);
            problems.add(new Problem("ENG-1018", file + " can end the server's process: " + String.join(", ", exits.subList(0, Math.min(3, exits.size())))
                    + (exits.size() > 3 ? " and " + (exits.size() - 3) + " more" : "") + " reference System.exit, Runtime.exit or Runtime.halt; "
                    + "an engine ends its own work by returning or by an engine error, never the host's process"));
        }
        if (descriptors.isEmpty() && services.isEmpty()) {
            problems.add(new Problem("ENG-1007", file + " holds no engine: no " + SERVICES + " and no " + Descriptors.FOLDER + "<id>.engine.yaml"));
        }
        EngineJarLoader loader = new EngineJarLoader(jar, host);
        List<Registered> engines = registrations(file, services, literals, descriptors, loader, provided, problems);
        return new EngineJar(jar, sha, loader, loader, false, List.copyOf(classes), List.copyOf(bundled), List.copyOf(services), descriptors,
                List.copyOf(engines), problems, List.copyOf(index));
    }

    /** The name the class-path source goes by in words and in {@link #path()}. */
    public static final String CLASS_PATH = "class-path";

    /**
     * The class-path source: the engines registered by {@value #SERVICES} files on {@code host}'s own class path, read as files and
     * checked exactly as a JAR's engines are (descriptor, codes, API and platform versions); no class is loaded. Each registered class is
     * matched to the descriptor {@code META-INF/drishti-engine/<id>.engine.yaml} that its class file names as a string constant. The
     * engines run in {@code host} itself, the one copy of their classes (there is no second loader), under the same lifecycle, budgets
     * and health as an engine of a JAR. It holds no SHA-384 and takes no certificate, so a host that pins trust blocks these engines.
     * The {@code ENG-1018} scan of a JAR's own classes does not apply: the host's class path is the host's own code.
     */
    public static EngineJar classPath(ClassLoader host, Provided provided) {
        List<String> services = new ArrayList<>();
        Map<String, Set<String>> literals = new LinkedHashMap<>();
        Map<String, String> descriptors = new TreeMap<>();
        List<Problem> problems = new ArrayList<>();
        try {
            Enumeration<java.net.URL> found = host.getResources(SERVICES);
            while (found.hasMoreElements()) {
                try (InputStream in = found.nextElement().openStream()) {
                    new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(l -> l.replaceAll("#.*", "").strip())
                            .filter(l -> !l.isEmpty() && !services.contains(l)).forEach(services::add);
                }
            }
            for (String cn : services) {
                try (InputStream in = host.getResourceAsStream(cn.replace('.', '/') + ".class")) {
                    if (in != null) {
                        Set<String> strings = ClassConstants.strings(in.readAllBytes());
                        literals.put(cn, strings);
                        for (String lit : strings) {
                            String name = Descriptors.FOLDER + lit + ".engine.yaml";
                            try (InputStream d = host.getResourceAsStream(name)) {
                                if (d != null && !descriptors.containsKey(name)) {
                                    descriptors.put(name, new String(d.readAllBytes(), StandardCharsets.UTF_8));
                                }
                            }
                        }
                    }
                }
            }
        } catch (IOException | SecurityException e) {
            problems.add(new Problem("ENG-1007", CLASS_PATH + " is not readable as an engine source: " + e.getClass().getSimpleName()));
        }
        try {
            Enumeration<java.net.URL> idx = host.getResources(DeclaredFunctions.INDEX);
            if (idx.hasMoreElements()) {
                problems.add(new Problem("ENG-1019", "class-path engines declare no functions: " + idx.nextElement()
                        + " is visible, but only an engine JAR's declared functions are bound"));
            }
        } catch (IOException | SecurityException e) {
            problems.add(new Problem("ENG-1007", CLASS_PATH + " is not readable as an engine source: " + e.getClass().getSimpleName()));
        }
        List<Registered> engines = registrations(CLASS_PATH, services, literals, descriptors, host, provided, problems);
        return new EngineJar(Path.of(CLASS_PATH), null, null, host, true, List.of(), List.of(), List.copyOf(services), descriptors,
                List.copyOf(engines), problems, List.of());
    }

    /**
     * The Python source: the engines a module declares in its manifest, with no JAR (section 17.9). They are checked as a JAR's engines are and meet
     * the same states, pins, certificates and lifecycle; {@link #sha384()} is the digest of the module's Python code, descriptors and manifest
     * sections. No author code runs here, and none in the host's process later: {@code maker} makes the one generic engine that runs the entry in a
     * worker. A module whose code cannot be used has every engine blocked, in words.
     */
    public static EngineJar python(PythonEngines.Source source, PythonEngines.Maker maker, ClassLoader host, Provided provided) {
        PythonEngines read = null;
        String unusable = null;
        try {
            read = PythonEngines.read(source);
        } catch (IOException | java.io.UncheckedIOException | SecurityException e) {
            unusable = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
        List<Problem> problems = unusable == null ? List.of() : List.of(new Problem("ENG-1007", "module " + source.module() + ": " + unusable));
        return new EngineJar(source.folder().resolve("engines").resolve(source.module() + " (Python)"), read == null ? null : read.digest(), null, host, false,
                List.of(), List.of(), source.rows().stream().map(PythonEngines.Row::entry).toList(), Map.of(),
                List.copyOf(PythonEngines.registrations(source, read, unusable, provided)), problems, List.of(), source.folder(), read, maker);
    }

    /** True for the Python source ({@link #python}): engines a module declares with no JAR. */
    public boolean isPython() {
        return module != null;
    }

    /** What kind of source this is: {@code jar}, {@code class-path} or {@code python}. */
    public String kind() {
        return isPython() ? "python" : classPath ? CLASS_PATH : "jar";
    }

    /**
     * The kit certificate of {@code r}: the file beside a JAR; for a Python engine its own {@code engines/<id>.certificate.json} in the module, and
     * only when it names this engine and this version (the engines of a module share one digest, so the hash alone does not say which one passed).
     */
    public java.util.Optional<Certificate> certificate(Registered r) {
        if (!isPython()) {
            return Certificate.beside(path);
        }
        return Certificate.read(module.resolve("engines").resolve(r.id() + ".certificate.json"))
                .filter(c -> r.id().equals(c.engine()) && r.version().equals(c.version()));
    }

    /** The registrations of {@code services} matched to their descriptors, each checked against {@code provided}; findings about the whole source go to {@code problems}. */
    private static List<Registered> registrations(String file, List<String> services, Map<String, Set<String>> literals,
            Map<String, String> descriptors, ClassLoader loader, Provided provided, List<Problem> problems) {
        Map<String, Descriptor> byId = new LinkedHashMap<>();
        for (Map.Entry<String, String> d : descriptors.entrySet()) {
            try {
                Descriptor desc = Descriptors.parse(d.getValue());
                String expected = Descriptors.FOLDER + desc.id() + ".engine.yaml";
                if (!expected.equals(d.getKey())) {
                    problems.add(new Problem("ENG-1007", file + ": " + d.getKey() + " declares the id " + desc.id() + "; its file must be " + expected));
                }
                byId.put(desc.id(), desc);
            } catch (IllegalArgumentException e) {
                problems.add(new Problem("ENG-1001", file + ": " + d.getKey() + ": " + e.getMessage().replaceFirst("^ENG-1001 ", "")));
            }
        }
        Map<String, String> pairs = pair(services, literals, byId);
        List<Registered> engines = new ArrayList<>();
        for (String cn : services) {
            String id = pairs.get(cn);
            if (!literals.containsKey(cn)) {
                engines.add(new Registered("?", "?", "?", cn, null, List.of(new Problem("ENG-1003", file + ": " + cn + " is registered in "
                        + SERVICES + " but the JAR holds no such class")), loader));
            } else if (id == null) {
                engines.add(new Registered("?", "?", "?", cn, null, List.of(new Problem("ENG-1003", file + ": " + cn
                        + " cannot be matched to one descriptor of the JAR without running it: its class file must name its id (Descriptors.of)")),
                        loader));
            } else {
                Descriptor d = byId.get(id);
                engines.add(new Registered(d.id(), d.version(), d.publisher().name(), cn, d, compatibility(file, d, provided), loader));
            }
        }
        Set<String> paired = new HashSet<>(pairs.values());
        byId.forEach((id, d) -> {
            if (d.worker() == null && !paired.contains(id)) {
                problems.add(new Problem("ENG-1007", file + ": the descriptor " + id + " has no registered class in " + SERVICES));
            }
        });
        return engines;
    }

    /** Adds {@code cn} to {@code exits} when its class file references System.exit, Runtime.exit or Runtime.halt (an unreadable class is not this check's finding). */
    private static void exitsOf(JarFile jf, JarEntry e, String cn, List<String> exits) {
        try (InputStream in = jf.getInputStream(e)) {
            for (ClassFiles.Ref r : ClassFiles.read(in.readAllBytes()).refs()) {
                if (("java/lang/System".equals(r.owner()) && "exit".equals(r.name()))
                        || ("java/lang/Runtime".equals(r.owner()) && ("exit".equals(r.name()) || "halt".equals(r.name())))) {
                    exits.add(cn);
                    return;
                }
            }
        } catch (IOException | RuntimeException unreadable) {
            // not a class file we can read: the kit's own scan says so
        }
    }

    /**
     * Each registered class to the one descriptor id (of the descriptors without {@code worker}) its class file names as a string
     * constant; a class that names several is decided once the others are; one class and one id left over go together. Unmatched
     * classes are absent from the answer.
     */
    static Map<String, String> pair(List<String> services, Map<String, Set<String>> literals, Map<String, Descriptor> byId) {
        Set<String> open = new TreeSet<>();
        byId.forEach((id, d) -> {
            if (d.worker() == null) {
                open.add(id);
            }
        });
        Map<String, String> out = new LinkedHashMap<>();
        List<String> left = new ArrayList<>(services.stream().filter(literals::containsKey).distinct().toList());
        boolean moved = true;
        while (moved) {
            moved = false;
            for (String cn : List.copyOf(left)) {
                List<String> named = open.stream().filter(literals.get(cn)::contains).toList();
                if (named.size() == 1) {
                    out.put(cn, named.get(0));
                    open.remove(named.get(0));
                    left.remove(cn);
                    moved = true;
                }
            }
        }
        if (left.size() == 1 && open.size() == 1) {
            out.put(left.get(0), open.iterator().next());
        }
        return out;
    }

    /** The API and platform checks of section 17.5, each failure one sentence naming both versions and what to do. */
    public static List<Problem> compatibility(String file, Descriptor d, Provided provided) {
        List<Problem> out = new ArrayList<>();
        if (!Versions.compatible(provided.api(), d.api())) {
            out.add(new Problem("ENG-1002", d.id() + " " + d.version() + " (" + file + ") was built for engine API " + d.api() + "; this host provides "
                    + Versions.compared(provided.api()) + ". Install a host release that provides " + d.api()
                    + " or later, or the engine build for " + Versions.compared(provided.api()) + ". Nothing else is affected."));
        }
        d.platform().forEach((lib, built) -> {
            String have = provided.of(lib);
            String name = switch (lib) {
                case "tools" -> "drishti-tools";
                case "lake" -> "Drishti Lake";
                case "math" -> "Drishti Math";
                default -> "Rachana";
            };
            if (have == null) {
                out.add(new Problem("ENG-1005", d.id() + " " + d.version() + " (" + file + ") needs " + name + " " + built
                        + "; this host provides none. Install a host release that provides it. Nothing else is affected."));
            } else if (!Versions.compatible(have, built)) {
                out.add(new Problem("ENG-1005", d.id() + " " + d.version() + " (" + file + ") needs " + name + " " + built + "; this host provides "
                        + Versions.majorMinor(have) + ". Install a host release that provides " + name + " " + built
                        + " or later, or the engine build for " + Versions.majorMinor(have) + ". Nothing else is affected."));
            }
        });
        return out;
    }

    private static String rootWords(Throwable e) {
        Throwable c = e;
        while (c.getCause() != null) {
            c = c.getCause();
        }
        return c.getClass().getSimpleName() + (c.getMessage() == null ? "" : ": " + c.getMessage());
    }

    public Path path() {
        return path;
    }

    /** SHA-384 of the file, lower-case hex; null when it could not be read. */
    public String sha384() {
        return sha384;
    }

    /** The JAR's loader (null when the JAR could not be read, and for the class-path source: see {@link #classLoader()}). */
    public EngineJarLoader loader() {
        return loader;
    }

    /** The loader that runs the engine classes: the JAR's own, or the host's for the class-path source (null when the JAR could not be read). */
    public ClassLoader classLoader() {
        return code;
    }

    /** True for the class-path source ({@link #classPath(ClassLoader, Provided)}): engines of the host's own class path, not of a file in a lib folder. */
    public boolean isClassPath() {
        return classPath;
    }

    /** Every class in the JAR, dotted, sorted. */
    public List<String> classes() {
        return classes;
    }

    /** Classes of a platform package inside the JAR: never used; the kit refuses the JAR, a host notes it. */
    public List<String> bundledPlatformClasses() {
        return bundled;
    }

    /** The class names the services file registers. */
    public List<String> services() {
        return services;
    }

    /** The descriptor files, path to text. */
    public Map<String, String> descriptorFiles() {
        return descriptorFiles;
    }

    /** The lines of {@value DeclaredFunctions#INDEX} (the declared functions' index), empty when the JAR has none and for the class-path source. */
    public List<String> functionIndex() {
        return functionIndex;
    }

    /** The engines it registers, with what blocks each. */
    public List<Registered> engines() {
        return engines;
    }

    /** Findings about the JAR as a whole. */
    public List<Problem> problems() {
        return problems;
    }

    /**
     * Creates an engine of a registered class, with the JAR's loader as the thread's context loader: the first time any code of the class
     * runs. Its {@code descriptor()} must equal the file ({@code ENG-1003}) and it implements {@code Assembling} exactly when the descriptor
     * lists {@code partition} ({@code ENG-1004}); otherwise the new object is shut down and {@link Refused} says why.
     */
    public Engine create(Registered r) throws ReflectiveOperationException {
        String file = path.getFileName().toString();
        if (r.className() == null || r.descriptor() == null) {
            throw new Refused(new Problem("ENG-1003", file + ": " + r.id() + " has no registered class matched to its descriptor"), null);
        }
        if (isPython() && (maker == null || !r.ok())) {
            throw new Refused(r.ok() ? new Problem("ENG-1003", file + ": this host runs no Python engines") : r.problems().get(0), null);
        }
        Thread t = Thread.currentThread();
        ClassLoader before = t.getContextClassLoader();
        t.setContextClassLoader(code);
        try {
            Engine e;
            try {
                e = isPython() ? maker.make(r.descriptor(), r.className(), python)
                        : Class.forName(r.className(), true, code).asSubclass(Engine.class).getConstructor().newInstance();
            } catch (ReflectiveOperationException | LinkageError | RuntimeException x) {
                throw new Refused(new Problem("ENG-1003", file + ": " + r.className() + " cannot be loaded or created: " + rootWords(x)), x);
            }
            Problem wrong;
            try {
                Descriptor said = e.descriptor();
                String where = Descriptors.FOLDER + r.id() + ".engine.yaml";
                wrong = r.descriptor().equals(said) ? null
                        : new Problem("ENG-1003", file + ": " + r.id() + ": descriptor() differs from " + where);
            } catch (RuntimeException | LinkageError x) {
                wrong = new Problem("ENG-1003", file + ": " + r.className() + " does not give its descriptor: " + rootWords(x));
            }
            boolean assembling = e instanceof Assembling;
            if (wrong == null && assembling != r.descriptor().has("partition")) {
                wrong = new Problem("ENG-1004", file + ": " + r.id() + (assembling ? " implements Assembling without the capability partition"
                        : " lists the capability partition but its engine class does not implement Assembling"));
            }
            if (wrong != null) {
                try {
                    e.shutdown();
                } catch (RuntimeException | LinkageError x) {
                    // the refused object holds nothing yet: shutdown is a courtesy
                }
                throw new Refused(wrong, null);
            }
            return e;
        } finally {
            t.setContextClassLoader(before);
        }
    }

    @Override
    public void close() {
        if (loader != null) {
            try {
                loader.close();
            } catch (IOException e) {
                // the file handle is the operating system's to drop; nothing is left to undo
            }
        }
    }
}
