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
package com.ash.drishtiplatform.api.engine.tck;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.engine.Descriptor;
import com.ash.drishtiplatform.api.engine.Descriptors;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Drishti Math is the host's 4th family library (API 0.1.4): the kit provides it, and a descriptor must state it exactly when a class references it. */
class MathPlatformTest {

    @TempDir
    Path dir;

    private static final String D = """
            engine: 1
            id: calc
            version: 1.0.0
            title: A calculator
            about: Adds two numbers.
            publisher: { id: org.example, name: Example }
            product: example-lab
            api: "0.1.4"
            %s
            inputs: {}
            outputs:
              sum:
                title: Sum
                about: a plus b
                shape: row
                columns:
                  - { name: SUM, type: number, nullable: false, label: Sum }
            """;

    private Path compile(String body) throws Exception {
        Path src = dir.resolve("Uses.java");
        Files.writeString(src, body);
        Path out = Files.createDirectories(dir.resolve("classes"));
        String cp = Path.of(com.ash.drishtiplatform.math.spi.DrishtiMath.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, "-cp", cp, "-d", out.toString(), src.toString())).isZero();
        return out;
    }

    @Test
    void theKitProvidesDrishtiMathAndItsNativesLink() throws Exception {
        assertThat(Kit.provided().math()).isNotBlank();
        assertThat(Kit.provided().line()).contains(", Math ");
        Path out = compile("public class Uses { Object v() { return com.ash.drishtiplatform.math.spi.DrishtiMath.arrayBlas(); } }");
        assertThat(Delivery.linksOfFolder(out, KitHost.class.getClassLoader())).isNull();
        assertThat(Class.forName("org.bytedeco.javacpp.Loader", false, KitHost.class.getClassLoader())).isNotNull();
    }

    @Test
    void aClassThatReferencesMathWithoutTheDescriptorStatingItFails() throws Exception {
        Path out = compile("public class Uses { Object v() { return com.ash.drishtiplatform.math.spi.DrishtiMath.arrayBlas(); } }");
        Descriptor unstated = Descriptors.parse(D.formatted(""));
        assertThat(Delivery.builtAgainstOfFolder(unstated, out)).contains("references math").contains("does not state the version");
        Descriptor stated = Descriptors.parse(D.formatted("platform: { math: \"0.1\" }"));
        assertThat(Delivery.builtAgainstOfFolder(stated, out)).isNull();
    }

    @Test
    void aDescriptorThatStatesMathWithNoClassReferencingItFails() throws Exception {
        Path out = Files.createDirectories(dir.resolve("none"));
        Path src = dir.resolve("Calm.java");
        Files.writeString(src, "public class Calm { }");
        assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", out.toString(), src.toString())).isZero();
        assertThat(Delivery.builtAgainstOfFolder(Descriptors.parse(D.formatted("platform: { math: \"0.1\" }")), out)).contains("states math, which no class references");
    }

    @Test
    void statingMathNeedsApiZeroPointOnePointFour() throws Exception {
        Path out = compile("public class Uses { Object v() { return com.ash.drishtiplatform.math.spi.DrishtiMath.arrayBlas(); } }");
        Descriptor old = Descriptors.parse(D.replace("api: \"0.1.4\"", "api: \"0.1.3\"").formatted("platform: { math: \"0.1\" }"));
        assertThat(Delivery.builtAgainstOfFolder(old, out)).contains("say api \"0.1.4\"");
    }
}
