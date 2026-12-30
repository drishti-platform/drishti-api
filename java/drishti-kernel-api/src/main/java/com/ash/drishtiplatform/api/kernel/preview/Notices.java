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

import com.ash.drishtiplatform.api.kernel.services.Kernel;
import java.util.Map;
import java.util.Optional;

/**
 * How a Java module raises the notices its {@code module.yaml} declares ({@code notices:}, {@link NoticeContract}; KV-D1 D1-12, KG-2 fixes 13
 * and 14). The kernel gives each started module its own instance as a bean of the module's context (inject {@code Notices}); it is bound to that
 * module, so a module raises only its own kinds. A raised notice is one inbox row of the person it is for, read as the live table
 * {@code kernel.notices}. The same rules hold as for a manifest's notices: the kind is declared by this module; the fields are only the declared
 * ones, of their types, at most {@value NoticeContract#MAX_FIELD_BYTES} bytes as JSON, keys and small facts, never a row value or a masked column;
 * the person holds one of the kind's {@code requires} when it is raised (and again when it is read); at most a site-set number of notices from
 * one module to one person in an hour. PREVIEW, as {@link ActionContract}.
 *
 * <pre>
 * &#64;Autowired Notices notices;
 * notices.raise("loads.failed", "alice", Map.of("load", "trades 2026-12-30", "reason", "3 rows refused"));
 * </pre>
 */
public interface Notices {

    /**
     * Raises one notice of this module's kind {@code kind} for the person {@code to}.
     *
     * @return the notice's id, or empty when the person turned this kind off (nothing is stored)
     * @throws Kernel.Refused {@code 404 ACT-404} for a kind this module does not declare, {@code 403 ACT-403} for another module's kind,
     *                        {@code 422 ACT-422} for fields the kind does not declare, of the wrong type or too large, or a person who may
     *                        not receive the kind, {@code 429 ACT-429} past the hourly cap, {@code 503 ACT-503} when this server keeps no
     *                        notices
     */
    Optional<Long> raise(String kind, String to, Map<String, ?> fields);

    /** A server that keeps no notices: every raise is refused ({@code 503 ACT-503}). */
    Notices NONE = (kind, to, fields) -> {
        throw new Kernel.Refused(503, "ACT-503", "this server keeps no notices");
    };
}
