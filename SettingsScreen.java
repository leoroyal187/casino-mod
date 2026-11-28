package de.casinomod;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.function.Supplier;

public class SettingsScreen extends Screen {
    private static final int PW = 270, PH = 214;
    private final Screen parent;
    private int px, py, y;

    public SettingsScreen(Screen parent) { super(Text.literal("Einstellungen")); this.parent = parent; }

    @Override public boolean shouldPause() { return false; }
    @Override public void renderBackground(DrawContext c, int mx, int my, float delta) {}
    @Override public void close() { client.setScreen(parent); }

    private void row(Supplier<String> label, Runnable cycle) {
        addDrawableChild(Ui.button(px + 20, y, 230, 16, label, () -> Ui.PURPLE, () -> {
            cycle.run();
            Casino.I.d.save();
            Casino.I.modCount++;
        }));
        y += 19;
    }

    private String pickLabel(String prefix, Game g) {
        String[] o = Casino.I.options(g);
        return prefix + ": " + o[Casino.I.d.pick(g) % o.length];
    }

    private void cyclePick(Game g) {
        Data d = Casino.I.d;
        d.picks.put(g.name(), (d.pick(g) + 1) % Casino.I.options(g).length);
    }

    @Override
    protected void init() {
        Data d = Casino.I.d;
        px = (width - PW) / 2;
        py = (height - PH) / 2;
        y = py + 26;

        row(() -> "Modus: " + switch (d.mode) {
                case "MANUAL" -> "Manuell";
                case "AUTO" -> "Auto (Standardspiel)";
                default -> "PM-Automatik";
            },
            () -> d.mode = switch (d.mode) { case "MANUAL" -> "AUTO"; case "AUTO" -> "PM"; default -> "MANUAL"; });

        row(() -> "Einzahlungen annehmen: " + (d.accepting ? "AN" : "AUS"), () -> d.accepting = !d.accepting);
        row(() -> "Gleichstand: " + (d.tieLose ? "Spieler verliert" : "Einsatz zurück"), () -> d.tieLose = !d.tieLose);
        row(() -> "Einzahlung läuft ab nach: " + (d.expireMinutes <= 0 ? "nie" : d.expireMinutes + " min"), () -> {
            int[] v = {5, 10, 30, 60, 0};
            int i = 0;
            for (int k = 0; k < v.length; k++) if (v[k] == d.expireMinutes) i = k;
            d.expireMinutes = v[(i + 1) % v.length];
        });
        row(() -> "50/50 Modus: " + (d.fiftyMode == 0 ? "Farbe (Rot/Schwarz)" : "Münze (Kopf/Zahl)"), () -> {
            d.fiftyMode = 1 - d.fiftyMode;
            d.picks.put(Game.FIFTY.name(), 0);
        });
        row(() -> pickLabel("Voreinst. 50/50", Game.FIFTY), () -> cyclePick(Game.FIFTY));
        row(() -> pickLabel("Voreinst. Roulette", Game.ROULETTE), () -> cyclePick(Game.ROULETTE));
        row(() -> pickLabel("Voreinst. Paper", Game.PAPER), () -> cyclePick(Game.PAPER));

        addDrawableChild(Ui.button(px + 20, y + 4, 230, 16, () -> "Zurück", () -> Ui.RED_BTN, this::close));
    }

    @Override
    public void render(DrawContext g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xAA000000);
        Ui.round(g, px - 1, py - 1, PW + 2, PH + 2, Ui.BORDER);
        Ui.round(g, px, py, PW, PH, Ui.PANEL);
        Ui.textCenter(g, "Einstellungen", px + PW / 2, py + 10, Ui.GOLD);
        super.render(g, mx, my, delta);
    }
}
