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

import java.nio.file.Path;
import java.time.Duration;

/**
 * The scan hook of the upload door (KV-D1 D1-11, KG-2 fix 9): a site installs at most one scanner as a bean of this type. It runs on the
 * stored bytes before a handle exists, within a time limit; a scanner error or timeout refuses the upload ({@code ACT-415}) and the bytes are
 * deleted at once. An upload contract with {@code scan: required} on a server without a scanner refuses every upload. The audit names the
 * scanner ({@link #id}) and its verdict, never a byte. No scanner ships with Drishti. PREVIEW.
 */
public interface UploadScan {

    /** The scanner's name, for the audit ({@code site-av}). */
    String id();

    /**
     * Scans one stored file. Must return within {@code limit} (the server stops waiting then and refuses the upload).
     *
     * @param file      the stored bytes (read only; never moved or kept by the scanner)
     * @param mediaType the media type the server found by content
     * @param limit     the time the server waits
     */
    Verdict scan(Path file, String mediaType, Duration limit) throws Exception;

    /** A scan's answer: clean, or not with the words a person reads ("a known virus signature"). */
    record Verdict(boolean clean, String words) {
        public static Verdict ok() {
            return new Verdict(true, "");
        }

        public static Verdict refused(String words) {
            return new Verdict(false, words == null ? "" : words);
        }
    }
}
