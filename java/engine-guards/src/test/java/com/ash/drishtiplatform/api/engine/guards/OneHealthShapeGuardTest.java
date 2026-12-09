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
package com.ash.drishtiplatform.api.engine.guards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ash.drishtiplatform.api.engine.guards.scan.OneHealthShapeScan;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** One health shape over the API repository's own classes; the scan is {@link OneHealthShapeScan}, the framework calls the same one. */
class OneHealthShapeGuardTest {

    private static final JavaClasses CLASSES = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.ash.drishtiplatform.api");

    @Test
    void theOldCopiesAreGone() {
        assertEquals(List.of(), OneHealthShapeScan.oldCopies(CLASSES));
    }

    @Test
    void everyPartAnswersTheOneShape() {
        assertEquals(List.of(), OneHealthShapeScan.partInterfacesAnswerHealth());
        assertEquals(List.of(), OneHealthShapeScan.wrongAnswers(CLASSES));
    }

    @Test
    void aPartsOwnCheckIsOnlyEverHandedToTheGuard() {
        // the kit (tck) tests an engine's own check on purpose; the reference host's EngineInstance is the one place that asks an engine's check (it
        // contains a throw, a LinkageError and a VirtualMachineError itself)
        Set<String> exempt = Set.of("com.ash.drishtiplatform.api.engine.tck.", "com.ash.drishtiplatform.api.engine.host.EngineInstance");
        assertEquals(List.of(), OneHealthShapeScan.directCalls(CLASSES, Set.of(), exempt));
    }
}
