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

import java.time.Duration;
import java.time.Instant;

/**
 * PREVIEW. One job as the Jobs page, the CLI and the read contract show it.
 *
 * @param id the full name
 * @param title its title
 * @param module the module part of the id
 * @param state {@code active}, {@code paused} (a person paused it; survives a restart) or {@code not active} (its module, engine or
 *     command is switched off, or this node is not the one that runs it)
 * @param why the words for a paused or not active job (who, when, reason; or which switch); empty when active
 * @param schedule the schedule in words, as declared
 * @param next the next fire on this node, or null
 * @param lastStart when the last run started, or null
 * @param lastState how the last run ended ({@link JobResult} states), {@code running}, or empty when it never ran
 * @param lastDuration how long the last finished run took, or null
 * @param node the node that runs it now
 * @param health {@code ok}, {@code late} or {@code degraded}, with {@code why} words for the latter two
 */
public record JobView(String id, String title, String module, String state, String why, String schedule, Instant next, Instant lastStart,
        String lastState, Duration lastDuration, String node, String health) {
}
