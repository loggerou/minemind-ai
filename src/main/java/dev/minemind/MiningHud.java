package dev.minemind;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class MiningHud {
    public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (!MiningConfig.get().hud || mc.player == null) return;
        var bot = MiningController.INSTANCE;
        ItemStack held = mc.player.getMainHandItem();
        String target = bot.target == null || mc.level == null ? "-"
                : mc.level.getBlockState(bot.target).getBlock().getName().getString();
        Component[] lines = {
                Component.literal("MineMind AI: " + (bot.isRunning() ? "ON" : "OFF")),
                Component.translatable("minemind.state." + bot.state.name().toLowerCase()),
                Component.translatable("minemind.hud.target", target),
                Component.translatable("minemind.hud.vitals", (int) mc.player.getHealth(), mc.player.getFoodData().getFoodLevel()),
                Component.translatable("minemind.hud.tool", held.isDamageableItem() ? ToolManager.remaining(held) + "/" + held.getMaxDamage() : "-"),
                Component.translatable("minemind.hud.count", Stats.get().blocks, Stats.get().itemsCollected)
        };
        g.fill(4, 4, 150, 10 + lines.length * 10, 0xB0101416);
        g.fill(4, 4, 6, 10 + lines.length * 10, 0xFF1FD1B2);
        for (int i = 0; i < lines.length; i++) {
            g.text(mc.font, lines[i], 10, 8 + i * 10, i == 0 ? 0xFF1FD1B2 : 0xFFFFFFFF);
        }
    }
}
