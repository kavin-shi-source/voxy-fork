package me.cortex.voxy.commonImpl.mixin;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommonMixinSelectorTest {
    @Test
    void keepsOnlyMinecraftMixinWhenOptionalIntegrationsAreAbsent() {
        List<String> mixins = CommonMixinSelector.selectMixins(Set.of());

        assertEquals(List.of("minecraft.MixinWorld"), mixins);
    }

    @Test
    void includesOptionalMixinWhenTargetClassExists() {
        List<String> mixins = CommonMixinSelector.selectMixins(Set.of(
                "org.popcraft.chunky.platform.FabricWorld",
                "com.seibel.distanthorizons.core.api.internal.SharedApi"
        ));

        assertEquals(List.of(
                "minecraft.MixinWorld",
                "chunky.MixinFabricWorld",
                "distanthorizons.MixinSharedApi"
        ), mixins);
    }

    @Test
    void skipsOptionalMixinWhenOnlyTargetClassNamePatternDiffers() {
        List<String> mixins = CommonMixinSelector.selectMixins(Set.of("org.popcraft.chunky.platform.ForgeWorld"));

        assertEquals(List.of("minecraft.MixinWorld"), mixins);
    }
}
