package me.cortex.voxy.client;

import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class StoragePathUtil {
    private StoragePathUtil() {
    }

    static Path resolveStorageBasePath(Path requestedBasePath) {
        return resolveStorageBasePath(requestedBasePath, defaultFallbackRoot());
    }

    static Path resolveStorageBasePath(Path requestedBasePath, Path fallbackRoot) {
        Path normalized = requestedBasePath.toAbsolutePath().normalize();
        if (isAsciiPath(normalized)) {
            return normalized;
        }
        return fallbackRoot
                .toAbsolutePath()
                .normalize()
                .resolve("instances")
                .resolve(shortSha256(normalized.toString()));
    }

    static boolean isAsciiPath(Path path) {
        String value = path.toAbsolutePath().normalize().toString();
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) > 0x7F) {
                return false;
            }
        }
        return true;
    }

    private static Path defaultFallbackRoot() {
        return resolveDefaultFallbackRoot(
                System.getenv("LOCALAPPDATA"),
                System.getenv("PROGRAMDATA"),
                System.getProperty("user.home")
        );
    }

    static Path resolveDefaultFallbackRoot(String localAppData, String programData, String userHome) {
        if (localAppData != null && !localAppData.isBlank() && isAscii(localAppData)) {
            return Path.of(localAppData, "VoxyStorage").normalize();
        }

        if (programData != null && !programData.isBlank() && isAscii(programData)) {
            return Path.of(programData, "VoxyStorage").normalize();
        }

        if (userHome != null && !userHome.isBlank()) {
            return Path.of(userHome, ".voxy", "storage").normalize();
        }

        return Path.of(".voxy", "storage").toAbsolutePath().normalize();
    }

    private static boolean isAscii(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) > 0x7F) {
                return false;
            }
        }
        return true;
    }

    private static String shortSha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes());
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                int unsigned = b & 0xFF;
                if (unsigned < 0x10) {
                    hex.append('0');
                }
                hex.append(Integer.toHexString(unsigned));
            }
            return hex.substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}
