package com.xtracr.realcamera.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xtracr.realcamera.RealCameraCore;
import com.xtracr.realcamera.compat.EMFCompat;
import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

// A single scope per shadow pass avoids intercepting every entity in the world.
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowRenderer", remap = false)
abstract class MixinIrisShadowRenderer {
    @WrapMethod(method = "renderShadows", remap = false, require = 0, expect = 0, allow = 1)
    private void realcamera$preserveAnimation(LevelRendererAccessor renderer, Camera camera, CameraRenderState state, Operation<Void> original) {
        var entity = RealCameraCore.isRendering() ? Minecraft.getInstance().getCameraEntity() : null;
        try (var ignored = EMFCompat.preserve(entity)) {
            original.call(renderer, camera, state);
        }
    }
}
