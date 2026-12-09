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
package com.ash.drishtiplatform.api.engine.guards.scan;

import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The one scan behind "an answer's table is read in place" (E-D), called by the guard tests of drishti-api and of the framework. An answer's table
 * may be a mapped file, and the five array accessors of such a table copy the whole column. So no class outside the engine library
 * ({@code com.ash.drishtiplatform.api.engine..}) calls {@code Table.texts}, {@code integers}, {@code numbers}, {@code flags} or {@code lists}: it reads
 * {@code Table.columns()} (buffers and cell reads) or {@code Table.value}. A caller passes the classes of its own packages and the few classes
 * that forward the accessors on purpose; the baseline is empty and stays so.
 */
public final class EngineTablesReadInPlaceScan {

    private static final Set<String> ARRAYS = Set.of("texts", "integers", "numbers", "flags", "lists");
    private static final String TABLE = "com.ash.drishtiplatform.api.engine.Table";
    private static final String ENGINE_LIBRARY = "com.ash.drishtiplatform.api.engine.";

    private EngineTablesReadInPlaceScan() {}

    /**
     * The calls of the array accessors of {@code Table} made outside the engine library.
     *
     * @param classes the classes to scan (the caller's own packages, tests left out)
     * @param forwarders the classes that forward the accessors to the table they wrap, by binary name (empty for none)
     * @return one line per offending origin and accessor, sorted; empty when the rule holds
     */
    public static Set<String> found(JavaClasses classes, Set<String> forwarders) {
        Set<String> found = new TreeSet<>();
        for (JavaClass c : classes) {
            List<JavaCall<?>> calls = new ArrayList<>(c.getMethodCallsFromSelf());
            for (JavaCall<?> call : calls) {
                if (!ARRAYS.contains(call.getName()) || !call.getTargetOwner().isAssignableTo(TABLE)) {
                    continue;
                }
                String origin = call.getOriginOwner().getName();
                if (origin.startsWith(ENGINE_LIBRARY) || forwarders.contains(origin)) {
                    continue;
                }
                found.add(origin + " -> Table." + call.getName());
            }
        }
        return found;
    }
}
