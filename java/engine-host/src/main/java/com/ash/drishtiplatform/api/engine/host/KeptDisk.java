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

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The kept-image files of one engine on disk (specification 18 rule 8): every {@code .kept} file under the engine's folder, mapped or
 * not, with the bytes and the last use of each. It decides what goes: the least recently used first, never a file a {@link Holder} still
 * holds (an image a session leases, or one pinned by a closed generation). The byte limit counts <b>bytes on disk</b>; the dates limit
 * counts snapshot folders.
 *
 * <p>At the first start of an engine in a process (the start scan) it deletes the part files left by a hard kill, the images of another
 * engine version, descriptor or options, and files that are not images; it adopts the others by age, counted against the limits. Files
 * that are not named {@code .kept} or {@code .part} are left and counted. The inventory is the answer of {@link #diskBytes()}: no walk.
 */
public final class KeptDisk {

    /** The bounds: bytes on disk and snapshot folders (0: none) and how old a part file must be to be removed. */
    public record Settings(long limitBytes, int maxSnapshots, Duration partAge) {
    }

    /** One engine generation's mapped images: what the disk may not delete under them. */
    public interface Holder {

        /** Whether this holder maps {@code file}. */
        boolean holds(Path file);

        /** Unmaps and deletes {@code file} only when no session leases it and it is not pinned; false otherwise. */
        boolean drop(Path file);
    }

    private static final Pattern NAME = Pattern.compile("(.*)-[0-9a-f]{32}\\.kept");
    private static final System.Logger LOG = System.getLogger(KeptDisk.class.getName());

    /** One image file on disk. */
    private static final class Item {
        final Path file;
        final Path dir;
        final String nameSafe;
        final String visibility;
        final long bytes;
        volatile long lastUsed;
        volatile long seq;
        boolean touched;

        Item(Path file, String nameSafe, String visibility, long bytes, long lastUsed, long seq) {
            this.file = file;
            this.dir = file.getParent();
            this.nameSafe = nameSafe;
            this.visibility = visibility;
            this.bytes = bytes;
            this.lastUsed = lastUsed;
            this.seq = seq;
        }
    }

    private final Path root;
    private final Clock clock;
    private final Map<Path, Item> items = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong ticks = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.atomic.AtomicLong total = new java.util.concurrent.atomic.AtomicLong();
    private boolean dirs = true;
    private boolean datesDirty = true;
    private final List<Holder> holders = new ArrayList<>();
    private final Map<String, Long> deleted = new TreeMap<>();
    private final List<Path> youngParts = new ArrayList<>();
    private Settings settings;
    private Map<String, Object> instance;
    private long otherFilesLeft;
    private long touches;
    private String reason;
    private String lastSweep = "";
    private String summary = "";

    /**
     * @param root the engine's folder of kept images ({@code <root>/<snapshot>/<name>-<digest>.kept})
     * @param instance {@code engine}, {@code version}, {@code descriptor}, {@code options}: what an image's header must name
     * @param startScan whether to delete what this engine can never use (the first start of the engine in this process)
     */
    public KeptDisk(Path root, Map<String, Object> instance, Settings settings, Clock clock, boolean startScan) {
        this.root = root;
        this.instance = instance;
        this.settings = settings;
        this.clock = clock;
        scan(startScan);
    }

    private void scan(boolean delete) {
        long part = 0;
        long other = 0;
        long unreadable = 0;
        long kept = 0;
        long keptBytes = 0;
        long otherFiles = 0;
        for (Path dir : children(root)) {
            if (!Files.isDirectory(dir)) {
                otherFiles++;
                continue;
            }
            for (Path f : children(dir)) {
                String n = f.getFileName().toString();
                long size = size(f);
                long mtime = mtime(f);
                if (n.endsWith(".part")) {
                    if (delete && mtime < clock.millis() - settings.partAge().toMillis() && remove(f)) {
                        part++;
                    } else {
                        youngParts.add(f);
                    }
                } else if (n.endsWith(".kept")) {
                    Map<String, Object> h = header(f);
                    if (delete && h == null) {
                        unreadable += remove(f) ? 1 : 0;
                    } else if (delete && !named(h)) {
                        other += remove(f) ? 1 : 0;
                    } else {
                        Matcher m = NAME.matcher(n);
                        Object vis = h == null ? null : h.get("visibility");
                        add(new Item(f, m.matches() ? m.group(1) : n, vis == null ? null : vis.toString(), size, mtime, ticks.incrementAndGet()));
                        kept++;
                        keptBytes += size;
                    }
                } else {
                    otherFiles++;
                }
            }
            if (delete) {
                removeIfEmpty(dir);
            }
        }
        otherFilesLeft = otherFiles;
        count("start-part", part);
        count("start-other-version", other);
        count("start-unreadable", unreadable);
        summary = "engine images: " + instance.get("engine") + ": " + kept + " files (" + (keptBytes >> 20) + " MB) kept from an earlier run; removed " + part
                + " part files, " + other + " of another version or options, " + unreadable + " unreadable; " + otherFiles + " other files left in " + root;
        if (delete) {
            LOG.log(System.Logger.Level.INFO, summary);
        }
    }

    private boolean named(Map<String, Object> h) {
        for (String k : List.of("engine", "version", "descriptor", "options")) {
            if (!String.valueOf(instance.get(k)).equals(String.valueOf(h.get(k)))) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, Object> header(Path f) {
        try {
            return ImageFile.readHeader(f);
        } catch (IOException e) {
            return null;
        }
    }

    private static List<Path> children(Path dir) {
        List<Path> out = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> s = Files.newDirectoryStream(dir)) {
                s.forEach(out::add);
            } catch (IOException e) {
                // listed as far as it goes
            }
        }
        return out;
    }

    private static long size(Path f) {
        try {
            return Files.size(f);
        } catch (IOException e) {
            return 0;
        }
    }

    private static long mtime(Path f) {
        try {
            return Files.getLastModifiedTime(f).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private void add(Item i) {
        Item old = items.put(i.file, i);
        total.addAndGet(i.bytes - (old == null ? 0 : old.bytes));
        datesDirty = true;
    }

    private boolean forget(Path file) {
        Item old = items.remove(file);
        if (old != null) {
            total.addAndGet(-old.bytes);
        }
        return old != null;
    }

    private boolean remove(Path f) {
        try {
            return Files.deleteIfExists(f);
        } catch (IOException e) {
            return false;
        }
    }

    private void removeIfEmpty(Path dir) {
        try {
            if (!dir.equals(root) && children(dir).isEmpty()) {
                Files.deleteIfExists(dir);
            }
        } catch (IOException e) {
            // left
        }
    }

    private void count(String why, long n) {
        if (n > 0) {
            deleted.merge(why, n, Long::sum);
        }
    }

    /** The engine's folder. */
    public Path root() {
        return root;
    }

    /** A new limit and bounds (the engine's file changed at a re-init). */
    public synchronized void settings(Settings s) {
        this.settings = s;
        this.datesDirty = true;
    }

    /** The instance a file's header must name from now on (a re-init with other options); no scan. */
    public synchronized void instance(Map<String, Object> i) {
        this.instance = i;
    }

    public synchronized void holder(Holder h) {
        holders.add(h);
    }

    public synchronized void leave(Holder h) {
        holders.remove(h);
    }

    /** A file written: counted from now. */
    public synchronized void written(Path file, long bytes, String snapshotDir, String nameSafe, String visibility) {
        add(new Item(file, nameSafe, visibility, bytes, clock.millis(), ticks.incrementAndGet()));
    }

    /** A file leased or found: the most recently used now; the first use in this process also stamps the file so the order survives a restart. */
    public void used(Path file) {
        Item i = items.get(file);
        if (i == null) {
            return;
        }
        i.lastUsed = clock.millis();                                     // no lock: a lease is on every read of an image
        i.seq = ticks.incrementAndGet();
        if (!i.touched) {
            synchronized (this) {
                if (i.touched) {
                    return;
                }
                i.touched = true;
                try {
                    Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(i.lastUsed));
                    touches++;
                } catch (IOException e) {
                    // the order lives in memory
                }
            }
        }
    }

    /** Deletes every other file of the same snapshot folder and name with the same (non-null) visibility, as far as no session holds it. */
    public synchronized void superseded(Path keep) {
        Item k = items.get(keep);
        if (k == null || k.visibility == null) {
            return;
        }
        for (Item i : new ArrayList<>(items.values())) {
            if (i != k && i.dir.equals(k.dir) && i.nameSafe.equals(k.nameSafe) && k.visibility.equals(i.visibility)) {
                delete(i, "superseded");
            }
        }
    }

    /** A file a holder removed on its own (it was superseded or purged): no longer counted. */
    public synchronized void gone(Path file, String why) {
        if (forget(file)) {
            count(reason != null ? reason : why, 1);
            dirs = true;
        }
    }

    /** Deletes the least recently used files no holder holds until the bytes on disk are at most {@code target}; the bytes freed. */
    public synchronized long trimTo(long target, String why) {
        long before = diskBytes();
        List<Item> order = new ArrayList<>(items.values());
        order.sort(Comparator.comparingLong((Item i) -> i.lastUsed).thenComparingLong(i -> i.seq));
        for (Item i : order) {
            if (diskBytes() <= target) {
                break;
            }
            delete(i, why);
        }
        return before - diskBytes();
    }

    /** The bounds: the byte limit, then the dates, then empty folders, then the part files that have grown old. */
    public synchronized void sweep() {
        boolean over = settings.limitBytes() > 0 && total.get() > settings.limitBytes();
        if (!over && !datesDirty && !dirs && youngParts.isEmpty()) {
            return;                                                     // nothing changed that a limit could care about: a release is on every session close
        }
        long before = diskBytes();
        if (over) {
            trimTo(settings.limitBytes(), "bytes");
        }
        if (settings.maxSnapshots() > 0 && datesDirty) {
            datesDirty = false;
            Map<Path, Long> newest = new LinkedHashMap<>();
            for (Item i : items.values()) {
                newest.merge(i.dir, i.lastUsed, Math::max);
            }
            int excess = newest.size() - settings.maxSnapshots();
            List<Path> order = new ArrayList<>(newest.keySet());
            order.sort(Comparator.comparingLong(newest::get));
            for (Path dir : order) {
                if (excess <= 0) {
                    break;
                }
                for (Item i : new ArrayList<>(items.values())) {
                    if (i.dir.equals(dir)) {
                        delete(i, "dates");
                    }
                }
                if (items.values().stream().noneMatch(i -> i.dir.equals(dir))) {
                    excess--;                                           // the folder is gone; one that keeps a held file counts as kept
                }
            }
            datesDirty = excess > 0;                                    // a held file keeps a folder: try again at the next sweep
        } else {
            datesDirty = false;
        }
        if (dirs) {
            dirs = false;                                               // the folders are listed only after a file went
            for (Path d : children(root)) {
                if (items.values().stream().noneMatch(i -> i.dir.equals(d))) {
                    removeIfEmpty(d);
                }
            }
        }
        for (Path p : new ArrayList<>(youngParts)) {
            if (!Files.exists(p)) {
                youngParts.remove(p);
            } else if (mtime(p) < clock.millis() - settings.partAge().toMillis() && remove(p)) {
                youngParts.remove(p);
                count("start-part", 1);
                dirs = true;
            }
        }
        lastSweep = "freed " + ((before - diskBytes()) >> 10) + " KB";
    }

    /** Deletes {@code i}'s file unless a holder holds it; true when it is gone. */
    private boolean delete(Item i, String why) {
        String saved = reason;
        reason = why;
        try {
            boolean held = false;
            boolean dropped = false;
            for (Holder h : new ArrayList<>(holders)) {
                if (h.holds(i.file)) {
                    held = true;
                    dropped |= h.drop(i.file);
                }
            }
            if (held && !dropped) {
                return false;
            }
            if (!dropped && !remove(i.file) && Files.exists(i.file)) {
                return false;
            }
            if (forget(i.file)) {
                count(why, 1);
            }
            dirs = true;
            return true;
        } finally {
            reason = saved;
        }
    }

    /** The bytes of every file counted: no walk. */
    public long diskBytes() {
        return total.get();
    }

    public synchronized int files() {
        return items.size();
    }

    public synchronized int snapshots() {
        return (int) items.values().stream().map(i -> i.dir).distinct().count();
    }

    /** The least recently used file's words, for Admin's folder list (null: no files). */
    public synchronized String oldest() {
        return items.values().stream().min(Comparator.comparingLong((Item i) -> i.lastUsed).thenComparingLong(i -> i.seq))
                .map(i -> i.nameSafe + " in " + i.dir.getFileName() + ", last used " + java.time.Instant.ofEpochMilli(i.lastUsed)).orElse(null);
    }

    /** When the least recently used file was used (milliseconds; {@link Long#MAX_VALUE}: no file). */
    public synchronized long oldestUsed() {
        return items.values().stream().mapToLong(i -> i.lastUsed).min().orElse(Long.MAX_VALUE);
    }

    /** The files in least-recently-used order: {@code [lastUsed, bytes]} with the file, for a host that trims across engines. */
    public synchronized List<long[]> candidates() {
        List<Item> order = new ArrayList<>(items.values());
        order.sort(Comparator.comparingLong((Item i) -> i.lastUsed).thenComparingLong(i -> i.seq));
        List<long[]> out = new ArrayList<>();
        for (Item i : order) {
            out.add(new long[] {i.lastUsed, i.bytes});
        }
        return out;
    }

    /** Deletes the single least recently used file no holder holds; its bytes (0 when nothing could go). */
    public synchronized long dropOldest(String why) {
        List<Item> order = new ArrayList<>(items.values());
        order.sort(Comparator.comparingLong((Item i) -> i.lastUsed).thenComparingLong(i -> i.seq));
        for (Item i : order) {
            long b = i.bytes;
            if (delete(i, why)) {
                return b;
            }
        }
        return 0;
    }

    public synchronized Map<String, Long> deleted() {
        return new TreeMap<>(deleted);
    }

    /** How many times a file's time was written (the first use of each file in this process). */
    public synchronized long touches() {
        return touches;
    }

    /** The start scan's one line of counts. */
    public synchronized String summary() {
        return summary;
    }

    public synchronized Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("root", root.toString());
        m.put("diskBytes", diskBytes());
        m.put("files", items.size());
        m.put("snapshots", snapshots());
        m.put("limitBytes", settings.limitBytes());
        m.put("maxSnapshots", settings.maxSnapshots());
        m.put("deleted", new TreeMap<>(deleted));
        m.put("otherFilesLeft", otherFilesLeft);
        m.put("lastSweep", lastSweep);
        return m;
    }
}
