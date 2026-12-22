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

import com.ash.drishtiplatform.api.hot.HotStamp;
import java.net.URI;

/**
 * How a bulk answer is handed to another process: one shape for Python, Flight and, later, other workers. PREVIEW (0.12.0).
 *
 * @param kind     {@link Kind#MAPPED_FILE}: {@code location} is a file the worker maps; {@link Kind#FLIGHT}: {@code location} is the
 *                 Flight endpoint and {@code ticket} names the request, to be redeemed once by the caller that asked (for a mapped file the redeem releases the hold)
 * @param location the file or the endpoint
 * @param ticket   the single-use ticket
 * @param rows     the rows, or -1 when not known
 * @param stamp    the truth about the answer, or null
 * @param releaseCode for a mapped file: the code with which the server ends the redeem of the ticket through Flight (the normal end, the hold
 *                 released), so a client tells that end from a real refusal by code, not by words; null otherwise
 */
public record Handover(Kind kind, URI location, String ticket, long rows, HotStamp stamp, String releaseCode) {
    /**
     * A handover without a release code (a Flight endpoint, or a mapped file whose redeem needs no code).
     *
     * @param kind     how the answer is handed over
     * @param location the file or the endpoint
     * @param ticket   the single-use ticket
     * @param rows     the rows, or -1 when not known
     * @param stamp    the truth about the answer, or null
     */
    public Handover(Kind kind, URI location, String ticket, long rows, HotStamp stamp) {
        this(kind, location, ticket, rows, stamp, null);
    }

    /** How the answer reaches the other process. */
    public enum Kind {
        /** A file on this machine that the worker maps; the ticket's redeem releases the hold. */
        MAPPED_FILE,
        /** A Flight endpoint; the ticket names the request, redeemed once by the caller that asked. */
        FLIGHT
    }
}
