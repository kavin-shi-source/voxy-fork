package me.cortex.voxy.commonImpl.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class CommonMixinSelector {
    private CommonMixinSelector() {}

    public static List<String> selectMixins(Set<String> availableClasses) {
        List<String> mixins = new ArrayList<>();
        mixins.add("minecraft.MixinWorld");

        if (availableClasses.contains("org.popcraft.chunky.platform.FabricWorld")) {
            mixins.add("chunky.MixinFabricWorld");
        }

        if (availableClasses.contains("com.seibel.distanthorizons.core.api.internal.SharedApi")) {
            mixins.add("distanthorizons.MixinSharedApi");
        }

        return mixins;
    }
}
