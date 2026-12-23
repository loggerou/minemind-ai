package dev.minemind;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

/** All registered blocks, including modded ones, searchable by name or registry id. */
public class BlockSelectScreen extends Screen {
    private static final String[] CATEGORIES = {"all", "ores", "stone", "other", "selected"};
    private static final int ROWS = 6;
    private final Screen parent;
    private final List<Button> rows = new ArrayList<>();
    private List<String[]> shown = List.of(); // {id, name}
    private String query = "";
    private int category, page;

    public BlockSelectScreen(Screen parent) {
        super(Component.translatable("minemind.gui.blocks"));
        this.parent = parent;
    }

    private static boolean inCategory(String id, int cat) {
        boolean ore = id.endsWith("_ore") || id.endsWith(":ancient_debris");
        boolean stone = id.matches("minecraft:(cobblestone|stone|deepslate|cobbled_deepslate|granite|diorite|andesite|tuff|calcite|dripstone_block)");
        return switch (cat) {
            case 1 -> ore;
            case 2 -> stone;
            case 3 -> !ore && !stone;
            case 4 -> MiningConfig.get().targets.containsKey(id);
            default -> true;
        };
    }

    private void refilter() {
        String q = query.toLowerCase();
        List<String[]> out = new ArrayList<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            String id = BuiltInRegistries.BLOCK.getKey(b).toString();
            String name = b.getName().getString();
            if (inCategory(id, category) && (id.contains(q) || name.toLowerCase().contains(q))) out.add(new String[]{id, name});
        }
        shown = out;
        page = Math.max(0, Math.min(page, (shown.size() - 1) / ROWS));
    }

    private Button button(int x, int y, int w, Component label, Runnable action) {
        return addRenderableWidget(Button.builder(label, b -> action.run()).bounds(x, y, w, 20).build());
    }

    private void change(Runnable r) {
        r.run();
        MiningConfig.save();
        rebuildWidgets();
    }

    @Override
    protected void init() {
        refilter();
        var targets = MiningConfig.get().targets;
        int l = width / 2 - 154;
        EditBox box = new EditBox(font, l, 24, 308, 18, Component.translatable("minemind.gui.search"));
        box.setValue(query);
        box.setResponder(s -> {
            if (s.equals(query)) return;
            query = s;
            page = 0;
            refilter();
            updateRows();
        });
        addRenderableWidget(box);
        setInitialFocus(box);
        for (int i = 0; i < CATEGORIES.length; i++) {
            int cat = i;
            button(l + i * 62, 45, 60, Component.translatable("minemind.gui.cat." + CATEGORIES[i]),
                    () -> { category = cat; page = 0; rebuildWidgets(); }).active = category != i;
        }
        rows.clear();
        for (int i = 0; i < ROWS; i++) {
            int row = i, y = 68 + i * 21;
            rows.add(button(l, y, 264, Component.empty(), () -> withRow(row, id -> {
                if (targets.remove(id) == null) targets.put(id, 5);
            })));
            rows.add(button(l + 266, y, 20, Component.literal("-"), () -> withRow(row, id ->
                    targets.computeIfPresent(id, (k, v) -> Math.max(1, v - 1)))));
            rows.add(button(l + 288, y, 20, Component.literal("+"), () -> withRow(row, id ->
                    targets.computeIfPresent(id, (k, v) -> Math.min(10, v + 1)))));
        }
        int y = 198;
        button(l, y, 20, Component.literal("<"), () -> { page = Math.max(0, page - 1); updateRows(); });
        button(l + 22, y, 20, Component.literal(">"), () -> { page = Math.min(page + 1, Math.max(0, (shown.size() - 1) / ROWS)); updateRows(); });
        button(l + 46, y, 100, Component.translatable("minemind.gui.select_all"),
                () -> change(() -> shown.forEach(e -> targets.putIfAbsent(e[0], 5))));
        button(l + 148, y, 100, Component.translatable("minemind.gui.clear"),
                () -> change(() -> shown.forEach(e -> targets.remove(e[0]))));
        button(l + 250, y, 58, Component.translatable("minemind.gui.close"), this::onClose);
        updateRows();
    }

    private void withRow(int row, java.util.function.Consumer<String> action) {
        int i = page * ROWS + row;
        if (i >= shown.size()) return;
        action.accept(shown.get(i)[0]);
        MiningConfig.save();
        updateRows();
    }

    private void updateRows() {
        for (int row = 0; row < ROWS; row++) {
            int i = page * ROWS + row;
            boolean has = i < shown.size();
            for (int k = 0; k < 3; k++) rows.get(row * 3 + k).visible = has;
            if (!has) continue;
            Integer pr = MiningConfig.get().targets.get(shown.get(i)[0]);
            rows.get(row * 3).setMessage(Component.literal((pr == null ? "[ ] " : "[x] " + pr + "  ") + shown.get(i)[1]));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(width / 2 - 164, 6, width / 2 + 164, 224, 0xE0101416);
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.centeredText(font, title, width / 2, 11, 0xFF1FD1B2);
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
