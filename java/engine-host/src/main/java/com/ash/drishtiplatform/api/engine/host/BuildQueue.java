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

import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.EngineException.Kind;
import com.ash.drishtiplatform.api.engine.RequestClass;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The builds of kept images across every engine of a host (specification 18 rule 8): one queue per server, so the engines share the
 * cores. At most {@code L} builds run at once, where {@code L} is {@code force} when it is set, else the cores divided by the cores a
 * build takes (at least 1), bounded by {@code max} when that is set. Each engine's <b>memory fit</b> must also hold: the room left in its
 * budget must take one more build of the size learned from its last 8 (what a build reserves on its own thread, {@link Budget}'s tally).
 *
 * <p>First in, first out, with <b>one bounded skip</b>: a waiting build that does not fit its engine's memory may be passed once by a
 * later one that fits, and never twice. An interactive waiter waits at most its bound, then is told {@code ENG-5025} with the queue's
 * words and its place is <b>held</b> for the hold: a request of the same key within it takes the place again. A build started while the
 * thread holds a ticket (a book built after its base book) takes no slot of its own. The queue builds nothing: it admits.
 */
public final class BuildQueue {

    /**
     * The limits: {@code coresPerBuild} at least 1; {@code max} and {@code force} 0 for none; {@code hold} how long a held place is kept.
     * {@code keys} is what the host calls these settings ({@code <keys>.max}, {@code <keys>.force}): the words name them, the API does not.
     */
    public record Settings(int coresPerBuild, int max, int force, Duration hold, String keys) {
        public Settings {
            if (coresPerBuild < 1) {
                throw new IllegalArgumentException(keys + ".cores-per-build is " + coresPerBuild + ", at least 1");
            }
            if (max < 0) {
                throw new IllegalArgumentException(keys + ".max is " + max + ", 0 or more");
            }
            if (force < 0) {
                throw new IllegalArgumentException(keys + ".force is " + force + ", 0 or more");
            }
            if (hold == null || hold.isNegative()) {
                throw new IllegalArgumentException(keys + ".hold-seconds is negative");
            }
        }

        public Settings(int coresPerBuild, int max, int force, Duration hold) {
            this(coresPerBuild, max, force, hold, "builds");
        }

        public Settings() {
            this(4, 0, 0, Duration.ofSeconds(30));
        }
    }

    /** Who waits: its engine, request class, the longest it waits (null: until admitted), where its words go and the snapshot's text. */
    public record Waiter(String engine, RequestClass requestClass, Duration maxWait, Consumer<String> words, String snapshot, String name) {
        public Waiter(String engine, RequestClass requestClass, Duration maxWait, Consumer<String> words, String snapshot) {
            this(engine, requestClass, maxWait, words == null ? s -> { } : words, snapshot, "");
        }

        /** The same waiter for the image {@code n} (the "building" words carry its name). */
        public Waiter withName(String n) {
            return new Waiter(engine, requestClass, maxWait, words, snapshot, n);
        }
    }

    private static final ThreadLocal<Ticket> HELD = new ThreadLocal<>();
    private static final int RING = 8;

    private final Settings settings;
    private final IntSupplier cores;
    private final Clock clock;
    private final Runnable afterBuild;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition changed = lock.newCondition();
    private final List<Entry> waiting = new ArrayList<>();
    private final List<Ticket> running = new ArrayList<>();
    private final Map<String, Deque<Long>> learned = new HashMap<>();
    private final Map<String, Budget> budgets = new HashMap<>();
    private long seq;
    private long admitted;
    private long completed;
    private long failed;
    private long skips;
    private long held;
    private long abandoned;
    private long waitTotal;
    private long waitMax;
    private long buildTotal;
    private long buildMax;
    private String forceWarning = "";

    public BuildQueue(Settings settings, IntSupplier cores, Clock clock, Runnable afterBuild) {
        this.settings = settings;
        this.cores = cores;
        this.clock = clock;
        this.afterBuild = afterBuild == null ? () -> { } : afterBuild;
    }

    /** A place in the queue. */
    private static final class Entry {
        final String key;
        Waiter waiter;
        final long since;
        final long seq;
        boolean present = true;
        long holdUntil;
        int skipped;
        Ticket ticket;
        String lastWords = "";

        Entry(String key, Waiter waiter, long since, long seq) {
            this.key = key;
            this.waiter = waiter;
            this.since = since;
            this.seq = seq;
        }
    }

    /** A slot: held while a build runs; closing it frees the slot and records what the build took. */
    public final class Ticket implements AutoCloseable {
        final String key;
        final String engine;
        final long since;
        final boolean nested;
        final Ticket outer;
        final long[] tally;
        boolean failed;
        boolean closed;

        Ticket(String key, String engine, long since, boolean nested, Ticket outer, long[] tally) {
            this.key = key;
            this.engine = engine;
            this.since = since;
            this.nested = nested;
            this.outer = outer;
            this.tally = tally;
        }

        /** Marks the build as failed (counted as failed, not completed). */
        public void failed() {
            failed = true;
        }

        @Override
        public void close() {
            lock.lock();
            try {
                if (closed) {
                    return;
                }
                closed = true;
                running.remove(this);
                if (nested) {
                    return;
                }
                HELD.remove();
                Budget.BUILD_TALLY.remove();
                long took = clock.millis() - since;
                buildTotal += took;
                buildMax = Math.max(buildMax, took);
                if (failed) {
                    BuildQueue.this.failed++;
                } else {
                    completed++;
                }
                Deque<Long> ring = learned.computeIfAbsent(engine, e -> new ArrayDeque<>());
                ring.addFirst(tally[1]);
                while (ring.size() > RING) {
                    ring.removeLast();
                }
                pump();
            } finally {
                lock.unlock();
            }
            afterBuild.run();
        }
    }

    /**
     * Takes a slot for the build of {@code key} ({@code <engine>/<digest>}): at once when this thread already holds one (nested), else
     * after waiting its turn. {@code ENG-5025} when an interactive waiter's bound passes (its place is held); {@code ENG-5010} when the
     * wait is interrupted.
     */
    public Ticket enter(String key, Budget budget, Waiter w) throws EngineException {
        Ticket outer = HELD.get();
        lock.lock();
        try {
            if (outer != null) {
                Ticket t = new Ticket(key, w.engine(), clock.millis(), true, outer, outer.tally);
                running.add(t);
                return t;
            }
            budgets.put(w.engine(), budget);
            Entry e = take(key, w);
            e.ticket = null;
            e.present = true;
            long until = w.maxWait() == null ? Long.MAX_VALUE : clock.millis() + w.maxWait().toMillis();
            while (true) {
                pump();
                if (e.ticket != null) {
                    break;
                }
                say(e);
                long now = clock.millis();
                if (now >= until) {
                    e.present = false;
                    e.holdUntil = now + settings.hold().toMillis();
                    held++;
                    String words = e.lastWords;
                    throw new EngineException("ENG-5025", Kind.UNAVAILABLE, "preparing " + w.snapshot() + " since " + stamp(e.since) + ": " + words
                            + "; ask again in a few seconds", Map.of("snapshot", w.snapshot(), "since", stamp(e.since), "stage", words,
                            "retry-after-seconds", "2"), null);
                }
                try {
                    changed.awaitNanos(TimeUnit.MILLISECONDS.toNanos(Math.max(1, Math.min(1000, until - now))));
                } catch (InterruptedException x) {
                    Thread.currentThread().interrupt();
                    waiting.remove(e);
                    changed.signalAll();
                    throw new EngineException("ENG-5010", Kind.CANCELLED, "interrupted while waiting for a build slot");
                }
            }
            Ticket t = e.ticket;
            long waited = clock.millis() - e.since;
            waitTotal += waited;
            waitMax = Math.max(waitMax, waited);
            w.words().accept("building " + w.name() + ": slot " + (running.stream().filter(r -> !r.nested).count()) + " of " + limit());
            HELD.set(t);
            Budget.BUILD_TALLY.set(t.tally);
            return t;
        } finally {
            lock.unlock();
        }
    }

    /** The place of {@code key}: a held one again, else a new one at the end. */
    private Entry take(String key, Waiter w) {
        for (Entry e : waiting) {
            if (e.key.equals(key) && !e.present) {
                e.waiter = w;                                           // the new request's words
                e.lastWords = "";
                return e;
            }
        }
        Entry e = new Entry(key, w, clock.millis(), ++seq);
        waiting.add(e);
        return e;
    }

    private static String stamp(long millis) {
        return LocalTime.ofInstant(java.time.Instant.ofEpochMilli(millis), ZoneId.systemDefault()).withNano(0).toString();
    }

    /** Writes the words of {@code e}'s position when they changed. */
    private void say(Entry e) {
        List<Entry> present = present();
        int pos = present.indexOf(e) + 1;
        String words = "waiting for a build slot: " + ordinal(pos) + " of " + present.size() + " (" + running().size() + " building; the limit "
                + limit() + " is " + byWords(e.waiter.engine()) + ")";
        if (!words.equals(e.lastWords)) {
            e.lastWords = words;
            e.waiter.words().accept(words);
        }
    }

    private static String ordinal(int n) {
        int t = n % 100;
        String s = t >= 11 && t <= 13 ? "th" : switch (n % 10) { case 1 -> "st"; case 2 -> "nd"; case 3 -> "rd"; default -> "th"; };
        return n + s;
    }

    private List<Entry> present() {
        List<Entry> out = new ArrayList<>();
        for (Entry e : waiting) {
            if (e.present) {
                out.add(e);
            }
        }
        return out;
    }

    private List<Ticket> running() {
        List<Ticket> out = new ArrayList<>();
        for (Ticket t : running) {
            if (!t.nested) {
                out.add(t);
            }
        }
        return out;
    }

    private int coresLimit() {
        return Math.max(1, cores.getAsInt() / settings.coresPerBuild());
    }

    /** The builds at once: {@code force}, else the cores divided by a build's cores, bounded by {@code max}. */
    private int limit() {
        if (settings.force() > 0) {
            return settings.force();
        }
        int l = coresLimit();
        return settings.max() > 0 ? Math.min(l, settings.max()) : l;
    }

    private String by() {
        if (settings.force() > 0) {
            return "force";
        }
        return settings.max() > 0 && settings.max() < coresLimit() ? "cap" : "cores";
    }

    private String byWords(String engine) {
        return switch (blockedByMemory() ? "memory" : by()) {
            case "memory" -> "the memory fit of " + engine;
            case "force" -> "forced (" + settings.keys() + ".force)";
            case "cap" -> "the cap (" + settings.keys() + ".max)";
            default -> "the cores (" + cores.getAsInt() + " ÷ " + settings.coresPerBuild() + ")";
        };
    }

    private boolean blockedByMemory() {
        if (running().size() >= limit()) {
            return false;
        }
        for (Entry e : present()) {
            return !fits(e.waiter.engine());
        }
        return false;
    }

    private long learnedBytes(String engine) {
        Deque<Long> ring = learned.get(engine);
        return ring == null ? 0 : ring.stream().mapToLong(Long::longValue).max().orElse(0);
    }

    private long free(String engine) {
        Budget b = budgets.get(engine);
        long room = b == null ? Long.MAX_VALUE : b.room();
        long l = learnedBytes(engine);
        for (Ticket t : running()) {
            if (t.engine.equals(engine)) {
                room -= Math.max(0, l - t.tally[1]);                    // a build admitted but not yet reserved is counted at the size learned
            }
        }
        return room;
    }

    /** Whether one more build of {@code engine} fits its memory now; always when forced or when no size is learned yet. */
    private boolean fits(String engine) {
        long l = learnedBytes(engine);
        return settings.force() > 0 || l == 0 || free(engine) >= l;
    }

    /** Drops held places that passed their hold, then admits what the limit and the memory fit allow (the bounded skip). Under the lock. */
    private void pump() {
        long now = clock.millis();
        for (Iterator<Entry> it = waiting.iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (!e.present && e.holdUntil <= now) {
                it.remove();
                abandoned++;
            }
        }
        warn();
        boolean any = false;
        while (running().size() < limit()) {
            Entry pick = null;
            Entry head = null;
            for (Entry e : waiting) {
                if (!e.present || e.ticket != null) {
                    continue;                                           // a held place or an admitted one: stepped over, no skip counted
                }
                if (head == null) {
                    head = e;
                    if (fits(e.waiter.engine())) {
                        pick = e;
                        break;
                    }
                    if (e.skipped > 0) {
                        break;                                          // passed once already: nothing before it
                    }
                    continue;
                }
                if (fits(e.waiter.engine())) {
                    pick = e;
                    head.skipped++;
                    skips++;
                    break;
                }
            }
            if (pick == null) {
                break;
            }
            waiting.remove(pick);
            Ticket t = new Ticket(pick.key, pick.waiter.engine(), clock.millis(), false, null, new long[2]);
            pick.ticket = t;
            running.add(t);
            admitted++;
            any = true;
        }
        if (any || !waiting.isEmpty()) {
            changed.signalAll();
        }
    }

    /** Sets the force warning (D7) when the forced limit passes an engine's memory fit; logs nothing: the caller reads it from describe. */
    private void warn() {
        forceWarning = "";
        if (settings.force() <= 0) {
            return;
        }
        for (String engine : budgets.keySet()) {
            long l = learnedBytes(engine);
            Budget b = budgets.get(engine);
            if (l <= 0 || b == null) {
                continue;
            }
            long fit = running().stream().filter(t -> t.engine.equals(engine)).count() + Math.max(0, b.room()) / l;
            if (settings.force() > fit) {
                forceWarning = settings.keys() + ".force is " + settings.force() + ", above the memory fit " + fit + " of " + engine
                        + " (a build reserves about " + mb(l) + " MB; " + mb(b.room()) + " MB are free in its budget): its builds may be refused for memory (ENG-5002)";
                return;
            }
        }
    }

    private static String mb(long bytes) {
        return String.valueOf(bytes >> 20);
    }

    /** The state as Admin and Health show it. */
    public Map<String, Object> describe() {
        lock.lock();
        try {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("limit", limit());
            m.put("by", blockedByMemory() ? "memory" : by());
            Map<String, Object> computed = new LinkedHashMap<>();
            computed.put("cores", cores.getAsInt());
            computed.put("coresPerBuild", settings.coresPerBuild());
            computed.put("coresLimit", coresLimit());
            computed.put("max", settings.max());
            m.put("computed", computed);
            m.put("force", settings.force());
            List<Object> run = new ArrayList<>();
            for (Ticket t : running) {
                run.add(map("engine", t.engine, "key", t.key, "since", t.since, "nested", t.nested));
            }
            m.put("running", run);
            List<Object> wait = new ArrayList<>();
            int pos = 0;
            for (Entry e : waiting) {
                wait.add(map("engine", e.waiter.engine(), "position", e.present ? ++pos : 0, "since", e.since, "held", !e.present, "skipped", e.skipped,
                        "class", String.valueOf(e.waiter.requestClass())));
            }
            m.put("waiting", wait);
            Map<String, Object> fit = new LinkedHashMap<>();
            for (String engine : budgets.keySet()) {
                Budget b = budgets.get(engine);
                fit.put(engine, map("learnedBytes", learnedBytes(engine), "roomBytes", b.room(), "fit", fits(engine)));
            }
            m.put("memoryFit", fit);
            m.put("counts", map("admitted", admitted, "completed", completed, "failed", failed, "skips", skips, "held", held, "abandoned", abandoned));
            m.put("waitMillis", map("total", waitTotal, "max", waitMax));
            m.put("buildMillis", map("total", buildTotal, "max", buildMax));
            warn();
            m.put("warnings", forceWarning.isEmpty() ? List.of() : List.of(forceWarning));
            return m;
        } finally {
            lock.unlock();
        }
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
}
