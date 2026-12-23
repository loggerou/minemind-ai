package dev.minemind;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;

public final class ToolManager {
    public enum Result { READY, WAIT, NONE }

    public static int remaining(ItemStack s) { return s.getMaxDamage() - s.getDamageValue(); }

    /** A damageable item at or below the reserve is never used, so the bot cannot break it. */
    public static boolean usable(ItemStack s) {
        MiningConfig c = MiningConfig.get();
        if (c.forbiddenTools.contains(InventoryManager.id(s))) return false;
        if (!s.isDamageableItem()) return true;
        int reserve = Math.max(Math.max(2, c.minDurability), s.getMaxDamage() * c.minDurabilityPercent / 100);
        return remaining(s) > reserve;
    }

    private static float speed(ItemStack s, BlockState state) {
        float v = s.getDestroySpeed(state);
        if (v <= 1) return v;
        for (var e : s.getEnchantments().entrySet()) {
            if (e.getKey().is(Enchantments.EFFICIENCY)) v += e.getIntValue() * e.getIntValue() + 1;
        }
        return v;
    }

    public static Result select(BlockState state) {
        var inv = Minecraft.getInstance().player.getInventory();
        boolean needsTool = state.requiresCorrectToolForDrops();
        int best = -1;
        float bestScore = -1;
        for (int i = 0; i < InventoryManager.MAIN; i++) {
            ItemStack s = inv.getItem(i);
            if (!usable(s) || (needsTool && !s.isCorrectToolForDrops(state))) continue;
            // Prefer speed; on a tie prefer items that do not wear out, then the current slot.
            float score = speed(s, state) * 10 + (s.isDamageableItem() ? 0 : 1) + (i == inv.getSelectedSlot() ? 0.5f : 0);
            if (score > bestScore) { bestScore = score; best = i; }
        }
        if (best < 0) return Result.NONE;
        if (best != inv.getSelectedSlot()) Stats.get().toolSwitches++;
        return InventoryManager.hold(best, 8) ? Result.READY : Result.WAIT;
    }

    /** Sword, then axe, then anything that will not wear out. */
    public static boolean selectWeapon() {
        var inv = Minecraft.getInstance().player.getInventory();
        for (String suffix : new String[]{"_sword", "_axe", ""}) {
            for (int i = 0; i < InventoryManager.MAIN; i++) {
                ItemStack s = inv.getItem(i);
                boolean match = suffix.isEmpty() ? !s.isDamageableItem()
                        : InventoryManager.id(s).endsWith(suffix) && usable(s);
                if (match) return InventoryManager.hold(i, 0);
            }
        }
        return false;
    }
}
