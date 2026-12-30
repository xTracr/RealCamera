package com.xtracr.realcamera.renderer;

import com.mojang.blaze3d.vertex.*;
import com.xtracr.realcamera.compat.EMFCompat;
import com.xtracr.realcamera.mixin.accessor.CustomFeatureRenderer$StorageAccessor;
import com.xtracr.realcamera.mixin.accessor.ModelPartFeatureRenderer$StorageAccessor;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectSortedMaps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.NonNull;

import java.util.*;

public final class MultiVertexCatcher implements AutoCloseable {
    private final ModelFeatureRenderer modelRenderer = new ModelFeatureRenderer();
    private final SubmitNodeStorage storage = new SubmitNodeStorage();
    private final SubmitNodeCollector capture = new RoutingSubmitCollector(storage, storage);
    private final MeshCatcher meshCatcher = new MeshCatcher();

    private MultiVertexCatcher() {
    }

    public static MultiVertexCatcher create() {
        return new MultiVertexCatcher();
    }

    @SuppressWarnings("resource")
    private static void renderModelParts(Map<RenderType, List<SubmitNodeStorage.ModelPartSubmit>> modelPartSubmitsMap, MultiBufferSource.BufferSource bufferSource) {
        if (modelPartSubmitsMap.isEmpty()) return;
        PoseStack poseStack = new PoseStack();
        for (var entry : modelPartSubmitsMap.entrySet()) {
            RenderType renderType = entry.getKey();
            List<SubmitNodeStorage.ModelPartSubmit> modelPartSubmits = entry.getValue();
            VertexConsumer buffer = bufferSource.getBuffer(renderType);

            for (var submit : modelPartSubmits) {
                VertexConsumer wrappedBuffer = submit.sprite() == null ? buffer : submit.sprite().wrap(buffer);
                poseStack.last().set(submit.pose());
                submit.modelPart().render(poseStack, wrappedBuffer, submit.lightCoords(), submit.overlayCoords(), submit.tintedColor());
            }
        }
    }

    private static void renderCustomGeometry(Map<RenderType, List<SubmitNodeStorage.CustomGeometrySubmit>> customGeometrySubmits, MultiBufferSource.BufferSource bufferSource) {
        for (var entry : customGeometrySubmits.entrySet()) {
            VertexConsumer buffer = bufferSource.getBuffer(entry.getKey());
            for (var customGeometrySubmit : entry.getValue()) {
                customGeometrySubmit.customGeometryRenderer().render(customGeometrySubmit.pose(), buffer);
            }
        }
    }

    /**
     * @see FeatureRenderDispatcher#renderSolidFeatures()
     */
    private void renderSolidFeatures() {
        for (var collection : storage.getSubmitsPerOrder().values()) {
            modelRenderer.renderSolid(collection, meshCatcher, Minecraft.getInstance().renderBuffers().outlineBufferSource(), meshCatcher);
            renderModelParts(((ModelPartFeatureRenderer$StorageAccessor) collection.getModelPartSubmits()).getSolidModelPartSubmits(), meshCatcher);
            renderCustomGeometry(((CustomFeatureRenderer$StorageAccessor) collection.getCustomGeometrySubmits()).getSolidCustomGeometrySubmits(), meshCatcher);
        }
    }

    /**
     * @see FeatureRenderDispatcher#renderTranslucentFeatures()
     */
    private void renderTranslucentFeatures() {
        for (var collection : storage.getSubmitsPerOrder().values()) {
            modelRenderer.renderTranslucent(collection, meshCatcher, Minecraft.getInstance().renderBuffers().outlineBufferSource(), meshCatcher);
            renderModelParts(((ModelPartFeatureRenderer$StorageAccessor) collection.getModelPartSubmits()).getTranslucentModelPartSubmits(), meshCatcher);
            renderCustomGeometry(((CustomFeatureRenderer$StorageAccessor) collection.getCustomGeometrySubmits()).getTranslucentCustomGeometrySubmits(), meshCatcher);
        }
    }

    public void submit(EntityRenderDispatcher dispatcher, Entity entity, EntityRenderState state, PoseStack poseStack) {
        clear();
        submit(dispatcher, entity, state, poseStack, capture);
    }

