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
package com.ash.drishtiplatform.api.engine.processor;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import javax.tools.StandardLocation;

/**
 * Writes {@code META-INF/drishti-engine/functions.idx} for the declared functions of a compilation (specification 19.7). It reads the two
 * annotations by name, so it has no dependency but the JDK. A declaration the host could not bind is a compile error with the element named.
 * Line format (UTF-8, LF; lines sorted by class, method and descriptor):
 * <pre>
 * # drishti-engine functions 1
 * function TAB class TAB method TAB descriptor TAB name TAB version TAB mergeable TAB description
 * merge    TAB class TAB method TAB descriptor TAB name TAB version
 * </pre>
 */
@SupportedAnnotationTypes({FunctionIndexProcessor.FUNCTION, FunctionIndexProcessor.MERGE})
public final class FunctionIndexProcessor extends AbstractProcessor {
    static final String FUNCTION = "com.ash.drishtiplatform.api.engine.EngineFunction";
    static final String MERGE = "com.ash.drishtiplatform.api.engine.EngineFunction.Merge";
    /** The index file. */
    public static final String INDEX = "META-INF/drishti-engine/functions.idx";
    /** The first line. */
    public static final String HEADER = "# drishti-engine functions 1";

    private static final String API = "com.ash.drishtiplatform.api.engine.";
    private static final Set<String> PARAMS = Set.of(API + "RowSet", API + "FloatVectors", API + "DoubleVectors", API + "Columns",
            "int", "long", "double", "boolean", "java.lang.String");
    private static final Set<String> RESULTS = Set.of("int", "long", "double", "boolean", "java.lang.String", "double[]", API + "Table");

    private record Entry(boolean merge, String cls, String method, String descriptor, String name, String version, boolean mergeable,
            String description, ExecutableElement element) {
        String key() {
            return name + " " + version;
        }
    }

