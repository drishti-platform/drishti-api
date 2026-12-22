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
package com.ash.drishtiplatform.api;

import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * The tickets of {@link Handover}: each is bound to the caller that asked and to the request it names, redeemed once, and expires
 * (60 s by default, {@code drishti.source.handover.ttl-seconds}). A ticket holds no data; whoever redeems it still reads as the caller, with
 * masks and entitlements, through the Flight forms. PREVIEW (0.12.0).
 */
public final class HandoverTickets {
    /** Why a ticket was not honoured, in words. */
    public static final class Refused extends RuntimeException {
        /**
         * A refusal of a ticket.
         *
         * @param message why the ticket was not honoured, in words
         */
        public Refused(String message) {
            super(message);
        }
    }

    private record Entry(String caller, String request, long expiresNanos, Runnable onEnd) {}

    private static final HandoverTickets SHARED = new HandoverTickets(Duration.ofSeconds(Long.getLong("drishti.source.handover.ttl-seconds", 60L)),
            System::nanoTime);

    private final long ttlNanos;
    private final LongSupplier clock;
    private final Map<String, Entry> open = new ConcurrentHashMap<>();
    private final Set<String> workers = ConcurrentHashMap.newKeySet();

    /**
     * The open tickets of one server, each honoured once and only before it expires.
     *
     * @param ttl       how long a ticket that nobody redeems stays open
     * @param nanoClock the clock in nanoseconds (System::nanoTime; a test passes its own)
     */
    public HandoverTickets(Duration ttl, LongSupplier nanoClock) {
        this.ttlNanos = ttl.toNanos();
        this.clock = nanoClock;
    }

    /** The server's one book: tickets are bound to their caller, so sharing it shares nothing between people. */
    public static HandoverTickets shared() {
        return SHARED;
    }

    /** A ticket for {@code caller} to read {@code request} (the Flight request, as JSON); {@code onEnd} runs when it is redeemed or expires. */
    public String issue(String caller, String request, Runnable onEnd) {
        sweep();
        String t = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        open.put(t, new Entry(caller, request, clock.getAsLong() + ttlNanos, onEnd));
        return t;
    }

    /** The request of the ticket, once, for the caller it was issued to; anything else is refused in words. */
    public String redeem(String ticket, String caller) {
        Entry e = ticket == null ? null : open.get(ticket);
        if (e == null) {
            throw new Refused("this hand-over ticket is unknown, already used or expired: ask for a new one");
        }
        if (!e.caller().equals(caller)) {
            throw new Refused("this hand-over ticket was issued to someone else");
        }
        if (open.remove(ticket, e)) {
            end(e);
        } else {
            throw new Refused("this hand-over ticket is unknown, already used or expired: ask for a new one");
        }
        if (clock.getAsLong() - e.expiresNanos() > 0) {
            throw new Refused("this hand-over ticket has expired: ask for a new one");
        }
        return e.request();
    }

    /** Releases what expired tickets hold. */
    public void sweep() {
        long now = clock.getAsLong();
        for (Iterator<Map.Entry<String, Entry>> i = open.entrySet().iterator(); i.hasNext();) {
            Map.Entry<String, Entry> x = i.next();
            if (now - x.getValue().expiresNanos() > 0) {
                i.remove();
                end(x.getValue());
            }
        }
    }

    /** Tickets still open (tests, status). */
    public int openCount() {
        return open.size();
    }

    /**
     * Marks a caller as a worker the host launched on this machine for a person who has no masked columns (the host decides; it is the only
     * kind of caller a mapped file is given to).
     */
    public void hostLaunched(String caller) {
        workers.add(caller);
    }

    /** Forgets a caller marked by {@link #hostLaunched}: the worker has ended. */
    public void released(String caller) {
        workers.remove(caller);
    }

    /**
     * Tells whether the host launched this caller as a worker on this machine: only such a caller is given a mapped file.
     *
     * @param caller the caller's name
     * @return true when the host launched it and it has not been released
     */
    public boolean isHostLaunched(String caller) {
        return workers.contains(caller);
    }

    private static void end(Entry e) {
        if (e.onEnd() != null) {
            try {
                e.onEnd().run();
            } catch (RuntimeException ignored) {
                // a release must not fail a redeem
            }
        }
    }
}
