package me.cortex.voxy.commonImpl.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class CommonVoxyMixinPlugin implements IMixinConfigPlugin {
    private Set<String> availableClasses = Set.of();

    @Override
    public void onLoad(String mixinPackage) {
        availableClasses = Set.of(
                "org.popcraft.chunky.platform.FabricWorld",
                "com.seibel.distanthorizons.core.api.internal.SharedApi"
        ).stream().filter(this::classExists).collect(java.util.stream.Collectors.toSet());
    }

    private boolean classExists(String className) {
        return getClass().getClassLoader().getResource(className.replace('.', '/') + ".class") != null;
    }

    @Override
    public String getRefMapperConfig() { return null; }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return CommonMixinSelector.selectMixins(availableClasses);
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
