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
import java.nio.file.Path;

/** PREVIEW. Maps a hot file (the server passes its safe mapper: MappedByteBuffer today, a shared Arena later). */
@FunctionalInterface
public interface HotMapper {
    /** Maps the whole file; the mapping is held by the entry until it unmaps. */
    HotMapping map(Path file) throws IOException;

    /**
     * Maps one section of a hot file ({@code length} at most 2 GB: a file of any size is mapped in pieces). The server's mapper maps the section
     * itself; the default maps the whole file and slices it. Every mapping a builder asks for is held by the entry (resident lock and touch
     * cover it) and released when the entry unmaps.
     */
    default HotMapping map(Path file, long offset, long length) throws IOException {
        HotMapping whole = map(file);
        return new HotMapping(whole.buffer().duplicate().order(java.nio.ByteOrder.LITTLE_ENDIAN).position((int) offset).limit((int) (offset + length)).slice()
                .order(java.nio.ByteOrder.LITTLE_ENDIAN), whole.release());
    }
}
