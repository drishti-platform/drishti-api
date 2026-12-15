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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.engine.DoubleVectors;
import com.ash.drishtiplatform.api.engine.EngineException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The scratch rows of an image build in a file: every bit as given, whole rows in pieces, released with the file deleted. */
class ScratchFileTest {

    static final int W = 509;
    static final long NAN_PAYLOAD = 0x7ff8_0000_dead_beefL;

    static double[] row(SplittableRandom r, int i) {
        double[] v = new double[W];
        for (int j = 0; j < W; j++) {
            v[j] = r.nextDouble() * 1e6 - 5e5;
        }
        if (i % 7 == 0) {
            v[0] = -0.0;
        }
        if (i % 11 == 0) {
            v[1] = Double.longBitsToDouble(NAN_PAYLOAD);
        }
        if (i % 13 == 0) {
            v[2] = Double.MIN_VALUE;
        }
        return v;
    }

    static ScratchFile scratch(Path dir, long piece, AtomicLong live) throws Exception {
        return new ScratchFile(dir.resolve("x.kept.0.rows.part"), W, KeptImages.Mapper.JDK, KeptImages.Room.FREE_SPACE, piece, live);
    }

    @Test
    void everyRowComesBackBitForBitAcrossPieces(@TempDir Path dir) throws Exception {
        AtomicLong live = new AtomicLong();
        try (ScratchFile s = scratch(dir, 1L << 20, live)) {          // 1 MB pieces: 257 rows each, so 1,000 rows cross three pieces
            SplittableRandom r = new SplittableRandom(7);
            for (int i = 0; i < 1000; i++) {
                assertThat(s.add(row(r, i), W)).isEqualTo(i);
            }
            assertThat(s.rows()).isEqualTo(1000);
            assertThat(s.bytes()).isEqualTo(8L * 1000 * W);
            DoubleVectors v = s.finish();
            assertThat(live.get()).isEqualTo(8L * 1000 * W);
            r = new SplittableRandom(7);
            for (int i = 0; i < 1000; i++) {
                double[] want = row(r, i);
                double[] got = new double[W];
                v.row(i).get(0, got, 0, W);
                for (int j = 0; j < W; j++) {
                    assertThat(Double.doubleToRawLongBits(got[j])).as("row %d value %d", i, j).isEqualTo(Double.doubleToRawLongBits(want[j]));
                }
            }
            assertThat(Double.doubleToRawLongBits(v.value(14, 0))).isEqualTo(Double.doubleToRawLongBits(-0.0));
            assertThat(Double.doubleToRawLongBits(v.value(11, 1))).isEqualTo(NAN_PAYLOAD);
            double[] acc = new double[W];
            v.addInto(acc, com.ash.drishtiplatform.api.engine.RowSet.range(0, 3));
            assertThat(acc[3]).isEqualTo(v.value(0, 3) + v.value(1, 3) + v.value(2, 3));
        }
        assertThat(live.get()).as("closed: the bytes are given back").isZero();
        assertThat(dir.resolve("x.kept.0.rows.part")).doesNotExist();
    }

    @Test
    void aShortRowIsPaddedWithNanAndTheLengthIsClamped(@TempDir Path dir) throws Exception {
        try (ScratchFile s = scratch(dir, ImageFile.PIECE_BYTES, new AtomicLong())) {
            s.add(new double[] {1, 2, 3}, 3);
            double[] longer = new double[W + 5];
            longer[1] = 5;
            s.add(longer, W + 5);                                     // a longer vector is cut to the width
            DoubleVectors v = s.finish();
            assertThat(v.value(0, 2)).isEqualTo(3);
            assertThat(v.value(0, 3)).isNaN();
            assertThat(v.value(0, W - 1)).isNaN();
            assertThat(v.value(1, 1)).isEqualTo(5);
            assertThat(v.value(1, 2)).isZero();
            assertThat(v.value(1, W - 1)).isZero();
        }
    }

    @Test
    void afterFinishNothingIsAdded_afterCloseNothingIsRead_closeTwiceIsNothing(@TempDir Path dir) throws Exception {
        ScratchFile s = scratch(dir, ImageFile.PIECE_BYTES, new AtomicLong());
        s.add(new double[W], W);
        DoubleVectors v = s.finish();
        assertThatThrownBy(() -> s.add(new double[W], W)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(s::finish).isInstanceOf(IllegalStateException.class);
        assertThat(v.value(0, 0)).isZero();
        s.close();
        assertThat(Files.exists(dir.resolve("x.kept.0.rows.part"))).isFalse();
        assertThatThrownBy(() -> v.value(0, 0)).hasMessageContaining("ENG-5024");
        s.close();                                                    // a second close does nothing
    }

    @Test
    void noRowsIsAnEmptyView(@TempDir Path dir) throws Exception {
        try (ScratchFile s = scratch(dir, ImageFile.PIECE_BYTES, new AtomicLong())) {
            assertThat(s.finish().rows()).isZero();
        }
    }

    @Test
    void aDiskThatRefusesIsAskedEverySixtyFourMegabytes(@TempDir Path dir) throws Exception {
        long[] asked = {0, 0};
        KeptImages.Room room = (d, written) -> {
            asked[0]++;
            asked[1] = written;
            if (written >= 128L << 20) {
                throw KeptImages.refused(d, written, 0, "test");
            }
        };
        double[] row = new double[W];
        try (ScratchFile s = new ScratchFile(dir.resolve("y.kept.0.rows.part"), W, KeptImages.Mapper.JDK, room, ImageFile.PIECE_BYTES,
                new AtomicLong())) {
            int rowsFor64Mb = (int) ((64L << 20) / (8L * W));
            assertThatThrownBy(() -> {
                for (int i = 0; i < 4 * rowsFor64Mb; i++) {
                    s.add(row, W);
                }
            }).isInstanceOf(EngineException.class).hasMessageContaining("the kept images' disk cannot hold this build")
                    .extracting(e -> ((EngineException) e).code()).isEqualTo("ENG-5003");
            assertThat(asked[0]).isEqualTo(2);
            assertThat(asked[1]).isGreaterThanOrEqualTo(128L << 20).isLessThan(140L << 20);
        }
    }
}
