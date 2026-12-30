package net.irisshaders.iris.mixin;

/**
 * Compile-only parameter type of ShadowRenderer.renderShadows. MixinExtras
 * 0.4.1 requires an exact descriptor even when the parameter is @Coerce.
 * The runtime definition belongs to Iris.
 */
public interface LevelRendererAccessor {
}
