package net.fataled.wynnstacks.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fataled.wynnstacks.client.config.screen.HudConfigScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class KeybindManager {

    private static final KeyMapping.Category HUD_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("wynnstacks", "hud"));

    private static KeyMapping openHudConfig;

    public static void register() {
        openHudConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.wynnstacks.open_config",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_H,
                HUD_CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openHudConfig.consumeClick()) {
                client.gui.setScreen(new HudConfigScreen(client.gui.screen()));
            }
        });
    }
}
