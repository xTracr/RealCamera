package com.xtracr.realcamera.renderer;

import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Render identity for a captured buffer. Keep textureId() on this class so
 * existing skin mods can alias it for both binding and head masking.
 */
public abstract class BuiltIterableBuffer extends IterableVertexBuffer implements IdentifiedGeometry {
    private final RenderType renderType;
    private final String textureId;

    BuiltIterableBuffer(RenderType renderType, String textureId, MeshData meshData) {
        super(meshData);
        this.renderType = renderType;
        this.textureId = textureId;
    }

    @Override
    public RenderType renderType() {
        return renderType;
    }

    @Override
    public String textureId() {
        return textureId;
    }
}
