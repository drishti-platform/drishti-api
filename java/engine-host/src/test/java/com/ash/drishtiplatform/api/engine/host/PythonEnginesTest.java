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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.engine.text.Canonical;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The Python source: one digest for all the code that runs, the same pins and certificates as a JAR, and refusals in words for what could hide a change. */
class PythonEnginesTest {

    private static final Provided HOST = Provided.of("1.1", null, null);
    private static final List<PythonEngines.Row> TWO = List.of(new PythonEngines.Row("calc", "pkg.engines:Calc"), new PythonEngines.Row("calc-two", "pkg.engines:Two"));

    private static Path module(Path dir) throws IOException {
        write(dir, "python/pkg/__init__.py", "");
        write(dir, "python/pkg/engines.py", "class Calc: ...\nclass Two: ...\n");
        write(dir, "python/pkg/rates.yaml", "rate: 1\n");
        write(dir, "engines/descriptors/calc.engine.yaml", EngineJarTest.DESCRIPTOR);
        write(dir, "engines/descriptors/calc-two.engine.yaml", EngineJarTest.DESCRIPTOR.replace("id: calc", "id: calc-two"));
        return dir;
    }

    private static void write(Path dir, String rel, String text) throws IOException {
        Path p = dir.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.writeString(p, text, StandardCharsets.UTF_8);
    }

    private static PythonEngines.Source source(Path dir, List<PythonEngines.Row> rows, List<String> wheels, Map<String, String> hashes) {
        return new PythonEngines.Source("m_py", dir, rows, List.of("python"), wheels,
                Map.of("engines", Map.of("python", rows.stream().map(r -> Map.of("id", r.id(), "entry", r.entry())).toList()), "python", Map.of("version", "3.11")),
                hashes, List.of());
    }

    private static EngineJar open(Path dir) {
        return EngineJar.python(source(dir, TWO, List.of(), null), null, PythonEnginesTest.class.getClassLoader(), HOST);
    }

    private static String refusal(Path dir) {
        EngineJar j = open(dir);
        assertThat(j.sha384()).isNull();
        assertThat(j.engines()).hasSize(2).allSatisfy(r -> assertThat(r.problems().get(0).code()).isEqualTo("ENG-1007"));
        return j.engines().get(0).problems().get(0).words();
    }

    @Test
    void theEnginesAreFoundCheckedAndShownWithTheirKind(@TempDir Path dir) throws Exception {
        EngineJar j = open(module(dir));
        assertThat(j.kind()).isEqualTo("python");
        assertThat(j.engines()).extracting(EngineJar.Registered::id).containsExactly("calc", "calc-two");
        assertThat(j.engines()).allSatisfy(r -> {
            assertThat(r.ok()).as(r.problems().toString()).isTrue();
            assertThat(r.type()).isNull();
        });
        try (EngineLib lib = EngineLib.source(j, Map.of("calc", true, "calc-two", false), Licence.ALL)) {
            assertThat(lib.entry("calc").state()).isEqualTo(EngineLib.State.RUNNING);
            assertThat(lib.entry("calc-two").state()).isEqualTo(EngineLib.State.OFF);
            assertThat(lib.jars()).singleElement().satisfies(l -> {
                assertThat(l.kind()).isEqualTo("python");
                assertThat(l.sha384()).isEqualTo(j.sha384()).hasSize(96);
            });
        }
        assertThat(DeclaredFunctions.bind(j, j.engines().get(0)).list()).isEmpty();
    }

