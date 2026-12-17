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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class HandoverTicketsTest {
    private final AtomicLong now = new AtomicLong();
    private final HandoverTickets book = new HandoverTickets(Duration.ofSeconds(60), now::get);

    @Test
    void aTicketIsRedeemedByItsCallerOnce() {
        String t = book.issue("alice", "{\"kind\":\"trade\"}", null);
        assertEquals("{\"kind\":\"trade\"}", book.redeem(t, "alice"));
        assertThrows(HandoverTickets.Refused.class, () -> book.redeem(t, "alice"));
    }

    @Test
    void aTicketUsedByAnotherCallerIsRefusedAndStaysUnused() {
        String t = book.issue("alice", "r", null);
        assertThrows(HandoverTickets.Refused.class, () -> book.redeem(t, "bob"));
        assertEquals("r", book.redeem(t, "alice"));
    }

    @Test
    void aLateTicketIsRefusedAndItsHoldReleased() {
        AtomicBoolean released = new AtomicBoolean();
        String t = book.issue("alice", "r", () -> released.set(true));
        now.addAndGet(Duration.ofSeconds(61).toNanos());
        assertThrows(HandoverTickets.Refused.class, () -> book.redeem(t, "alice"));
        assertTrue(released.get());
        assertEquals(0, book.openCount());
    }

    @Test
    void anUnusedTicketExpiresOnTheNextSweep() {
        AtomicBoolean released = new AtomicBoolean();
        book.issue("alice", "r", () -> released.set(true));
        now.addAndGet(Duration.ofSeconds(61).toNanos());
        book.sweep();
        assertTrue(released.get());
    }
}
