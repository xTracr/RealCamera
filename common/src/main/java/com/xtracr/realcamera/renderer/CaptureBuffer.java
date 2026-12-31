package com.xtracr.realcamera.renderer;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xtracr.realcamera.compat.CompatibilityHelper;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;

/** The CPU reads ordinary entity vertices. Iris adds shader attributes when the mesh is replayed. */
final class CaptureBuffer {
    private static final @Nullable Iris IRIS = Iris.find();

    private CaptureBuffer() {
    }

    static BufferBuilder create(ByteBufferBuilder storage, RenderType type) {
        VertexFormat format = type.format();
        // Iris can extend the format at either the pipeline or the builder. Only
        // substitute its known entity layout. Other mods may supply custom formats.
        if (IRIS == null || (format != IRIS.entity && format != DefaultVertexFormat.NEW_ENTITY))
            return new BufferBuilder(storage, type.mode(), format);
        boolean previous = IRIS.skipExtension.get();
        try {
            IRIS.skipExtension.set(true);
            return new BufferBuilder(storage, type.mode(), DefaultVertexFormat.NEW_ENTITY);
        } finally {
            IRIS.skipExtension.set(previous);
        }
    }

    private record Iris(VertexFormat entity, ThreadLocal<Boolean> skipExtension) {
        @SuppressWarnings("unchecked")
        private static @Nullable Iris find() {
            if (!CompatibilityHelper.isModLoaded("iris")) return null;
            try {
                String prefix = "net.irisshaders.iris.vertices.";
                Object flag = Class.forName(prefix + "ImmediateState").getField("skipExtension").get(null);
                Object entity = Class.forName(prefix + "IrisVertexFormats").getField("ENTITY").get(null);
                if (flag instanceof ThreadLocal<?> local && local.get() instanceof Boolean && entity instanceof VertexFormat format)
                    return new Iris(format, (ThreadLocal<Boolean>) local);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Fall back to the default builder on other Iris versions.
            }
            return null;
        }
    }
}
