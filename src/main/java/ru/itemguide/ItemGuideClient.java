package ru.itemguide;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * Клиентская точка входа мода ItemGuide.
 * Клавиши: F8 — справочник предметов, F9 — подробнее о текущем шаге помощника,
 * F7 — помощник новичка, F6 — островок с информацией.
 */
public class ItemGuideClient implements ClientModInitializer {
    public static final String MOD_ID = "itemguide";

    private static KeyBinding openGuideKey;
    private static KeyBinding toggleGuideKey;
    private static KeyBinding toggleHudKey;
    private static KeyBinding detailsKey;

    @Override
    public void onInitializeClient() {
        openGuideKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.itemguide.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F8,
                "category.itemguide"
        ));
        toggleGuideKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.itemguide.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F7,
                "category.itemguide"
        ));
        toggleHudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.itemguide.toggle_hud",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F6,
                "category.itemguide"
        ));
        detailsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.itemguide.details",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F9,
                "category.itemguide"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openGuideKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new ItemGuideScreen());
                }
            }
            while (detailsKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new GuideDetailScreen());
                }
            }
            while (toggleGuideKey.wasPressed()) {
                if (client.player != null) {
                    BeginnerGuide.toggle(client);
                }
            }
            while (toggleHudKey.wasPressed()) {
                if (client.player != null) {
                    StatusHud.toggle(client);
                }
            }
            BeginnerGuide.tick(client);
        });

        HudRenderCallback.EVENT.register((context, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            StatusHud.render(context, client);
            BeginnerGuide.renderHud(context, client);
        });
    }

    /** Название клавиши-переключателя на языке игры (например, «F7»). */
    public static String toggleKeyName() {
        return toggleGuideKey == null ? "F7" : toggleGuideKey.getBoundKeyLocalizedText().getString();
    }

    /** Название клавиши «Подробнее» на языке игры (например, «F9»). */
    public static String detailsKeyName() {
        return detailsKey == null ? "F9" : detailsKey.getBoundKeyLocalizedText().getString();
    }
}
