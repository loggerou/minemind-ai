package dev.minemind;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

public final class Notifier {
    private static String last = "";
    private static long lastAt;

    /** Same message is not repeated within 5 seconds. */
    public static void send(String key, Object... args) {
        long now = System.currentTimeMillis();
        if (key.equals(last) && now - lastAt < 5000) return;
        last = key;
        lastAt = now;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        Component msg = Component.literal("[MineMind] ").append(Component.translatable("minemind.msg." + key, args));
        player.sendSystemMessage(msg);
        if (MiningConfig.get().sounds) player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1f);
        Stats.log(msg.getString());
    }
}
