package me.cortex.voxy.commonImpl;

import me.cortex.voxy.common.Logger;
import me.cortex.voxy.common.config.Serialization;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

public class VoxyCommon implements ModInitializer {
    public static final String MOD_VERSION;
    public static final boolean IS_DEDICATED_SERVER;
    public static final boolean IS_IN_MINECRAFT;

    static {
        String modVersion = "<UNKNOWN>";
        boolean inMinecraft = false;
        boolean dedicatedServer = false;
        try {
            ModContainer mod = (ModContainer) FabricLoader.getInstance().getModContainer("voxy").orElse(null);
            if (mod == null) {
                Logger.error("Running voxy without minecraft");
            } else {
                inMinecraft = true;
                var version = mod.getMetadata().getVersion().getFriendlyString();
                var commitValue = mod.getMetadata().getCustomValue("commit");
                var commit = commitValue == null ? null : commitValue.getAsString();
                modVersion = VoxyMetadataUtil.buildVersionLabel(version, commit);
                dedicatedServer = FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER;
                Serialization.init();
            }
        } catch (Throwable e) {
            Logger.error("Failed to initialize VoxyCommon", e);
        }

        if (!inMinecraft) {
            Logger.warn("Voxy initialized in degraded mode");
        }
        MOD_VERSION = modVersion;
        IS_IN_MINECRAFT = inMinecraft;
        IS_DEDICATED_SERVER = dedicatedServer;
    }

    //This is hardcoded like this because people do not understand what they are doing
    public static boolean isVerificationFlagOn(String name) {
        return isVerificationFlagOn(name, false);
    }

    public static boolean isVerificationFlagOn(String name, boolean defaultOn) {
        return System.getProperty("voxy."+name, defaultOn?"true":"false").equals("true");
    }

    public static void breakpoint() {
        int breakpoint = 0;
    }

    @Override
    public void onInitialize() {

    }

    public interface IInstanceFactory {VoxyInstance create();}
    private static VoxyInstance INSTANCE;
    private static IInstanceFactory FACTORY = null;

    public static void setInstanceFactory(IInstanceFactory factory) {
        if (FACTORY != null) {
            throw new IllegalStateException("Cannot set instance factory more than once");
        }
        FACTORY = factory;
    }

    public static VoxyInstance getInstance() {
        return INSTANCE;
    }

    public static void shutdownInstance() {
        if (INSTANCE != null) {
            var instance = INSTANCE;
            INSTANCE = null;//Make it null before shutdown
            instance.shutdown();
        }
    }

    public static void createInstance() {
        if (FACTORY == null) {
            //Logger.info("Voxy factory");
            return;
        }
        if (INSTANCE != null) {
            throw new IllegalStateException("Cannot create multiple instances");
        }
        var instance = FACTORY.create();
        if (instance != null) {
            INSTANCE = instance;
        }
    }

    //Is voxy available in any capacity
    public static boolean isAvailable() {
        return FACTORY != null;
    }

    public static final boolean IS_MINE_IN_ABYSS = false;
}
