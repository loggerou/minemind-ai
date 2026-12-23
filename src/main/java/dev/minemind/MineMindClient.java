package dev.minemind;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MineMindClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("MineMind");

    @Override
    public void onInitializeClient() {
        MiningConfig.load();
        Stats.load();
        MiningController bot = MiningController.INSTANCE;

        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("minemind", "main"));
        KeyMapping toggle = key("toggle", InputConstants.KEY_K, cat);
        KeyMapping pause = key("pause", InputConstants.KEY_J, cat);
        KeyMapping menu = key("menu", InputConstants.KEY_N, cat);
        KeyMapping panic = key("panic", InputConstants.KEY_Y, cat);
        KeyMapping hud = key("hud", InputConstants.KEY_H, cat);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (panic.consumeClick()) bot.emergencyStop();
            while (toggle.consumeClick()) { if (bot.isRunning()) bot.stop("user"); else bot.start(); }
            while (pause.consumeClick()) bot.togglePause();
            while (menu.consumeClick()) mc.gui.setScreen(new MiningScreen());
            while (hud.consumeClick()) { MiningConfig.get().hud ^= true; MiningConfig.save(); }
            bot.tick();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("minemind", "status"), MiningHud::extract);
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category cat) {
        return KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.minemind." + name, InputConstants.Type.KEYBOARD, code, cat));
    }
}
