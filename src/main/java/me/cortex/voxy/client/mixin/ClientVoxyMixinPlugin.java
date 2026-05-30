package me.cortex.voxy.client.mixin;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

public class ClientVoxyMixinPlugin implements IMixinConfigPlugin {
    private static boolean sodiumLegacy = true;
    private boolean valkyrienSkiesInstalled = false;
    private boolean nvidiumInstalled = false;
    private Set<String> availableClasses = Set.of();

    @Override
    public void onLoad(String mixinPackage) {
        availableClasses = detectAvailableClasses();
        valkyrienSkiesInstalled = detectAnyAvailableClass(List.of(
                "org.valkyrienskies.mod.api.ValkyrienSkies",
                "org.valkyrienskies.mod.common.ValkyrienSkiesMod",
                "org.valkyrienskies.core.impl.game.ships.ShipObjectClientWorld"
        ));
        nvidiumInstalled = availableClasses.contains("me.cortex.nvidium.RenderPipeline");
        try (InputStream stream = getClass().getClassLoader()
                .getResourceAsStream("me/jellysquid/mods/sodium/client/render/SodiumWorldRenderer.class")) {

            if (stream != null) {
                ClassReader reader = new ClassReader(stream);
                ClassNode node = new ClassNode();
                reader.accept(node, 0);

                for (MethodNode method : node.methods) {
                    if (method.name.equals("drawChunkLayer") && method.desc.contains("ChunkRenderMatrices")) {
                        sodiumLegacy = false;
                        break;
                    }
                }
            }
        } catch (Exception e) {
            // Mixin config plugins run extremely early under Connector/Forge.
            // Avoid touching the mod logger here because it can pull in Fabric-side
            // bootstrap classes before the environment is fully initialized.
            e.printStackTrace();
        }
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }

    @Override public List<String> getMixins() {
        List<String> mixins = new ArrayList<>(ClientMixinSelector.selectMixins(availableClasses, valkyrienSkiesInstalled, nvidiumInstalled));
        if (valkyrienSkiesInstalled && !nvidiumInstalled
                && availableClasses.contains("me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer")) {
            mixins.remove("sodium.MixinSodiumWorldRendererVS");
            mixins.add(sodiumLegacy ? "sodium.MixinSodiumWorldRendererVSLegacy" : "sodium.MixinSodiumWorldRendererVS");
        }
        return mixins;
    }

    private boolean detectAnyAvailableClass(List<String> candidates) {
        for (String className : candidates) {
            if (classExists(className)) {
                return true;
            }
        }
        return false;
    }

    private boolean classExists(String className) {
        return getClass().getClassLoader().getResource(className.replace('.', '/') + ".class") != null;
    }

    private Set<String> detectAvailableClasses() {
        Set<String> classNames = new LinkedHashSet<>();
        List<String> candidates = List.of(
                "com.moulberry.flashback.record.FlashbackMeta",
                "com.moulberry.flashback.record.Recorder",
                "net.irisshaders.iris.Iris",
                "net.irisshaders.iris.pipeline.IrisRenderingPipeline",
                "net.irisshaders.iris.samplers.IrisSamplers",
                "net.irisshaders.iris.gl.shader.StandardMacros",
                "net.irisshaders.iris.shaderpack.properties.PackRenderTargetDirectives",
                "net.irisshaders.iris.shaderpack.programs.ProgramSet",
                "net.irisshaders.iris.shaderpack.include.ShaderPackSourceNames",
                "net.irisshaders.iris.uniforms.CommonUniforms",
                "net.irisshaders.iris.uniforms.custom.CustomUniforms",
                "me.cortex.nvidium.RenderPipeline",
                "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer",
                "me.jellysquid.mods.sodium.client.render.chunk.DefaultChunkRenderer",
                "me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager",
                "me.jellysquid.mods.sodium.client.render.immediate.CloudRenderer",
                "me.jellysquid.mods.sodium.client.render.chunk.map.ChunkTracker",
                "me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI",
                "me.jellysquid.mods.sodium.client.render.chunk.compile.executor.ChunkJobQueue",
                "me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderMatrices",
                "me.jellysquid.mods.sodium.client.render.viewport.Viewport"
        );
        for (String className : candidates) {
            if (classExists(className)) {
                classNames.add(className);
            }
        }
        return classNames;
    }

    @Override
    public String getRefMapperConfig() { return null; }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
