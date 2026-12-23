package dev.minemind;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

public final class InventoryManager {
    public static final int MAIN = 36;

    private static Inventory inv() { return Minecraft.getInstance().player.getInventory(); }

    public static String id(ItemStack s) { return BuiltInRegistries.ITEM.getKey(s.getItem()).toString(); }

    private static void click(int menuSlot, int button, ContainerInput type) {
        var mc = Minecraft.getInstance();
        if (mc.player.containerMenu != mc.player.inventoryMenu) return;
        mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, menuSlot, button, type, mc.player);
    }

    /** Selects an inventory slot, swapping it into the hotbar first if needed. False = wait a tick. */
    public static boolean hold(int slot, int hotbarForSwap) {
        if (slot < 9) { inv().setSelectedSlot(slot); return true; }
        click(slot, hotbarForSwap, ContainerInput.SWAP);
        inv().setSelectedSlot(hotbarForSwap);
        return false;
    }

    public static int freeSlots() {
        int n = 0;
        for (int i = 0; i < MAIN; i++) if (inv().getItem(i).isEmpty()) n++;
        return n;
    }

    public static int totalItems() {
        int n = 0;
        for (int i = 0; i < MAIN; i++) n += inv().getItem(i).getCount();
        return n;
    }

    public static int foodCount() {
        int n = 0;
        for (int i = 0; i < MAIN; i++) if (inv().getItem(i).has(DataComponents.FOOD)) n += inv().getItem(i).getCount();
        return n;
    }

    /** Throws away one stack from the user's discard list. */
    public static boolean dropJunk() {
        for (int i = 0; i < MAIN; i++) {
            ItemStack s = inv().getItem(i);
            if (s.isEmpty() || s.isDamageableItem() || s.has(DataComponents.FOOD)) continue;
            if (MiningConfig.get().discardItems.contains(id(s))) {
                click(i < 9 ? 36 + i : i, 1, ContainerInput.THROW);
                return true;
            }
        }
        return false;
    }

    /** Best allowed food slot, or -1. Golden apples only in an emergency. */
    public static int foodSlot(boolean emergency) {
        MiningConfig c = MiningConfig.get();
        if (foodCount() <= c.foodReserve && !emergency) return -1;
        int best = -1, score = -1;
        for (int i = 0; i < MAIN; i++) {
            ItemStack s = inv().getItem(i);
            var food = s.get(DataComponents.FOOD);
            if (food == null || c.forbiddenFood.contains(id(s))) continue;
            boolean golden = id(s).equals("minecraft:golden_apple");
            if (golden && !emergency) continue;
            int value = golden ? 100 : food.nutrition();
            if (value > score) { score = value; best = i; }
        }
        return best;
    }
}
