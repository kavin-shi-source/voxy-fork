package me.cortex.voxy.commonImpl.importers;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DhV2ColumnLayoutTest {
    @Test
    void assignOffsetsAccumulatesCountsAcrossRanges() {
        int[] counts = new int[64 * 64];
        int[] offsets = new int[64 * 64];

        counts[index(1, 1)] = 2;
        counts[index(1, 2)] = 3;
        counts[index(2, 1)] = 1;

        int total = DhV2ColumnLayout.assignOffsets(counts, offsets, 1, 3, 1, 3, 7);

        assertEquals(13, total);
        assertArrayEquals(new int[] {7, 9, 12}, new int[] {
                offsets[index(1, 1)],
                offsets[index(1, 2)],
                offsets[index(2, 1)]
        });
    }

    @Test
    void ensureCapacityGrowsDataPointArraysBeyondOriginalLimit() {
        DhColumnDataCapacity.DataArrays arrays = DhColumnDataCapacity.create(8192);

        DhColumnDataCapacity.DataArrays grown = DhColumnDataCapacity.ensureCapacity(arrays, 8193);

        assertTrue(grown.ids().length >= 8193);
        assertTrue(grown.heights().length >= 8193);
        assertTrue(grown.bottomYs().length >= 8193);
        assertTrue(grown.skyLights().length >= 8193);
        assertTrue(grown.blockLights().length >= 8193);
    }

    @Test
    void readAllBytesConsumesInputLargerThanInitialBuffer() throws Exception {
        byte[] payload = new byte[200_000];
        for (int i = 0; i < payload.length; i++) {
            payload[i] = (byte) (i * 31);
        }

        byte[] read = DhStreamReader.readAllBytes(new ByteArrayInputStream(payload), 65_536);

        assertArrayEquals(payload, read);
    }

    private static int index(int x, int z) {
        return x * 64 + z;
    }
}
