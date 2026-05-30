package me.cortex.voxy.commonImpl.importers;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class DhStreamReader {
    private DhStreamReader() {
    }

    static byte[] readAllBytes(InputStream in, int initialBufferSize) throws IOException {
        byte[] buffer = new byte[initialBufferSize];
        int read;
        try (in; var out = new ByteArrayOutputStream(initialBufferSize)) {
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }
}
