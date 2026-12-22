/*
 * Project Drishti · Any data. Any domain. One grammar.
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
package com.ash.drishtiplatform.api.hot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * PREVIEW. The ambient reader scope of one unit of work (an HTTP request, a Flight stream, one iteration of a background job): the open hot
 * books read inside it are counted as its readers and given back when it closes (i12 H8-4). No clock is involved: a reader leaves when its
 * scope closes, and a book retired meanwhile is released by the last reader leaving.
 *
 * <p>{@link #open} binds a scope to the thread; a nested {@code open} joins the outer one and its {@code close} does nothing.
 * {@link #hold} runs {@code take} once per key per scope and keeps the release it returns; {@link #close} runs every release (each on its
 * own) and unbinds. {@link #carry} binds the SAME scope on a worker thread without closing it; {@link #detach} hands the scope to an
 * asynchronous end (a listener closes it). {@link #readers} lists the open scopes holding a key, for status: who reads, since when.
 *
 * <p>A hold with no scope is a read with no clear end: with {@code drishti.hot.strict-scopes} on (tests, drills) it is refused with an
 * {@link IllegalStateException} naming the call site and the thread; off (the default) it goes on uncounted, counted in
 * {@link #unscopedReads} and reported once per call site to the {@link #onUnscoped} listener.
 */
public final class HotScope implements AutoCloseable {

    /** A scope bound to a thread for a while ({@link #bind}): closing unbinds it and never ends the scope. */
    @FunctionalInterface
    public interface Binding extends AutoCloseable {
        /** Unbinds the scope from the thread; the scope itself goes on. */
        @Override
        void close();
    }

    /** One open scope holding a key, for status: the scope's name and when it opened. */
    public record Reader(String scope, Instant since) {
    }

    private static final ThreadLocal<State> CURRENT = new ThreadLocal<>();
    private static final Set<State> OPEN = ConcurrentHashMap.newKeySet();
    private static final AtomicLong UNSCOPED = new AtomicLong();
    private static final Set<String> UNSCOPED_SITES = ConcurrentHashMap.newKeySet();
    private static volatile boolean strict = Boolean.getBoolean("drishti.hot.strict-scopes");
    private static volatile Consumer<String> unscopedListener = s -> { };

    /** The shared state of one scope: its holds and their releases (a carried scope is used by more than one thread). */
    private static final class State {
        final String name;
        final Instant since = Instant.now();
        final Map<Object, Runnable> holds = new IdentityHashMap<>();
        boolean closed;

        State(String name) {
            this.name = name;
        }
    }

    private final State state;
    /** True for the handle that closes the scope (the outermost open, or a detached handle); a joining handle closes nothing. */
    private boolean owner;

    private HotScope(State state, boolean owner) {
        this.state = state;
        this.owner = owner;
    }

    /** Opens a scope named {@code name} on this thread, or joins the one already bound (its close then does nothing). */
    public static HotScope open(String name) {
        State s = CURRENT.get();
        if (s != null) {
            return new HotScope(s, false);
        }
        s = new State(name == null || name.isBlank() ? "unnamed" : name);
        OPEN.add(s);
        CURRENT.set(s);
        return new HotScope(s, true);
    }

    /** True when a scope is bound to this thread. */
    public static boolean active() {
        State s = CURRENT.get();
        return s != null && !s.closed;
    }

    /** The name of the scope bound to this thread, or {@code null}. */
    public static String currentName() {
        State s = CURRENT.get();
        return s == null ? null : s.name;
    }

    /**
     * Holds {@code key} in the scope bound to this thread: {@code take} runs once per key per scope and answers the release (run when the scope
     * closes), or {@code null} when the key cannot be held (the caller asks again for a fresh one). Answers true when the key is held (now or
     * before in this scope). With no scope: refused when strict ({@code site} and the thread named), else {@code take} and its release run at
     * once (the read goes on uncounted) and the read is counted in {@link #unscopedReads}.
     */
    public static boolean hold(Object key, String site, Supplier<Runnable> take) {
        State s = CURRENT.get();
        if (s != null) {
            synchronized (s) {
                if (!s.closed) {
                    if (s.holds.containsKey(key)) {
                        return true;
                    }
                    Runnable release = take.get();
                    if (release == null) {
                        return false;
                    }
                    s.holds.put(key, release);
                    return true;
                }
            }
        }
        String where = site + " on thread " + Thread.currentThread().getName();
        if (strict) {
            throw new IllegalStateException("a hot book was read with no reader scope (drishti.hot.strict-scopes): " + where
                    + (s == null ? "" : " (scope " + s.name + " already closed)")
                    + "; open one with HotScope.open, or carry the request's scope onto the worker");
        }
        UNSCOPED.incrementAndGet();
        if (UNSCOPED_SITES.add(site)) {
            unscopedListener.accept(where);
        }
        Runnable release = take.get();
        if (release == null) {
            return false;
        }
        release.run();
        return true;
    }