    @Test
    void theDigestIsTheSameForACopyAndMovesWithEveryByteNameRowAndFile(@TempDir Path a, @TempDir Path b) throws Exception {
        String first = open(module(a)).sha384();
        assertThat(open(module(b)).sha384()).as("a copy in another folder").isEqualTo(first);
        write(b, "python/pkg/__pycache__/engines.cpython-312.pyc", "cache");
        write(b, "engines/calc.certificate.json", "{}");
        write(b, "engines/calc.yaml", "settings: 1\n");
        assertThat(open(b).sha384()).as("Python's cache, settings and certificates are not code").isEqualTo(first);
        List<String> seen = new ArrayList<>(List.of(first));
        write(b, "python/pkg/rates.yaml", "rate: 2\n");
        seen.add(open(b).sha384());
        Files.move(b.resolve("python/pkg/rates.yaml"), b.resolve("python/pkg/rate.yaml"));
        seen.add(open(b).sha384());
        write(b, "python/pkg/more.py", "");
        seen.add(open(b).sha384());
        write(b, "engines/descriptors/calc.engine.yaml", EngineJarTest.DESCRIPTOR.replace("A calculator", "The calculator"));
        seen.add(open(b).sha384());
        seen.add(EngineJar.python(source(b, List.of(TWO.get(0)), List.of(), null), null, getClass().getClassLoader(), HOST).sha384());
        seen.add(EngineJar.python(source(b, List.of(new PythonEngines.Row("calc", "pkg.engines:Two")), List.of(), null), null, getClass().getClassLoader(), HOST).sha384());
        assertThat(seen).doesNotHaveDuplicates().doesNotContainNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/etc/x.py", "../x.py", "a/../x.py", "a//b.py", "a\\b.py", "c:x.py", "a/aux.py", "CON", "Lpt1.txt", "a/b.", "a /b.py", "a/b\n.py", ""})
    void aNameThatIsNotSafeEverywhereIsRefused(String key) {
        assertThat(PythonEngines.unsafe(key)).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a.py", "pkg/console.py", "pkg/auxiliary.py", "pkg/ünit.py", "a-1.0.dist-info/METADATA"})
    void anOrdinaryNameIsNot(String key) {
        assertThat(PythonEngines.unsafe(key)).isNull();
    }

    @Test
    void aWheelsEntriesGoThroughTheSameRules(@TempDir Path dir) throws Exception {
        module(dir);
        for (Map.Entry<String, String> c : Map.of("../out.py", "not a path inside", "PKG/other.py", "ignores case", "pkg/engines.py", "there twice").entrySet()) {
            Files.createDirectories(dir.resolve("python/wheels"));
            try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(dir.resolve("w.whl")))) {
                z.putNextEntry(new ZipEntry(c.getKey()));
                z.write(1);
            }
            EngineJar j = EngineJar.python(source(dir, TWO, List.of("w.whl"), null), null, getClass().getClassLoader(), HOST);
            assertThat(j.engines().get(0).problems().get(0).words()).contains(c.getValue());
        }
    }

    @Test
    void aSymbolicLinkIsRefused(@TempDir Path dir) throws Exception {
        module(dir);
        Files.createSymbolicLink(dir.resolve("python/pkg/link.py"), dir.resolve("python/pkg/engines.py"));
        assertThat(refusal(dir)).contains("symbolic link").contains("link.py");
    }

    @Test
    void codeOverTheCapIsRefusedInWords(@TempDir Path dir) throws Exception {
        module(dir);
        try (var f = new java.io.RandomAccessFile(dir.resolve("python/pkg/big.bin").toFile(), "rw")) {
            f.setLength(PythonEngines.MAX_BYTES + 1);
        }
        assertThat(refusal(dir)).contains("more than 64 MB");
    }

