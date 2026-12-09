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

import com.ash.drishtiplatform.api.engine.guards.scan.EngineTablesReadInPlaceScan;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tables are read in place over the API repository's own classes; the scan is {@link EngineTablesReadInPlaceScan}, the framework calls the same one. */
class EngineTablesReadInPlaceGuardTest {

    @Test
    void noOneOutsideTheEngineLibraryReadsAWholeColumnAsAnArray() {
        JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages("com.ash.drishtiplatform.api");
        assertEquals(Set.of(), EngineTablesReadInPlaceScan.found(classes, Set.of()));
    }
}
