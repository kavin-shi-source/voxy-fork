package me.cortex.voxy.client.mixin;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientMixinSelectorTest {
    @Test
    void keepsOnlyMinecraftMixinsWhenOptionalTargetsAreAbsent() {
        List<String> mixins = ClientMixinSelector.selectMixins(Set.of(), false, false);

        assertEquals(List.of(
                "minecraft.MixinClientChunkCache",
                "minecraft.MixinClientLevel",
                "minecraft.MixinClientPacketListener",
                "minecraft.MixinDebugScreenOverlay",
                "minecraft.MixinFogRenderer",
                "minecraft.MixinGameRenderer",
                "minecraft.MixinLevelRenderer",
                "minecraft.MixinMinecraft",
                "minecraft.MixinRenderSystem",
                "minecraft.MixinStairBlock",
                "minecraft.MixinWindow"
        ), mixins);
    }

    @Test
    void addsSodiumAndIrisMixinsWhenTargetsExist() {
        List<String> mixins = ClientMixinSelector.selectMixins(Set.of(
                "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer",
                "me.jellysquid.mods.sodium.client.render.chunk.DefaultChunkRenderer",
                "me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager",
                "me.jellysquid.mods.sodium.client.render.immediate.CloudRenderer",
                "me.jellysquid.mods.sodium.client.render.chunk.map.ChunkTracker",
                "me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI",
                "me.jellysquid.mods.sodium.client.render.chunk.compile.executor.ChunkJobQueue",
                "net.irisshaders.iris.Iris",
                "net.irisshaders.iris.pipeline.IrisRenderingPipeline",
                "net.irisshaders.iris.samplers.IrisSamplers",
                "net.irisshaders.iris.gl.shader.StandardMacros",
                "net.irisshaders.iris.shaderpack.properties.PackRenderTargetDirectives",
                "net.irisshaders.iris.shaderpack.programs.ProgramSet",
                "net.irisshaders.iris.shaderpack.include.ShaderPackSourceNames",
                "net.irisshaders.iris.uniforms.CommonUniforms",
                "net.irisshaders.iris.uniforms.custom.CustomUniforms"
        ), false, false);

        assertTrue(mixins.contains("sodium.MixinDefaultChunkRenderer"));
        assertTrue(mixins.contains("iris.MixinIris"));
        assertTrue(mixins.contains("iris.CustomUniformsAccessor"));
        assertFalse(mixins.contains("nvidium.MixinRenderPipeline"));
    }
}