    /** The scope bound to this thread, run around {@code work} on another thread (the scope is not closed there); unchanged with no scope. */
    public static Runnable carry(Runnable work) {
        State s = CURRENT.get();
        if (s == null) {
            return work;
        }
        return () -> {
            State before = CURRENT.get();
            CURRENT.set(s);
            try {
                work.run();
            } finally {
                restore(before);
            }
        };
    }

    /** As {@link #carry(Runnable)} for a task with an answer. */
    public static <T> Callable<T> carry(Callable<T> work) {
        State s = CURRENT.get();
        if (s == null) {
            return work;
        }
        return () -> {
            State before = CURRENT.get();
            CURRENT.set(s);
            try {
                return work.call();
            } finally {
                restore(before);
            }
        };
    }

    /** As {@link #carry(Runnable)} for a supplier. */
    public static <T> Supplier<T> carry(Supplier<T> work) {
        State s = CURRENT.get();
        if (s == null) {
            return work;
        }
        return () -> {
            State before = CURRENT.get();
            CURRENT.set(s);
            try {
                return work.get();
            } finally {
                restore(before);
            }
        };
    }

    private static void restore(State before) {
        if (before == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(before);
        }
    }

    /** Binds this scope to the calling thread (a stream's {@code next} on whichever thread runs it); the answer unbinds it again, never closes. */
    public Binding bind() {
        State before = CURRENT.get();
        CURRENT.set(state);
        return () -> restore(before);
    }

    /**
     * Hands the scope to an asynchronous end: it is unbound from this thread and this handle's {@code close} no longer ends it; the handle
     * answered ends it (an {@code AsyncListener}'s complete, error or timeout). A joining handle answers a handle that closes nothing.
     */
    public HotScope detach() {
        if (CURRENT.get() == state && owner) {
            CURRENT.remove();
        }
        HotScope out = new HotScope(state, owner);
        owner = false;
        return out;
    }

    /** The scope's name. */
    public String name() {
        return state.name;
    }

    /** When the scope opened. */
    public Instant since() {
        return state.since;
    }

    /** Runs every release (each on its own) and unbinds; only the owning handle does so, once. */
    @Override
    public void close() {
        if (!owner) {
            return;
        }
        owner = false;
        if (CURRENT.get() == state) {
            CURRENT.remove();
        }
        List<Runnable> releases;
        synchronized (state) {
            if (state.closed) {
                return;
            }
            state.closed = true;
            releases = new ArrayList<>(state.holds.values());
            state.holds.clear();
        }
        OPEN.remove(state);
        RuntimeException first = null;
        for (Runnable r : releases) {
            try {
                r.run();
            } catch (RuntimeException e) {
                if (first == null) {
                    first = e;
                } else {
                    first.addSuppressed(e);
                }
            }
        }
        if (first != null) {
            throw first;
        }
    }

    /** The open scopes holding {@code key}, oldest first (status: readers and the oldest reader's scope and age). */
    public static List<Reader> readers(Object key) {
        List<Reader> out = new ArrayList<>();
        for (State s : OPEN) {
            synchronized (s) {
                if (!s.closed && s.holds.containsKey(key)) {
                    out.add(new Reader(s.name, s.since));
                }
            }
        }
        out.sort(java.util.Comparator.comparing(Reader::since));
        return out;
    }

    /** True when an unscoped hold is refused ({@code drishti.hot.strict-scopes}). */
    public static boolean strict() {
        return strict;
    }

    /** Sets {@code drishti.hot.strict-scopes} (the server at start; the system property of the same name is the default). */
    public static void strict(boolean on) {
        strict = on;
    }

    /** The holds made with no scope since the start (metric {@code drishti.hot.unscoped-reads}). */
    public static long unscopedReads() {
        return UNSCOPED.get();
    }

    /** Told once per call site of an unscoped hold, with the site and the thread (the server logs a WARN). */
    public static void onUnscoped(Consumer<String> listener) {
        unscopedListener = listener == null ? s -> { } : listener;
    }
}
