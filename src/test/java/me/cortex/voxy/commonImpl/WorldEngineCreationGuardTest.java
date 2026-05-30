package me.cortex.voxy.commonImpl;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class WorldEngineCreationGuardTest {
    @Test
    void returnsCreatedValueWhenFactorySucceeds() {
        Object created = new Object();

        Object result = WorldEngineCreationGuard.tryCreate(() -> created, error -> {
            throw new AssertionError("failure handler should not be called", error);
        });

        assertSame(created, result);
    }

    @Test
    void returnsNullAndForwardsRuntimeExceptionWhenFactoryFails() {
        RuntimeException failure = new RuntimeException("boom");
        AtomicReference<RuntimeException> seen = new AtomicReference<>();

        Object result = WorldEngineCreationGuard.tryCreate(() -> {
            throw failure;
        }, seen::set);

        assertNull(result);
        assertEquals(failure, seen.get());
    }
}
