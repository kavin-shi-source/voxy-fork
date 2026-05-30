package me.cortex.voxy.common.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SerializationTest {
    @Test
    void returnsEmptyClassListWhenPackageResourceStreamIsMissing() {
        List<String> classes = Serialization.collectAllClasses(null, "me.cortex.voxy");

        assertEquals(List.of(), classes);
    }
}
