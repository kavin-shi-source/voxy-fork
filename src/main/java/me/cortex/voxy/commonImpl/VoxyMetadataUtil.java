package me.cortex.voxy.commonImpl;

public final class VoxyMetadataUtil {
    private VoxyMetadataUtil() {}

    public static String buildVersionLabel(String version, String commit) {
        if (commit == null || commit.isBlank()) {
            return version;
        }
        return version + "-" + commit.substring(0, Math.min(commit.length(), 7));
    }
}
