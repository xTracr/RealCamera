package com.xtracr.realcamera.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Check optional targets without defining mod classes while mixins are being selected. */
public final class OptionalMixinPlugin implements IMixinConfigPlugin {
    private static boolean present(String className) {
        return OptionalMixinPlugin.class.getClassLoader().getResource(className.replace('.', '/') + ".class") != null;
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith(".MixinIrisShadowRenderer"))
            return present(target) && present("traben.entity_model_features.utils.EMFEntity")
                    && present("com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod");
        return true;
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> mine, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
