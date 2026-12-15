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
package com.ash.drishtiplatform.api.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/** The heap scratch rows ({@link Scratch#onHeap}, the default of {@link ImageWriter#scratch}): the contract of the file's, bit for bit. */
class ScratchOnHeapTest {

    static final int W = 509;

    @Test
    void everyRowComesBackBitForBit() throws Exception {
        SplittableRandom r = new SplittableRandom(3);
        double[][] want = new double[300][W];
        try (Scratch s = Scratch.onHeap(W)) {
            for (int i = 0; i < want.length; i++) {
                for (int j = 0; j < W; j++) {
                    want[i][j] = r.nextDouble() - 0.5;
                }
                want[i][0] = i % 5 == 0 ? -0.0 : want[i][0];
                want[i][1] = i % 9 == 0 ? Double.longBitsToDouble(0x7ff8_0000_dead_beefL) : want[i][1];
                assertThat(s.add(want[i], W)).isEqualTo(i);
            }
            DoubleVectors v = s.finish();
            assertThat(v.rows()).isEqualTo(300);
            assertThat(v.width()).isEqualTo(W);
            for (int i = 0; i < want.length; i++) {
                double[] got = new double[W];
                v.row(i).get(0, got, 0, W);
                for (int j = 0; j < W; j++) {
                    assertThat(Double.doubleToRawLongBits(got[j])).isEqualTo(Double.doubleToRawLongBits(want[i][j]));
                }
            }
            assertThatThrownBy(() -> s.add(new double[W], W)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void aShortRowIsNanPaddedAndTheViewRefusesAfterClose() throws Exception {
        Scratch s = Scratch.onHeap(4);
        s.add(new double[] {1, 2}, 2);
        DoubleVectors v = s.finish();
        assertThat(v.value(0, 1)).isEqualTo(2);
        assertThat(v.value(0, 2)).isNaN();
        s.close();
        assertThatThrownBy(() -> v.value(0, 0)).hasMessageContaining("ENG-5024");
        s.close();
    }

    @Test
    void aHeapImageBuildUsesItAndEndsItWithTheBuilder() throws Exception {
        Scratch[] made = {null};
        DoubleVectors[] view = {null};
        Image image = HeapImage.of("heap", w -> {
            Scratch s = w.scratch("rows", 2);
            made[0] = s;
            s.add(new double[] {1, 2}, 2);
            s.add(new double[] {3, 4}, 2);
            DoubleVectors v = s.finish();
            view[0] = v;
            w.doubles("sums", 1, 2, (i, into) -> {
                into[0] = v.value(0, 0) + v.value(1, 0);
                into[1] = v.value(0, 1) + v.value(1, 1);
            });
            w.bytes("b", ByteBuffer.wrap(new byte[] {1}));
        });
        assertThat(image.doubles("sums").value(0, 1)).isEqualTo(6);
        assertThatThrownBy(() -> view[0].value(0, 0)).as("the scratch ended with the builder").hasMessageContaining("ENG-5024");
    }
}