    public void submit(EntityRenderDispatcher dispatcher, Entity entity, EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        // EMF also evaluates a provisional pose during submission. The real pose is
        // applied later by ModelFeatureRenderer and must begin at the same frame.
        try (var ignored = EMFCompat.preserve(entity)) {
            dispatcher.submit(state, new CameraRenderState(), 0, 0, 0, poseStack, collector);
        }
    }

    public SubmitNodeCollector initCollector() {
        clear();
        return storage;
    }

    public void clear() {
        storage.clear();
        meshCatcher.clear();
    }

    /** Release captures and native buffers owned by a short-lived preview catcher. */
    @Override
    public void close() {
        storage.clear();
        meshCatcher.close();
    }

    public @NonNull Iterable<IdentifiedVertexBuffer> collectBuffers() {
        if (!storage.getSubmitsPerOrder().isEmpty()) {
            renderSolidFeatures();
            renderTranslucentFeatures();
            storage.clear();
        }
        meshCatcher.endBatch();
        return meshCatcher::collectBuffers;
    }

    static final class MeshCatcher extends MultiBufferSource.BufferSource {
        private final SequencedMap<RenderType, ByteBufferBuilderPool> bufferPools = new Object2ObjectLinkedOpenHashMap<>();
        private final SequencedMap<MeshData, RenderType> caughtMeshes = new Object2ObjectLinkedOpenHashMap<>();

        private MeshCatcher() {
            super(new ByteBufferBuilder(0), Object2ObjectSortedMaps.emptyMap());
        }

        @Override
        public @NonNull VertexConsumer getBuffer(@NonNull RenderType renderType) {
            BufferBuilder bufferBuilder = startedBuilders.get(renderType);
            if (bufferBuilder != null) {
                endBatch(renderType, bufferBuilder);
            }
            ByteBufferBuilderPool bufferPool = bufferPools.computeIfAbsent(renderType, type -> new ByteBufferBuilderPool(type.bufferSize()));
            bufferBuilder = CaptureBuffer.create(bufferPool.getBuffer(), renderType);
            startedBuilders.put(renderType, bufferBuilder);
            return bufferBuilder;
        }

        public void clear() {
            startedBuilders.clear();
            for (var meshData : caughtMeshes.keySet()) {
                meshData.close();
            }
            caughtMeshes.clear();
            for (var byteBufferBuilderPool : bufferPools.values()) {
                byteBufferBuilderPool.release();
            }
        }

        private void close() {
            clear();
            for (var pool : bufferPools.values()) {
                for (var buffer : pool.pool) buffer.close();
            }
            bufferPools.clear();
            sharedBuffer.close();
        }

        @NonNull
        private Iterator<IdentifiedVertexBuffer> collectBuffers() {
            return caughtMeshes.entrySet().stream().map(entry -> IdentifiedVertexBuffer.create(entry.getValue(), entry.getKey())).iterator();
        }

        @Override
        public void endBatch() {
            for (var renderType : bufferPools.keySet()) {
                endBatch(renderType);
            }
        }

        @Override
        public void endBatch(@NonNull RenderType type) {
            BufferBuilder builder = this.startedBuilders.remove(type);
            if (builder != null) {
                endBatch(type, builder);
            }
        }

        @Override
        protected void endBatch(@NonNull RenderType renderType, BufferBuilder bufferBuilder) {
            MeshData meshData = bufferBuilder.build();
            if (meshData != null) {
                caughtMeshes.put(meshData, renderType);
            }
        }

        private static final class ByteBufferBuilderPool {
            private final int bufferSize;
            private ByteBufferBuilder[] pool = new ByteBufferBuilder[0];
            private int next = 0;

            public ByteBufferBuilderPool(int bufferSize) {
                this.bufferSize = bufferSize;
            }

            public ByteBufferBuilder getBuffer() {
                ByteBufferBuilder byteBufferBuilder;
                if (next < pool.length) {
                    byteBufferBuilder = pool[next++];
                } else {
                    pool = Arrays.copyOf(pool, pool.length + 1);
                    pool[next++] = byteBufferBuilder = new ByteBufferBuilder(bufferSize);
                }
                return byteBufferBuilder;
            }

            public void release() {
                next = 0;
            }
        }
    }
}
