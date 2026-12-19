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

import java.io.IOException;
import java.time.LocalDate;
import java.util.Map;

/**
 * PREVIEW. A {@link HotBuilder} that knows the day stamps of its own tables (a source entry: the plugin that reads the table). The node's
 * hot memory asks it for the {@link HotInputs#dayStamps()} of a date; a builder that is not one is given them by its module.
 */
public interface HotStamping {
    /** Symbolic table name to the day stamp of {@code date}; throws when the table or the date cannot be read (the date is then served cold). */
    Map<String, String> dayStamps(LocalDate date) throws IOException;
}
