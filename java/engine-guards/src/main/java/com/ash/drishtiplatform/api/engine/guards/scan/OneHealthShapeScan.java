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

import com.ash.drishtiplatform.api.SourcePlugin;
import com.ash.drishtiplatform.api.engine.Engine;
import com.ash.drishtiplatform.api.engine.Health;
import com.ash.drishtiplatform.api.kernel.module.DrishtiModule;
import com.ash.drishtiplatform.api.lifecycle.Lifecycle;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethod;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The one scan behind "one health shape" (H-T2, docs/architecture/LIFECYCLE.md section 7), called by the guard tests of drishti-api and of the
 * framework. Engines, connectors, modules and packs answer {@code com.ash.drishtiplatform.api.engine.Health}; the old copies
 * ({@code ComponentHealth}, {@code SourceHealth}) are gone; no part answers a string; and a part's own check is never called directly: it is
 * handed to {@code HealthCalls} (the bound, one call in flight, a throw or a late answer DEGRADED). A part's own {@code health()} may still ask
 * the part it wraps: that is the same check, not a caller. Each method returns the offending lines, empty when the rule holds.
 */
public final class OneHealthShapeScan {

    private static final List<Class<?>> PARTS = List.of(SourcePlugin.class, DrishtiModule.class, Engine.class);

    private OneHealthShapeScan() {}

    /** The old health shapes that must not exist: a class named {@code ComponentHealth} or {@code SourceHealth}. */
    public static List<String> oldCopies(JavaClasses classes) {
        List<String> found = new ArrayList<>();
        for (JavaClass c : classes) {
            if (c.getSimpleName().equals("ComponentHealth") || c.getSimpleName().equals("SourceHealth")) {
                found.add(c.getName());
            }
        }
        return found;
    }

    /** The part interfaces' own {@code health()} methods, which must answer {@link Health}. */
    public static List<String> partInterfacesAnswerHealth() {
        List<String> wrong = new ArrayList<>();
        for (Class<?> part : List.of(SourcePlugin.class, DrishtiModule.class, Engine.class, Lifecycle.class)) {
            try {
                if (part.getMethod("health").getReturnType() != Health.class) {
                    wrong.add(part.getName() + ".health()");
                }
            } catch (NoSuchMethodException e) {
                wrong.add(part.getName() + " has no health()");
            }
        }
        return wrong;
    }

    /** Every part (connector, module, engine, lifecycle) of the classes whose {@code health()} answers something other than {@link Health}. */
    public static List<String> wrongAnswers(JavaClasses classes) {
        List<String> wrong = new ArrayList<>();
        for (JavaClass c : classes) {
            if (PARTS.stream().noneMatch(c::isAssignableTo) && !c.isAssignableTo(Lifecycle.class)) {
                continue;
            }
            for (JavaMethod m : c.getMethods()) {
                if (m.getName().equals("health") && m.getRawParameterTypes().isEmpty() && !m.getRawReturnType().isEquivalentTo(Health.class)) {
                    wrong.add(c.getName() + ".health() answers " + m.getRawReturnType().getName());
                }
            }
        }
        return wrong;
    }

    /**
     * Direct calls of a part's {@code health()}, and method references to it outside the boards.
     *
     * @param classes the classes to scan
     * @param boards the classes that hand a part's check to {@code HealthCalls}, by method reference (binary names)
     * @param exempt binary-name prefixes (a package or a class) whose classes may ask a part's check directly, each for a stated reason at the caller
     *     (a contract kit that tests a part's own check; a host's own guarded wrapper); empty for none
     */
    public static List<String> directCalls(JavaClasses classes, Set<String> boards, Set<String> exempt) {
        List<String> direct = new ArrayList<>();
        for (JavaClass c : classes) {
            if (exempt.stream().anyMatch(c.getName()::startsWith)) {
                continue;
            }
            c.getMethodCallsFromSelf().forEach(call -> {
                JavaClass owner = call.getTargetOwner();
                if (!call.getName().equals("health") || !call.getTarget().getRawParameterTypes().isEmpty() || !isPart(owner)) {
                    return;
                }
                JavaCodeUnit from = call.getOrigin();
                boolean delegation = from.getName().equals("health") && isPart(c);     // a wrapper's own health() asking what it wraps
                if (!delegation) {
                    direct.add(c.getName() + "." + from.getName() + " calls " + owner.getName() + ".health() (line " + call.getLineNumber() + ")");
                }
            });
            c.getMethodReferencesFromSelf().forEach(ref -> {
                if (ref.getName().equals("health") && isPart(ref.getTargetOwner()) && !boards.contains(c.getName())) {
                    direct.add(c.getName() + " takes " + ref.getTargetOwner().getName() + "::health outside the boards " + boards);
                }
            });
        }
        return direct;
    }

    private static boolean isPart(JavaClass c) {
        return PARTS.stream().anyMatch(c::isAssignableTo);
    }
}
