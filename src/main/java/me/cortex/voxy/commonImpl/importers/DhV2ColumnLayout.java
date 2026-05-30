package me.cortex.voxy.commonImpl.importers;

final class DhV2ColumnLayout {
    private DhV2ColumnLayout() {
    }

    static int assignOffsets(int[] counts, int[] offsets, int minX, int maxX, int minZ, int maxZ, int startingTotal) {
        int total = startingTotal;
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                int idx = x * 64 + z;
                offsets[idx] = total;
                total += counts[idx];
            }
        }
        return total;
    }
}
