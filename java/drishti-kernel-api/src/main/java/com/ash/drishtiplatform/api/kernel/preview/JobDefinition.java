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
package com.ash.drishtiplatform.api.kernel.preview;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * PREVIEW. One scheduled job as a module declares it ({@code jobs:} in {@code module.yaml}) or as the host declares one of its own chores.
 * Build one with {@link #of} (a module's job) or {@link #hostChore} (the host's, which must say where it runs), then the withers; the
 * canonical constructor may gain fields in a later release.
 *
 * @param id the full name {@code <module>/<job>}: lower case letters, digits, {@code _ . -} on each side of the slash; a name a person
 *     typed is made safe with {@link #idPart}
 * @param title a short title for the Jobs page (a person's own name for the thing goes here)
 * @param when when the clock fires it ({@link JobSchedule#none()} for events and people only)
 * @param alsoOn events that also start it, each {@code <event>} or {@code <event>:<argument>} ({@code load-ready:market_risk_var_official});
 *     an event start shares the job's limits and journal
 * @param target what runs
 * @param where which node runs a fire
 * @param owner with {@link Where#CLUSTER_ONCE}: the placement key whose owner runs it (a store, a singleton); null = the job's module
 * @param concurrency overlap with itself and with its group
 * @param resources the node budget a run takes a slot of
 * @param timeout the run is asked to stop after this, and is {@code failed} if it has not stopped; null = no timeout
 * @param retries retries after a failed scheduled run ({@link Retries#NONE} by default; a person-started run is never retried)
 * @param misfire what a fire missed while the node was down does
 * @param grace with {@link Misfire#RUN_ONCE}: how late a missed fire may still run once; null = however late
 * @param changesData whether the job writes data (four eyes on its actions where the site turns that on)
 * @param runAs the identity the run acts as ({@code system} for the host's own chores)
 * @param enabled whether it is declared on
 * @param health when the job is late and how many failures in a row make it degraded
 * @param onDisable what a running run does when its module is switched off
 */
public record JobDefinition(String id, String title, JobSchedule when, List<String> alsoOn, Target target, Where where, String owner,
        Concurrency concurrency, Resources resources, Duration timeout, Retries retries, Misfire misfire, Duration grace, boolean changesData,
        String runAs, boolean enabled, Health health, OnDisable onDisable) {

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,63}/[a-z0-9][a-z0-9_.-]{0,159}");
    private static final int PART_MAX = 120;

    /** Which node runs a fire. */
    public enum Where {
        /** One node: the node placement names owner of {@link #owner()} (the job's module when null); on a single node, that node. */
        CLUSTER_ONCE,
        /** Every node, each on its own data. */
        EVERY_NODE
    }

    /** A fire that comes while the previous run of the same job still runs. */
    public enum Overlap {
        /** The new fire is journalled {@code skipped}. */
        SKIP,
        /** The new fire waits for the running one (at most one waits; a second is skipped). */
        QUEUE,
        /** Both run. */
        ALLOW
    }

    /** The node budget class a run takes a slot of. */
    public enum Resources {
        LIGHT, IO, HEAVY, WORKER
    }

    /** A fire missed while the node was down. */
    public enum Misfire {
        /** Forgotten: the next fire is the next on the clock. */
        SKIP,
        /** At most one catch-up run at start, staggered, when the missed fire is within the grace. */
        RUN_ONCE
    }

    /** A running run when its module is switched off. */
    public enum OnDisable {
        FINISH, CANCEL
    }

    /**
     * What runs.
     *
     * @param kind {@code engine}, {@code feed}, {@code host} or {@code command}
     * @param name the engine, feed, host chore or command
     * @param ask the engine's ask ({@code engine} only), else null
     * @param with parameters handed to the run; never secret
     */
    public record Target(String kind, String name, String ask, Map<String, Object> with) {

        private static final List<String> KINDS = List.of("engine", "feed", "host", "command");

        public Target {
            if (!KINDS.contains(kind)) {
                throw new IllegalArgumentException("a job's target is engine, feed, host or command, not '" + kind + "'");
            }
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a job's target names what it runs");
            }
            if ("engine".equals(kind) == (ask == null || ask.isBlank())) {
                throw new IllegalArgumentException("an engine target names an ask, and only an engine target does");
            }
            with = with == null ? Map.of() : Map.copyOf(with);
        }

        public static Target host(String chore) {
            return new Target("host", chore, null, Map.of());
        }

        public static Target engine(String engine, String ask) {
            return new Target("engine", engine, ask, Map.of());
        }

        public static Target feed(String feed) {
            return new Target("feed", feed, null, Map.of());
        }

        public static Target command(String command, Map<String, Object> with) {
            return new Target("command", command, null, with);
        }
    }

    /**
     * Overlap rules.
     *
     * @param self overlap with the same job
     * @param group a group name shared by jobs that limit each other, or null
     * @param max runs of the group at once (1 or more; ignored without a group)
     */
    public record Concurrency(Overlap self, String group, int max) {

        public static final Concurrency SKIP_SELF = new Concurrency(Overlap.SKIP, null, 1);

        public Concurrency {
            Objects.requireNonNull(self, "self");
            group = group == null || group.isBlank() ? null : group;
            if (max < 1) {
                throw new IllegalArgumentException("a job group's max is at least 1, not " + max);
            }
        }
    }

    /** Retries of a failed scheduled run: wait {@code backoff}, then {@code backoff * factor}, and so on, {@code max} times. */
    public record Retries(int max, Duration backoff, double factor) {

        public static final Retries NONE = new Retries(0, Duration.ZERO, 1);

        public Retries {
            if (max < 0 || max > 10) {
                throw new IllegalArgumentException("a job retries 0 to 10 times, not " + max);
            }
            backoff = backoff == null ? Duration.ZERO : backoff;
            if (factor < 1) {
                throw new IllegalArgumentException("a job's retry factor is 1 or more, not " + factor);
            }
        }
    }

    /**
     * Health of one job.
     *
     * @param lateAfter a fire not started this long after its instant makes the job late; null = never late
     * @param failuresDegrade this many failed runs in a row make the job degraded (0 = never)
     */
    public record Health(Duration lateAfter, int failuresDegrade) {

        public static final Health QUIET = new Health(null, 0);
    }

    public JobDefinition {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("a job's id is <module>/<job> in lower case letters, digits, '_', '.' and '-', not '" + id + "'");
        }
        title = title == null || title.isBlank() ? id : title;
        when = when == null ? JobSchedule.none() : when;
        alsoOn = alsoOn == null ? List.of() : List.copyOf(alsoOn);
        Objects.requireNonNull(target, "target");
        where = where == null ? Where.CLUSTER_ONCE : where;
        owner = owner == null || owner.isBlank() ? null : owner;
        if (owner != null && where != Where.CLUSTER_ONCE) {
            throw new IllegalArgumentException("a job's owner key goes with cluster-once, not with " + where);
        }
        concurrency = concurrency == null ? Concurrency.SKIP_SELF : concurrency;
        resources = resources == null ? Resources.LIGHT : resources;
        if (timeout != null && (timeout.isNegative() || timeout.isZero())) {
            throw new IllegalArgumentException("a job's timeout is longer than zero, not " + timeout);
        }
        retries = retries == null ? Retries.NONE : retries;
        misfire = misfire == null ? Misfire.SKIP : misfire;
        if (grace != null && grace.isNegative()) {
            throw new IllegalArgumentException("a job's grace is zero or more, not " + grace);
        }
        runAs = runAs == null || runAs.isBlank() ? "system" : runAs;
        health = health == null ? Health.QUIET : health;
        onDisable = onDisable == null ? OnDisable.FINISH : onDisable;
    }

    /** A module's job with every other field at its default: one node (the module's owner), skip overlap, light, no timeout, no retries, misfire skip, on. */
    public static JobDefinition of(String id, String title, JobSchedule when, Target target) {
        return new JobDefinition(id, title, when, List.of(), target, null, null, null, null, null, null, null, null, false, null, true, null, null);
    }

    /** A host chore: where it runs must be said, since most host chores run on every node. Runs as {@code system}. */
    public static JobDefinition hostChore(String id, String title, JobSchedule when, Target target, Where where) {
        return of(id, title, when, target).where(Objects.requireNonNull(where, "where"));
    }

    /**
     * A name a person typed (a report, a dataset, a stored key) as one safe part of an id: lower case, every other character a dash; when
     * that changed the text or it was too long, a short hash of the original follows, so two names never share an id.
     */
    public static String idPart(String raw) {
        String s = raw == null ? "" : raw.strip();
        String safe = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]+", "-").replaceAll("^[^a-z0-9]+", "").replaceAll("-+$", "");
        if (safe.equals(s) && !safe.isEmpty() && safe.length() <= PART_MAX) {
            return safe;
        }
        String hash = hash(s);
        if (safe.length() > PART_MAX - 9) {
            safe = safe.substring(0, PART_MAX - 9);
        }
        return safe.isEmpty() ? "x-" + hash : safe + "-" + hash;
    }

    private static String hash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 4);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The module part of the id. */
    public String module() {
        return id.substring(0, id.indexOf('/'));
    }

    /** The placement key whose owner runs a cluster-once job: {@link #owner()}, else the module. */
    public String ownerKey() {
        return owner == null ? module() : owner;
    }

    public JobDefinition title(String v) {
        return new JobDefinition(id, v, when, alsoOn, target, where, owner, concurrency, resources, timeout, retries, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    public JobDefinition when(JobSchedule v) {
        return new JobDefinition(id, title, v, alsoOn, target, where, owner, concurrency, resources, timeout, retries, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    public JobDefinition alsoOn(List<String> v) {
        return new JobDefinition(id, title, when, v, target, where, owner, concurrency, resources, timeout, retries, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    public JobDefinition where(Where v) {
        return new JobDefinition(id, title, when, alsoOn, target, v, owner, concurrency, resources, timeout, retries, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    /** Cluster-once, run by the owner of a placement key. */
    public JobDefinition ownedBy(String key) {
        return new JobDefinition(id, title, when, alsoOn, target, Where.CLUSTER_ONCE, key, concurrency, resources, timeout, retries, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    public JobDefinition concurrency(Concurrency v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, v, resources, timeout, retries, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    public JobDefinition resources(Resources v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, v, timeout, retries, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    public JobDefinition timeout(Duration v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, resources, v, retries, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    public JobDefinition retries(Retries v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, resources, timeout, v, misfire, grace, changesData, runAs, enabled, health, onDisable);
    }

    /** Misfire and its grace (null grace = however late). */
    public JobDefinition misfire(Misfire v, Duration withinGrace) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, resources, timeout, retries, v, withinGrace, changesData, runAs, enabled, health, onDisable);
    }

    public JobDefinition changesData(boolean v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, resources, timeout, retries, misfire, grace, v, runAs, enabled, health, onDisable);
    }

    public JobDefinition runAs(String v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, resources, timeout, retries, misfire, grace, changesData, v, enabled, health, onDisable);
    }

    public JobDefinition enabled(boolean v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, resources, timeout, retries, misfire, grace, changesData, runAs, v, health, onDisable);
    }

    public JobDefinition health(Health v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, resources, timeout, retries, misfire, grace, changesData, runAs, enabled, v, onDisable);
    }

    public JobDefinition onDisable(OnDisable v) {
        return new JobDefinition(id, title, when, alsoOn, target, where, owner, concurrency, resources, timeout, retries, misfire, grace, changesData, runAs, enabled, health, v);
    }
}
