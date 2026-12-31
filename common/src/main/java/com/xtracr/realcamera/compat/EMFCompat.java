package com.xtracr.realcamera.compat;

import com.xtracr.realcamera.RealCamera;
import it.unimi.dsi.fastutil.objects.Object2FloatMap;
import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.function.Function;

/** Make auxiliary poses read-only from the animation's point of view. */
public final class EMFCompat {
    private static Method getVariables;
    private static boolean pauseAvailable;
    private static Entity pausedEntity;

    private EMFCompat() {
    }

    public static void initialize() {
        try {
            getVariables = Entity.class.getMethod("emf$getVariableMap");
        } catch (ReflectiveOperationException | LinkageError e) {
            unavailable(e);
        }
        try {
            Class<?> api = Class.forName("traben.entity_model_features.EMFAnimationApi");
            if ((int) api.getMethod("getApiVersion").invoke(null) < 9) return;
            Function<Object, Boolean> pause = entity -> entity != null && entity == pausedEntity;
            pauseAvailable = Boolean.TRUE.equals(api.getMethod("registerPauseCondition", Function.class).invoke(null, pause));
        } catch (ReflectiveOperationException | LinkageError e) {
            RealCamera.LOGGER.warn("Unable to pause Entity Model Features", e);
        }
    }

    private static void unavailable(Throwable cause) {
        getVariables = null;
        RealCamera.LOGGER.warn("Unable to preserve Entity Model Features animation variables", cause);
    }

    @SuppressWarnings("unchecked")
    public static Snapshot preserve(Entity entity) {
        if (entity == null || getVariables == null) return Snapshot.NONE;
        try {
            Object variables = getVariables.invoke(entity);
            if (variables instanceof Map<?, ?> map) return Snapshot.capture((Map<String, Float>) map);
        } catch (ReflectiveOperationException | LinkageError e) {
            unavailable(e);
        }
        return Snapshot.NONE;
    }

    public static Snapshot preservePreview(Entity entity) {
        return pause(entity, preserve(entity));
    }

    public static Snapshot pauseSubmission(Entity entity) {
        return pauseAvailable ? pause(entity, Snapshot.NONE) : preserve(entity);
    }

    private static Snapshot pause(Entity entity, Snapshot snapshot) {
        if (!pauseAvailable || entity == null) return snapshot;
        if (snapshot == Snapshot.NONE) snapshot = Snapshot.acquire();
        snapshot.paused = true;
        snapshot.previousEntity = pausedEntity;
        pausedEntity = entity;
        return snapshot;
    }

    public static final class Snapshot implements AutoCloseable {
        private static final Snapshot NONE = new Snapshot();
        private static final ThreadLocal<Snapshot> SCRATCH = ThreadLocal.withInitial(Snapshot::new);
        private Map<String, Float> live;
        private Map<String, Float> saved;
        private Snapshot nested;
        private boolean paused;
        private Entity previousEntity;

        private Snapshot() {
        }

        private static Snapshot acquire() {
            Snapshot snapshot = SCRATCH.get();
            // A nested preview must not overwrite the outer capture.
            while (snapshot.live != null || snapshot.paused) {
                if (snapshot.nested == null) snapshot.nested = new Snapshot();
                snapshot = snapshot.nested;
            }
            return snapshot;
        }

        static Snapshot capture(Map<String, Float> variables) {
            Snapshot snapshot = acquire();
            // Most players without an animation pack have no variables. Avoid building
            // or iterating a second map, but still roll back any first-frame writes.
            if (!variables.isEmpty()) {
                boolean primitive = variables instanceof Object2FloatMap<?>;
                if (snapshot.saved == null || primitive != (snapshot.saved instanceof Object2FloatMap<?>)) {
                    snapshot.saved = primitive
                            ? new Object2FloatOpenHashMap<>() : new Object2ObjectOpenHashMap<>();
                }
                snapshot.saved.putAll(variables);
            }
            snapshot.live = variables;
            return snapshot;
        }

        @Override
        public void close() {
            if (this == NONE) return;
            try {
                if (live == null) return;
                if (saved == null || saved.isEmpty()) {
                    if (!live.isEmpty()) live.clear();
                    return;
                }
                // Keep the original map and its entries. A clear and reinsert would
                // allocate hundreds of HashMap nodes on every frame with some packs.
                // The regular entry iterator allocates an object for every variable.
                if (saved instanceof Object2ObjectOpenHashMap<String, Float> boxed) {
                    boxed.object2ObjectEntrySet().fastForEach(entry -> live.put(entry.getKey(), entry.getValue()));
                } else {
                    live.putAll(saved);
                }
                if (live.size() != saved.size()) live.keySet().retainAll(saved.keySet());
            } finally {
                if (paused) {
                    pausedEntity = previousEntity;
                    previousEntity = null;
                    paused = false;
                }
                live = null;
                if (saved != null) saved.clear();
            }
        }
    }
}
