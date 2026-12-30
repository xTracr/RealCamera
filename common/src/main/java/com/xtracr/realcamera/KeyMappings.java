package com.xtracr.realcamera;

import com.mojang.blaze3d.platform.InputConstants;
import com.xtracr.realcamera.config.ConfigFile;
import com.xtracr.realcamera.gui.ModelViewScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

public final class KeyMappings {
    public static final KeyMapping.Category GENERAL = new KeyMapping.Category(Identifier.fromNamespaceAndPath(RealCamera.FULL_ID, "general"));
    public static final KeyMapping MODEL_VIEW_SCREEN;
    private static final Map<KeyMapping, Consumer<Minecraft>> KEY_MAPPINGS = new HashMap<>();

    static {
        MODEL_VIEW_SCREEN = createKeyMapping("modelViewScreen", client -> client.setScreen(new ModelViewScreen()));
        createKeyMapping("togglePerspective", InputConstants.KEY_F6, ignored -> {
            boolean enabled = ConfigFile.config().enabled;
            ConfigFile.load();
            ConfigFile.config().enabled = !enabled;
            RealCameraCore.reset();
        });
        createKeyMapping("toggleAdjustMode", ignored -> ConfigFile.config().cycleAdjustMode());
        createKeyMapping("toggleCameraMode", ignored -> ConfigFile.config().isClassic = !ConfigFile.config().isClassic);
        createKeyMapping("adjustUP", ignored -> ConfigFile.config().adjustOffsetY(1, RealCameraCore.currentOffsets()));
        createKeyMapping("adjustDOWN", ignored -> ConfigFile.config().adjustOffsetY(-1, RealCameraCore.currentOffsets()));
        createKeyMapping("adjustLEFT", ignored -> ConfigFile.config().adjustOffsetZ(1, RealCameraCore.currentOffsets()));
        createKeyMapping("adjustRIGHT", ignored -> ConfigFile.config().adjustOffsetZ(-1, RealCameraCore.currentOffsets()));
        createKeyMapping("adjustFRONT", ignored -> ConfigFile.config().adjustOffsetX(1, RealCameraCore.currentOffsets()));
        createKeyMapping("adjustBACK", ignored -> ConfigFile.config().adjustOffsetX(-1, RealCameraCore.currentOffsets()));
        createKeyMapping("activeConfigIndexNEXT", ignored -> ConfigFile.config().binding.activeConfigIndex += 1);
        createKeyMapping("activeConfigIndexPREV", ignored -> ConfigFile.config().binding.activeConfigIndex -= 1);
        createKeyMapping("activeConfigIndexRESET", ignored -> ConfigFile.config().binding.activeConfigIndex = 0);
    }

    private static KeyMapping createKeyMapping(String id, Consumer<Minecraft> whenPressed) {
        return createKeyMapping(id, -1, whenPressed);
    }

    private static KeyMapping createKeyMapping(String id, int code, Consumer<Minecraft> whenPressed) {
        KeyMapping keyMapping = new KeyMapping("key." + RealCamera.FULL_ID + "." + id, code, GENERAL);
        KEY_MAPPINGS.put(keyMapping, whenPressed);
        return keyMapping;
    }

    public static void register(Consumer<KeyMapping> registerer) {
        KEY_MAPPINGS.keySet().forEach(registerer);
    }

    public static void handle(Minecraft client) {
        if (client.player == null) return;
        boolean anyPressed = false;
        for (var entry : KEY_MAPPINGS.entrySet()) {
            KeyMapping keyMapping = entry.getKey();
            Consumer<Minecraft> whenPressed = entry.getValue();
            while (keyMapping.consumeClick()) {
                whenPressed.accept(client);
                anyPressed = true;
            }
        }
        if (anyPressed) ConfigFile.save();
    }
}
