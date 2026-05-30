package me.cortex.voxy.client;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoragePathUtilTest {
    @Test
    void prefersUserHomeWhenWindowsSpecificRootsAreUnavailable() {
        Path resolved = StoragePathUtil.resolveDefaultFallbackRoot(null, null, "/home/tester");

        assertEquals(Path.of("/home/tester", ".voxy", "storage").normalize(), resolved);
    }

    @Test
    void prefersLocalAppDataWhenAvailableAndAscii() {
        Path resolved = StoragePathUtil.resolveDefaultFallbackRoot("C:/Users/test/AppData/Local", null, "/home/tester");

        assertEquals(Path.of("C:/Users/test/AppData/Local", "VoxyStorage").normalize(), resolved);
    }

    @Test
    void keepsAsciiPathUnchanged() {
        Path original = Path.of("D:/Minecraft/instances/voxy/.voxy/saves");
        Path fallbackRoot = Path.of("C:/VoxyStorage");

        Path resolved = StoragePathUtil.resolveStorageBasePath(original, fallbackRoot);

        assertEquals(original.normalize().toAbsolutePath(), resolved);
    }

    @Test
    void rewritesUnicodePathIntoAsciiFallbackRoot() {
        Path original = Path.of("D:/5414203/MC-PCL2/.minecraft/versions/汉堡农场5-29/.voxy/saves");
        Path fallbackRoot = Path.of("C:/VoxyStorage");

        Path resolved = StoragePathUtil.resolveStorageBasePath(original, fallbackRoot);

        assertNotEquals(original.normalize().toAbsolutePath(), resolved);
        assertTrue(resolved.startsWith(fallbackRoot));
        assertTrue(StoragePathUtil.isAsciiPath(resolved));
    }
}
