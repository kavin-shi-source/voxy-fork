package me.cortex.voxy.client.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class ClientMixinSelector {
    private ClientMixinSelector() {}

    public static List<String> selectMixins(Set<String> availableClasses, boolean valkyrienSkiesInstalled, boolean nvidiumInstalled) {
        List<String> mixins = new ArrayList<>(List.of(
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
        ));

        if (availableClasses.contains("com.moulberry.flashback.record.FlashbackMeta")) {
            mixins.add("flashback.MixinFlashbackMeta");
        }
        if (availableClasses.contains("com.moulberry.flashback.record.Recorder")) {
            mixins.add("flashback.MixinFlashbackRecorder");
        }

        if (availableClasses.contains("net.irisshaders.iris.uniforms.custom.CustomUniforms")) {
            mixins.add("iris.CustomUniformsAccessor");
        }
        if (availableClasses.contains("net.irisshaders.iris.pipeline.IrisRenderingPipeline")) {
            mixins.add("iris.IrisRenderingPipelineAccessor");
            mixins.add("iris.MixinIrisRenderingPipeline");
        }
        if (availableClasses.contains("net.irisshaders.iris.Iris")) {
            mixins.add("iris.MixinIris");
        }
        if (availableClasses.contains("net.irisshaders.iris.samplers.IrisSamplers")) {
            mixins.add("iris.MixinIrisSamplers");
        }
        if (availableClasses.contains("net.irisshaders.iris.gl.shader.StandardMacros")) {
            mixins.add("iris.MixinStandardMacros");
        }
        if (availableClasses.contains("net.irisshaders.iris.shaderpack.properties.PackRenderTargetDirectives")) {
            mixins.add("iris.MixinPackRenderTargetDirectives");
        }
        if (availableClasses.contains("net.irisshaders.iris.shaderpack.programs.ProgramSet")) {
            mixins.add("iris.MixinProgramSet");
        }
        if (availableClasses.contains("net.irisshaders.iris.shaderpack.include.ShaderPackSourceNames")) {
            mixins.add("iris.MixinShaderPackSourceNames");
        }
        if (availableClasses.contains("net.irisshaders.iris.uniforms.CommonUniforms")) {
            mixins.add("iris.MixinMatrixUniforms");
        }
        if (availableClasses.contains("net.irisshaders.iris.Iris")
                && availableClasses.contains("me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderMatrices")) {
            mixins.add("iris.MixinLevelRenderer");
        }

        if (availableClasses.contains("me.cortex.nvidium.RenderPipeline")
                && availableClasses.contains("me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderMatrices")
                && availableClasses.contains("me.jellysquid.mods.sodium.client.render.viewport.Viewport")) {
            mixins.add("nvidium.MixinRenderPipeline");
        }

        if (availableClasses.contains("me.jellysquid.mods.sodium.client.render.chunk.map.ChunkTracker")) {
            mixins.add("sodium.AccessorChunkTracker");
        }
        if (availableClasses.contains("me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI")) {
            mixins.add("sodium.AccessorSodiumOptionsGUI");
            mixins.add("sodium.MixinSodiumOptionsGUI");
        }
        if (availableClasses.contains("me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer")) {
            mixins.add("sodium.AccessorSodiumWorldRenderer");
            mixins.add("sodium.MixinSodiumWorldRenderer");
            if (valkyrienSkiesInstalled && !nvidiumInstalled) {
                mixins.add("sodium.MixinSodiumWorldRendererVS");
            }
        }
        if (availableClasses.contains("me.jellysquid.mods.sodium.client.render.chunk.compile.executor.ChunkJobQueue")) {
            mixins.add("sodium.MixinChunkJobQueue");
        }
        if (availableClasses.contains("me.jellysquid.mods.sodium.client.render.immediate.CloudRenderer")) {
            mixins.add("sodium.MixinCloudRenderer");
        }
        if (availableClasses.contains("me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager")) {
            mixins.add("sodium.MixinRenderSectionManager");
        }
        if (availableClasses.contains("me.jellysquid.mods.sodium.client.render.chunk.DefaultChunkRenderer") && !valkyrienSkiesInstalled) {
            mixins.add("sodium.MixinDefaultChunkRenderer");
        }

        return mixins;
    }
}
