package me.cortex.voxy.commonImpl.importers;

import java.util.Arrays;

final class DhColumnDataCapacity {
    private DhColumnDataCapacity() {
    }

    static DataArrays create(int initialCapacity) {
        return new DataArrays(
                new int[initialCapacity],
                new int[initialCapacity],
                new int[initialCapacity],
                new byte[initialCapacity],
                new byte[initialCapacity]
        );
    }

    static DataArrays ensureCapacity(DataArrays arrays, int requiredCapacity) {
        if (arrays.ids().length >= requiredCapacity) {
            return arrays;
        }
        int newCapacity = Math.max(requiredCapacity, arrays.ids().length * 2);
        return new DataArrays(
                Arrays.copyOf(arrays.ids(), newCapacity),
                Arrays.copyOf(arrays.heights(), newCapacity),
                Arrays.copyOf(arrays.bottomYs(), newCapacity),
                Arrays.copyOf(arrays.skyLights(), newCapacity),
                Arrays.copyOf(arrays.blockLights(), newCapacity)
        );
    }

    record DataArrays(int[] ids, int[] heights, int[] bottomYs, byte[] skyLights, byte[] blockLights) {
    }
}
