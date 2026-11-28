package de.casinomod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Einstellungen + Statistik, gespeichert in config/casino-mod.json */
public class Data {
    public long min = 1, max = 1_000_000_000L;
    public String game = "BLACKJACK";   // Standardspiel (Auto-Modus) / zuletzt gewähltes Spiel
    public String mode = "PM";          // MANUAL | AUTO | PM
    public boolean accepting = true;    // Einzahlungen annehmen
    public boolean tieLose = true;      // Gleichstand: Spieler verliert (sonst Einsatz zurück)
    public int expireMinutes = 10;      // 0 = nie
    public int fiftyMode = 0;           // 0 = Farbe (Rot/Schwarz), 1 = Münze (Kopf/Zahl)
    public Map<String, Integer> picks = new HashMap<>(); // Voreinstellungen für Manuell/Auto
    public Map<String, Stats> stats = new HashMap<>();

    public static class Stats {
        public long wagered, profit;           // profit aus Sicht des Hosts
        public int hostWins, playerWins, pushes;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("casino-mod.json"); }

    public static Data load() {
        try {
            if (Files.exists(file())) {
                Data d = GSON.fromJson(Files.readString(file()), Data.class);
                if (d != null) {
                    if (d.picks == null) d.picks = new HashMap<>();
                    if (d.stats == null) d.stats = new HashMap<>();
                    if (d.mode == null) d.mode = "PM";
                    return d;
                }
            }
        } catch (Exception ignored) {}
        return new Data();
    }

    public void save() {
        try { Files.writeString(file(), GSON.toJson(this)); } catch (Exception ignored) {}
    }

    public Stats stats(Game g) { return stats.computeIfAbsent(g.name(), k -> new Stats()); }
    public int pick(Game g) { return picks.getOrDefault(g.name(), 0); }
    public Game current() {
        try { return Game.valueOf(game); } catch (Exception e) { return Game.BLACKJACK; }
    }
}
