package dev.minemind;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MiningConfig {
    public enum Mode { ORE_HUNT, STRIP }
    public enum CombatMode { DEFENSIVE, AGGRESSIVE, AVOID }

    /** Block registry id -> priority (1..10). */
    public Map<String, Integer> targets = new LinkedHashMap<>();
    public Mode mode = Mode.ORE_HUNT;
    public boolean priorityMining = true;
    public boolean exposedOnly = false;
    public CombatMode combat = CombatMode.DEFENSIVE;
    public int radius = 24;
    public int verticalRadius = 12;
    public int scanPerTick = 4000;
    public int pathNodesPerTick = 250;
    public int pathMaxNodes = 6000;
    public int minHealth = 10;
    public int eatBelow = 14;
    public int foodReserve = 0;
    public int minDurability = 10;
    public int minDurabilityPercent = 10;
    public List<String> forbiddenFood = new ArrayList<>(List.of("minecraft:rotten_flesh", "minecraft:spider_eye",
            "minecraft:poisonous_potato", "minecraft:pufferfish", "minecraft:chicken", "minecraft:suspicious_stew",
            "minecraft:chorus_fruit", "minecraft:enchanted_golden_apple"));
    public List<String> forbiddenTools = new ArrayList<>();
    /** Only these items may ever be thrown away. Empty by default. */
    public List<String> discardItems = new ArrayList<>();
    public boolean sounds = true;
    public boolean hud = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static MiningConfig instance = defaults();

    public static MiningConfig get() { return instance; }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("minemind.json"); }

    private static MiningConfig defaults() {
        MiningConfig c = new MiningConfig();
        for (String p : new String[]{"", "deepslate_"}) {
            c.targets.put("minecraft:" + p + "diamond_ore", 10);
            c.targets.put("minecraft:" + p + "iron_ore", 7);
            c.targets.put("minecraft:" + p + "gold_ore", 5);
            c.targets.put("minecraft:" + p + "coal_ore", 4);
        }
        return c;
    }

    public static void load() {
        try {
            if (Files.exists(file())) {
                MiningConfig c = GSON.fromJson(Files.readString(file()), MiningConfig.class);
                if (c != null) instance = c;
            }
        } catch (IOException | RuntimeException e) {
            MineMindClient.LOG.warn("Config unreadable, using defaults", e);
        }
    }

    public static void save() {
        try { Files.writeString(file(), GSON.toJson(instance)); }
        catch (IOException e) { MineMindClient.LOG.warn("Config not saved", e); }
    }

    public static void reset() { instance = defaults(); save(); }
}
