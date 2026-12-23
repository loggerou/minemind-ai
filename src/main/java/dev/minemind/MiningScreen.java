package dev.minemind;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public class MiningScreen extends Screen {
    private final MiningController bot = MiningController.INSTANCE;

    public MiningScreen() { super(Component.literal("MineMind AI")); }

    private static Component t(String key, Object... args) { return Component.translatable("minemind.gui." + key, args); }

    private void button(int x, int y, int w, Component label, Runnable action) {
        addRenderableWidget(Button.builder(label, b -> action.run()).bounds(x, y, w, 20).build());
    }

    /** A setting change is saved and the screen rebuilt so labels stay current. */
    private void change(Runnable r) {
        r.run();
        MiningConfig.save();
        rebuildWidgets();
    }

    private void stepper(int x, int y, String key, IntSupplier get, IntConsumer set, int min, int max, int step) {
        button(x, y, 20, Component.literal("-"), () -> change(() -> set.accept(Math.max(min, get.getAsInt() - step))));
        button(x + 22, y, 106, t(key, get.getAsInt()), () -> {});
        button(x + 130, y, 20, Component.literal("+"), () -> change(() -> set.accept(Math.min(max, get.getAsInt() + step))));
    }

    @Override
    protected void init() {
        MiningConfig c = MiningConfig.get();
        int l = width / 2 - 154, r = width / 2 + 4, y = 34;

        button(l, y, 74, t("start"), () -> { bot.start(); onClose(); });
        button(l + 77, y, 74, t("pause"), () -> { bot.togglePause(); onClose(); });
        button(l + 154, y, 74, t("stop"), () -> change(() -> bot.stop("user")));
        button(l + 231, y, 77, t("blocks"), () -> minecraft.gui.setScreen(new BlockSelectScreen(this)));

        y += 24;
        button(l, y, 150, t("mode." + c.mode.name().toLowerCase()), () -> change(() ->
                c.mode = MiningConfig.Mode.values()[(c.mode.ordinal() + 1) % 2]));
        button(r, y, 150, t(c.priorityMining ? "priority" : "nearest"), () -> change(() -> c.priorityMining ^= true));
        y += 22;
        button(l, y, 150, t("combat." + c.combat.name().toLowerCase()), () -> change(() ->
                c.combat = MiningConfig.CombatMode.values()[(c.combat.ordinal() + 1) % 3]));
        button(r, y, 150, t("exposed", t(c.exposedOnly ? "on" : "off")), () -> change(() -> c.exposedOnly ^= true));
        y += 22;
        stepper(l, y, "health", () -> c.minHealth, v -> c.minHealth = v, 4, 18, 1);
        stepper(r, y, "hunger", () -> c.eatBelow, v -> c.eatBelow = v, 2, 17, 1);
        y += 22;
        stepper(l, y, "durability", () -> c.minDurability, v -> c.minDurability = v, 2, 200, 2);
        stepper(r, y, "durability_pct", () -> c.minDurabilityPercent, v -> c.minDurabilityPercent = v, 0, 50, 5);
        y += 22;
        stepper(l, y, "radius", () -> c.radius, v -> c.radius = v, 8, 48, 4);
        stepper(r, y, "depth", () -> c.verticalRadius, v -> c.verticalRadius = v, 4, 32, 4);
        y += 22;
        button(l, y, 74, t("sound", t(c.sounds ? "on" : "off")), () -> change(() -> c.sounds ^= true));
        button(l + 77, y, 74, t("set_home"), () -> bot.home = minecraft.player.blockPosition());
        button(r, y, 74, t("reset"), () -> change(MiningConfig::reset));
        button(r + 77, y, 73, t("close"), this::onClose);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int l = width / 2 - 164;
        g.fill(l, 8, l + 328, 228, 0xE0101416);
        g.fill(l, 8, l + 328, 10, 0xFF1FD1B2);
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.centeredText(font, title, width / 2, 14, 0xFF1FD1B2);
        g.centeredText(font, Component.translatable("minemind.state." + bot.state.name().toLowerCase()), width / 2, 24, 0xFFFFFFFF);
        Stats s = Stats.get();
        g.centeredText(font, t("stats", s.activeTicks / 1200, s.blocks, s.ores, s.diamonds), width / 2, 192, 0xFFB8C4C2);
        g.centeredText(font, t("stats2", s.itemsCollected, s.toolSwitches, s.attacks), width / 2, 203, 0xFFB8C4C2);
        if (minecraft.player != null) {
            g.centeredText(font, t("inventory", InventoryManager.freeSlots(), InventoryManager.foodCount()), width / 2, 214, 0xFFB8C4C2);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