    @Test
    void eachFileIsHeldAgainstThePackagesHashList(@TempDir Path dir) throws Exception {
        module(dir);
        Map<String, String> hashes = new TreeMap<>();
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                hashes.put(dir.relativize(p).toString().replace('\\', '/'),
                        HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p))));
            }
        }
        EngineJar ok = EngineJar.python(source(dir, TWO, List.of(), hashes), null, getClass().getClassLoader(), HOST);
        assertThat(ok.sha384()).as("the hash list does not change the digest").isEqualTo(open(dir).sha384());
        write(dir, "python/pkg/rates.yaml", "rate: 9\n");
        assertThat(EngineJar.python(source(dir, TWO, List.of(), hashes), null, getClass().getClassLoader(), HOST).engines().get(0).problems().get(0).words())
                .contains("rates.yaml").contains("hash list");
    }

    @Test
    void codeChangedAfterTheCheckNeverRuns(@TempDir Path dir) throws Exception {
        PythonEngines read = PythonEngines.read(source(module(dir), TWO, List.of(), null));
        assertThat(read.bytes()).containsOnlyKeys("pkg/__init__.py", "pkg/engines.py", "pkg/rates.yaml");
        write(dir, "python/pkg/late.py", "");
        assertThatThrownBy(read::bytes).hasMessageContaining("late.py").hasMessageContaining("added");
        Files.delete(dir.resolve("python/pkg/late.py"));
        write(dir, "python/pkg/engines.py", "class Calc: 'other'\n");
        assertThatThrownBy(read::bytes).hasMessageContaining("engines.py").hasMessageContaining("changed");
        Files.delete(dir.resolve("python/pkg/engines.py"));
        assertThatThrownBy(read::bytes).hasMessageContaining("gone");
    }

    @Test
    void anEngineWithAMissingOrForeignDescriptorOrEntryIsBlockedAlone(@TempDir Path dir) throws Exception {
        module(dir);
        write(dir, "engines/descriptors/calc-two.engine.yaml", EngineJarTest.DESCRIPTOR);
        EngineJar j = EngineJar.python(source(dir, List.of(TWO.get(0), TWO.get(1), new PythonEngines.Row("none", "pkg.engines:Calc"),
                new PythonEngines.Row("calc", "pkg.other:Calc")), List.of(), null), null, getClass().getClassLoader(), HOST);
        assertThat(j.engines().get(0).ok()).isTrue();
        assertThat(j.engines().get(1).problems()).singleElement().satisfies(p -> assertThat(p.words()).contains("declares the id calc"));
        assertThat(j.engines().get(2).problems()).singleElement().satisfies(p -> assertThat(p.words()).contains("no descriptor"));
        assertThat(j.engines().get(3).problems()).singleElement().satisfies(p -> assertThat(p.words()).contains("pkg.other"));
    }

    @Test
    void aCertificateCountsForItsOwnEngineAndVersionOnly(@TempDir Path dir) throws Exception {
        EngineJar j = open(module(dir));
        String cert = Canonical.json(Map.of("engine", "calc", "version", "1.0.0", "jar-sha384", j.sha384(), "tck", "0.1.3",
                "laws-passed", List.of("filter-equivalence", "interleaving")));
        write(dir, "engines/calc.certificate.json", cert);
        write(dir, "engines/calc-two.certificate.json", cert);
        assertThat(j.certificate(j.engines().get(0))).isPresent();
        assertThat(j.certificate(j.engines().get(1))).as("another engine's certificate").isEmpty();
        write(dir, "engines/calc.certificate.json", cert.replace("1.0.0", "1.0.1"));
        assertThat(j.certificate(j.engines().get(0))).as("another version's certificate").isEmpty();

        write(dir, "engines/calc.certificate.json", cert);
        String shared = "access: { visibility: row-rules, isolation: shared }\n";
        assertThat(pinned(j, 0, j.sha384(), shared).problems()).isEmpty();
        assertThat(pinned(j, 1, j.sha384(), shared).problems()).extracting(Problem::code).contains("ENG-1012", "ENG-1010");
        assertThat(pinned(j, 0, "0".repeat(96), "").problems()).extracting(Problem::code).contains("ENG-1011");
    }

    private static StartChecks.Verdict pinned(EngineJar j, int engine, String sha, String more) throws Exception {
        EngineJar.Registered r = j.engines().get(engine);
        String body = "enabled: true\nengine: { version: 1.0.0, sha384: \"" + sha + "\" }\n" + (more.isEmpty() ? "access: { visibility: row-rules }\n" : more);
        EngineFile f = EngineFile.read(r.id(), "drishti:\n  engines:\n    " + r.id() + ":\n" + body.indent(6));
        return StartChecks.check(j, r, f, StartChecks.Trust.PINNED, "0");
    }
}