    private final List<Entry> found = new ArrayList<>();
    private boolean failed;

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        for (TypeElement a : annotations) {
            boolean merge = a.getQualifiedName().contentEquals(MERGE);
            for (Element e : round.getElementsAnnotatedWith(a)) {
                if (e.getKind() == ElementKind.METHOD) {
                    take((ExecutableElement) e, a, merge);
                }
            }
        }
        if (round.processingOver() && !failed) {
            check();
            if (!failed && !found.isEmpty()) {
                write();
            }
        }
        return false;
    }

    private void error(Element e, String words) {
        failed = true;
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, words, e);
    }

    private void take(ExecutableElement m, TypeElement annotation, boolean merge) {
        AnnotationMirror mirror = null;
        for (AnnotationMirror am : m.getAnnotationMirrors()) {
            if (((TypeElement) am.getAnnotationType().asElement()).getQualifiedName().contentEquals(annotation.getQualifiedName())) {
                mirror = am;
            }
        }
        if (mirror == null) {
            return;
        }
        Map<String, Object> v = new HashMap<>();
        for (Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> x : processingEnv.getElementUtils().getElementValuesWithDefaults(mirror).entrySet()) {
            v.put(x.getKey().getSimpleName().toString(), x.getValue().getValue());
        }
        String name = String.valueOf(v.getOrDefault("name", "")).strip();
        String version = String.valueOf(v.getOrDefault("version", "")).strip();
        String description = merge ? "" : String.valueOf(v.getOrDefault("description", "")).replaceAll("[\t\r\n]+", " ").strip();
        boolean mergeable = !merge && Boolean.TRUE.equals(v.get("mergeable"));
        String what = (merge ? "@EngineFunction.Merge " : "@EngineFunction ") + m.getSimpleName() + ": ";
        if (name.isEmpty() || version.isEmpty() || (!merge && description.isEmpty())) {
            error(m, what + "name, version" + (merge ? "" : " and description") + " must not be blank");
        }
        if (!m.getModifiers().contains(Modifier.PUBLIC) || m.getModifiers().contains(Modifier.STATIC)) {
            error(m, what + "the method must be public and not static");
        }
        TypeElement owner = (TypeElement) m.getEnclosingElement();
        if (!publicChain(owner)) {
            error(m, what + "the declaring class " + owner.getQualifiedName() + " must be public (a nested class public static)");
        }
        if (!merge) {
            for (var p : m.getParameters()) {
                if (!PARAMS.contains(typeName(p.asType()))) {
                    error(p, what + "parameter " + p.getSimpleName() + " has type " + typeName(p.asType()) + ", which is not allowed (RowSet, FloatVectors, DoubleVectors, Columns, int, long, double, boolean, String)");
                }
            }
            if (!RESULTS.contains(typeName(m.getReturnType()))) {
                error(m, what + "the result type " + typeName(m.getReturnType()) + " is not allowed (int, long, double, boolean, String, double[], Table)");
            }
        }
        found.add(new Entry(merge, processingEnv.getElementUtils().getBinaryName(owner).toString(), m.getSimpleName().toString(), descriptor(m), name, version,
                mergeable, description, m));
    }

    private static boolean publicChain(TypeElement t) {
        for (Element e = t; e instanceof TypeElement te; e = te.getEnclosingElement()) {
            if (!te.getModifiers().contains(Modifier.PUBLIC)) {
                return false;
            }
            if (te.getNestingKind().isNested() && !te.getModifiers().contains(Modifier.STATIC)) {
                return false;
            }
        }
        return true;
    }

    private void check() {
        Map<String, Entry> functions = new HashMap<>();
        Map<String, Entry> merges = new HashMap<>();
        for (Entry e : found) {
            String key = e.cls() + " " + e.key();
            Map<String, Entry> into = e.merge() ? merges : functions;
            Entry other = into.put(key, e);
            if (other != null) {
                error(e.element(), (e.merge() ? "@EngineFunction.Merge " : "@EngineFunction ") + e.name() + " " + e.version() + " is declared twice in " + e.cls());
            }
        }
        for (Entry f : functions.values()) {
            Entry m = merges.get(f.cls() + " " + f.key());
            if (f.mergeable() && m == null) {
                error(f.element(), "@EngineFunction " + f.name() + " " + f.version() + " is mergeable but has no @EngineFunction.Merge of that name and version");
            }
            if (!f.mergeable() && m != null) {
                error(m.element(), "@EngineFunction.Merge " + m.name() + " " + m.version() + ": its function is not declared mergeable = true");
            }
            if (f.mergeable() && m != null) {
                shape(f, m);
            }
        }
        for (Entry m : merges.values()) {
            if (!functions.containsKey(m.cls() + " " + m.key())) {
                error(m.element(), "@EngineFunction.Merge " + m.name() + " " + m.version() + " has no @EngineFunction of that name and version in " + m.cls());
            }
        }
    }

    /** A merge takes exactly one {@code List<R>} and returns R, R the function's result type (boxed in the list). */
    private void shape(Entry f, Entry m) {
        var me = m.element();
        TypeMirror result = f.element().getReturnType();
        String boxed = result.getKind().isPrimitive() ? processingEnv.getTypeUtils().boxedClass((javax.lang.model.type.PrimitiveType) result).getQualifiedName().toString() : typeName(result);
        boolean ok = me.getParameters().size() == 1 && me.getParameters().get(0).asType() instanceof DeclaredType d
                && ((TypeElement) d.asElement()).getQualifiedName().contentEquals("java.util.List") && d.getTypeArguments().size() == 1
                && typeName(d.getTypeArguments().get(0)).equals(boxed) && typeName(me.getReturnType()).equals(typeName(result));
        if (!ok) {
            error(me, "@EngineFunction.Merge " + m.name() + ": a merge takes exactly one List<" + boxed + "> and returns " + typeName(result));
        }
    }

    private void write() {
        List<Entry> sorted = new ArrayList<>(found);
        sorted.sort(Comparator.comparing(Entry::cls).thenComparing(Entry::method).thenComparing(Entry::descriptor));
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        for (Entry e : sorted) {
            if (e.merge()) {
                out.append("merge\t").append(e.cls()).append('\t').append(e.method()).append('\t').append(e.descriptor()).append('\t').append(e.name())
                        .append('\t').append(e.version()).append('\n');
            } else {
                out.append("function\t").append(e.cls()).append('\t').append(e.method()).append('\t').append(e.descriptor()).append('\t').append(e.name())
                        .append('\t').append(e.version()).append('\t').append(e.mergeable()).append('\t').append(e.description()).append('\n');
            }
        }
        try (Writer w = processingEnv.getFiler().createResource(StandardLocation.CLASS_OUTPUT, "", INDEX).openWriter()) {
            w.write(out.toString());
        } catch (IOException x) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "cannot write " + INDEX + ": " + x.getMessage());
        }
    }

    private String typeName(TypeMirror t) {
        if (t.getKind() == TypeKind.ARRAY) {
            return typeName(((ArrayType) t).getComponentType()) + "[]";
        }
        if (t instanceof DeclaredType d) {
            String base = ((TypeElement) d.asElement()).getQualifiedName().toString();
            return d.getTypeArguments().isEmpty() ? base : base + d.getTypeArguments().stream().map(this::typeName).toList();
        }
        return t.toString();
    }

    /** The JVM descriptor of a method. */
    private String descriptor(ExecutableElement m) {
        StringBuilder b = new StringBuilder("(");
        for (var p : m.getParameters()) {
            b.append(desc(p.asType()));
        }
        return b.append(')').append(desc(m.getReturnType())).toString();
    }

    private String desc(TypeMirror t) {
        return switch (t.getKind()) {
            case BOOLEAN -> "Z";
            case BYTE -> "B";
            case CHAR -> "C";
            case SHORT -> "S";
            case INT -> "I";
            case LONG -> "J";
            case FLOAT -> "F";
            case DOUBLE -> "D";
            case VOID -> "V";
            case ARRAY -> "[" + desc(((ArrayType) t).getComponentType());
            case DECLARED -> "L" + processingEnv.getElementUtils().getBinaryName((TypeElement) ((DeclaredType) t).asElement()).toString().replace('.', '/') + ";";
            default -> "Ljava/lang/Object;";
        };
    }
}
