package me.cortex.voxy.commonImpl;

import java.util.function.Consumer;
import java.util.function.Supplier;

final class WorldEngineCreationGuard {
    private WorldEngineCreationGuard() {
    }

    static <T> T tryCreate(Supplier<T> factory, Consumer<RuntimeException> failureHandler) {
        try {
            return factory.get();
        } catch (RuntimeException e) {
            failureHandler.accept(e);
            return null;
        }
    }
}
