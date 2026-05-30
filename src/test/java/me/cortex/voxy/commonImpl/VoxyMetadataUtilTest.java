package me.cortex.voxy.commonImpl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VoxyMetadataUtilTest {
    @Test
    void fallsBackToVersionWhenCommitMetadataIsMissing() {
        assertEquals("0.2.14-alpha", VoxyMetadataUtil.buildVersionLabel("0.2.14-alpha", null));
    }

    @Test
    void truncatesCommitWhenMetadataIsPresent() {
        assertEquals("0.2.14-alpha-69b19fe", VoxyMetadataUtil.buildVersionLabel("0.2.14-alpha", "69b19feebf377dd2b6024398f66a6b36cc2515cc"));
    }

    @Test
    void keepsShortCommitWithoutSubstringFailure() {
        assertEquals("0.2.14-alpha-abc", VoxyMetadataUtil.buildVersionLabel("0.2.14-alpha", "abc"));
    }
}
