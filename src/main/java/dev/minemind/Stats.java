package dev.minemind;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;

public class Stats {
    public long activeTicks;
    public int blocks, ores, diamonds, attacks, itemsCollected, toolSwitches;
    public String lastStopReason = "";

    private static final Gson GSON = new Gson();
    private static Stats instance = new Stats();

    public static Stats get() { return instance; }

    private static Path file(String n) { return FabricLoader.getInstance().getConfigDir().resolve(n); }

    public static void load() {
        try {
            if (Files.exists(file("minemind-stats.json"))) {
                Stats s = GSON.fromJson(Files.readString(file("minemind-stats.json")), Stats.class);
                if (s != null) instance = s;
            }
        } catch (IOException | RuntimeException e) { MineMindClient.LOG.warn("Stats unreadable", e); }
    }

    public static void save() {
        try { Files.writeString(file("minemind-stats.json"), GSON.toJson(instance)); }
        catch (IOException e) { MineMindClient.LOG.warn("Stats not saved", e); }
    }

    public static void log(String line) {
        try {
            Files.writeString(file("minemind.log"), LocalDateTime.now() + " " + line + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) { MineMindClient.LOG.warn("Log not written", e); }
    }
}
