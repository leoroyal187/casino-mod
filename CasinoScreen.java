package de.casinomod;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Locale;

/** Hauptmenü im dunklen Lila-Design. */
public class CasinoScreen extends Screen {
    private static final int PW = 392, PH = 238, ROWS = 4;
    private static final Game[] GRID = {Game.BLACKJACK, Game.ROULETTE, Game.PAPER, Game.FIFTY, Game.DICE};

    private int px, py, page = 0, seen = -1;
    private int tab = 0; // 0 = Historie, 1 = Statistik, 2 = Pay

    public CasinoScreen() { super(Text.literal("Casino")); }

    @Override public boolean shouldPause() { return false; }
    @Override public void renderBackground(DrawContext c, int mx, int my, float delta) { /* eigener Hintergrund */ }
    @Override public void tick() { if (Casino.I.modCount != seen) clearAndInit(); }

    @Override
    protected void init() {
        Casino c = Casino.I;
        Data d = c.d;
        seen = c.modCount;
        px = (width - PW) / 2;
        py = (height - PH) / 2;
        if (c.payoutAlert) { tab = 2; c.payoutAlert = false; }

        // --- Kopfzeile ---
        addDrawableChild(Ui.pill(px + 110, py + 12, 70, 18, () -> "MIN " + Ui.money(d.min), Ui.PILL_G, Ui.GREEN,
            () -> client.setScreen(new AmountScreen(this, false))));
        addDrawableChild(Ui.pill(px + 186, py + 12, 70, 18, () -> "MAX " + Ui.money(d.max), Ui.PILL_R, Ui.RED,
            () -> client.setScreen(new AmountScreen(this, true))));
        addDrawableChild(Ui.button(px + PW - 98, py + 26, 88, 14, () -> "Einstellungen", () -> Ui.PURPLE,
            () -> client.setScreen(new SettingsScreen(this))));

        // --- Einzahlungen ---
        List<Casino.Deposit> list = c.deposits;
        int pages = Math.max(1, (list.size() + ROWS - 1) / ROWS);
        if (page >= pages) page = pages - 1;
        for (int i = 0; i < ROWS; i++) {
            int idx = page * ROWS + i;
            if (idx >= list.size()) break;
            Casino.Deposit dep = list.get(idx);
            addDrawableChild(new Ui.Cell(px + 10, py + 60 + i * 13, 226, 12, () -> dep.selected = !dep.selected,
                (g, cell, hover) -> {
                    int x = cell.getX(), y = cell.getY();
                    Ui.round(g, x, y, 226, 12, dep.selected ? 0xFF3A2A6A : (hover ? 0xFF2A1F4D : Ui.BOX));
                    Ui.text(g, dep.selected ? "[x]" : "[ ]", x + 3, y + 2, dep.selected ? Ui.GREEN : Ui.GRAY);
                    Ui.text(g, Ui.fit(dep.name, 80), x + 24, y + 2, Ui.WHITE);
                    Ui.text(g, Ui.money(dep.amount), x + 108, y + 2, Ui.GOLD);
                    String st; int col;
                    if (dep.expired()) { st = "abgelaufen"; col = Ui.RED; }
                    else if (dep.stage == 1) { st = "Aktion?"; col = Ui.ORANGE; }
                    else if (dep.stage == 2) { st = "laeuft"; col = Ui.BLUE; }
                    else { st = "PM".equals(d.mode) ? "Spiel?" : "bereit"; col = Ui.GREEN; }
                    Ui.textRight(g, st, x + 222, y + 2, col);
                }));
        }
        addDrawableChild(Ui.button(px + 10, py + 114, 20, 14, () -> "<", () -> Ui.PURPLE,
            () -> { if (page > 0) { page--; clearAndInit(); } }));
        int lastPage = pages - 1;
        addDrawableChild(Ui.button(px + 216, py + 114, 20, 14, () -> ">", () -> Ui.PURPLE,
            () -> { if (page < lastPage) { page++; clearAndInit(); } }));

        // --- Spiele ---
        for (int i = 0; i < GRID.length; i++) {
            Game g = GRID[i];
            int col = i % 3, row = i / 3;
            addDrawableChild(Ui.button(px + 10 + col * 78, py + 177 + row * 19, 70, 16, () -> g.shortLabel,
                () -> d.current() == g ? Ui.PURPLE_SEL : Ui.PURPLE,
                () -> { d.game = g.name(); d.save(); c.playSelected(g); }));
        }

        // --- Untere Leiste ---
        addDrawableChild(Ui.button(px + 10, py + 218, 100, 14, () -> "Auswahl löschen", () -> Ui.RED_BTN, c::deleteSelected));
        addDrawableChild(Ui.button(px + 114, py + 218, 100, 14, () -> "Reaktivieren ∞", () -> Ui.BLUE_BTN, c::reactivate));
        addDrawableChild(Ui.button(px + 218, py + 218, 100, 14, () -> "Abgelaufene löschen", () -> Ui.MAUVE, c::deleteExpired));
        addDrawableChild(Ui.button(px + PW - 70, py + 218, 60, 14, () -> "Schließen", () -> Ui.PURPLE, this::close));

        // --- Rechte Spalte: Tabs ---
        addDrawableChild(Ui.button(px + 248, py + 54, 46, 14, () -> "Historie",
            () -> tab == 0 ? Ui.PURPLE_SEL : Ui.MAUVE, () -> { tab = 0; clearAndInit(); }));
        addDrawableChild(Ui.button(px + 296, py + 54, 36, 14, () -> "Stats",
            () -> tab == 1 ? Ui.PURPLE_SEL : Ui.MAUVE, () -> { tab = 1; clearAndInit(); }));
        addDrawableChild(Ui.button(px + 334, py + 54, 44, 14, () -> "Pay (" + c.pendingPayouts() + ")",
            () -> tab == 2 ? Ui.PURPLE_SEL : (c.pendingPayouts() > 0 ? 0xFFC2402F : Ui.MAUVE),
            () -> { tab = 2; clearAndInit(); }));

        if (tab == 1) {
            addDrawableChild(Ui.button(px + 248, py + 194, 128, 14, () -> "Statistik zurücksetzen", () -> Ui.RED_BTN, c::resetStats));
        } else if (tab == 0) {
            addDrawableChild(Ui.button(px + 248, py + 106, 128, 12, () -> "Historie leeren", () -> Ui.MAUVE, c::clearHistory));
        } else {
            List<Casino.Payout> view = c.payoutView();
            int shown = Math.min(6, view.size());
            for (int i = 0; i < shown; i++) {
                Casino.Payout p = view.get(i);
                addDrawableChild(new Ui.Cell(px + 248, py + 88 + i * 16, 130, 14, () -> {
                    client.keyboard.setClipboard(Casino.payCommand(p));
                    p.copied = true;
                    c.status = "Kopiert: " + Casino.payCommand(p);
                    c.modCount++;
                }, (g, cell, hover) -> {
                    int x = cell.getX(), y = cell.getY();
                    int bg = p.copied ? 0xFF1F3B33 : (hover ? 0xFF8A3A4A : 0xFF6A2A38);
                    Ui.round(g, x, y, 130, 14, bg);
                    Ui.text(g, Ui.fit(p.name, 48), x + 4, y + 3, Ui.WHITE);
                    Ui.text(g, Ui.money(p.amount), x + 54, y + 3, p.refund ? Ui.BLUE : Ui.GOLD);
                    Ui.textRight(g, p.copied ? "OK" : "Copy", x + 126, y + 3, p.copied ? Ui.GREEN : Ui.YELLOW);
                }));
            }
            addDrawableChild(Ui.button(px + 248, py + 194, 128, 14, () -> "Erledigte löschen", () -> Ui.MAUVE, c::clearDonePayouts));
        }
    }

    private static String pct(long profit, long wagered) {
        if (wagered == 0) return "0.0%";
        return String.format(Locale.US, "%+.1f%%", profit * 100.0 / wagered);
    }

    @Override
    public void render(DrawContext g, int mx, int my, float delta) {
        Casino c = Casino.I;
        Data d = c.d;

        g.fill(0, 0, width, height, 0xAA000000);
        Ui.round(g, px - 1, py - 1, PW + 2, PH + 2, Ui.BORDER);
        Ui.round(g, px, py, PW, PH, Ui.PANEL);

        // Kopfzeile: links Titel, rechts IMMER Server + Ingame-Name
        Ui.text(g, Casino.serverTitle(), px + 10, py + 9, Ui.GRAY);
        Ui.text(g, "Host-Menü", px + 10, py + 21, Ui.GOLD);
        Ui.textRight(g, Ui.fit(Casino.serverAddress(), 120), px + PW - 10, py + 6, Ui.WHITE);
        Ui.textRight(g, Ui.fit(Casino.playerName(), 120), px + PW - 10, py + 16, Ui.GOLD);

        // Einzahlungen
        Ui.text(g, "EINZAHLUNGEN", px + 10, py + 49, Ui.GREEN);
        Ui.text(g, "· älteste zuerst", px + 82, py + 49, Ui.DIM);
        if (c.deposits.isEmpty()) Ui.text(g, "Noch keine Zahlung eingegangen.", px + 16, py + 63, Ui.GRAY);
        int pages = Math.max(1, (c.deposits.size() + ROWS - 1) / ROWS);
        Ui.textCenter(g, "Seite " + (page + 1) + " / " + pages + "  ·  " + c.deposits.size() + " Einzahlungen",
            px + 123, py + 117, Ui.WHITE);

        // Info-Box
        Ui.round(g, px + 10, py + 132, 226, 31, Ui.BOX_DARK);
        Ui.text(g, d.tieLose ? "Tie = Lose" : "Tie = Push", px + 15, py + 135, Ui.YELLOW);
        Ui.text(g, Ui.fit("PM-Automatik: " + ("PM".equals(d.mode) ? "AN" : "AUS") + " · Server: " + Casino.serverAddress(), 216),
            px + 15, py + 144, Ui.ORANGE);
        String hint = switch (d.mode) {
            case "PM" -> "Spieler: /msg Spiel, danach die Aktion";
            case "AUTO" -> "Auto: Standardspiel " + d.current().label;
            default -> "Manuell: Einzahlung markieren, Spiel klicken";
        };
        Ui.text(g, Ui.fit(hint + (d.accepting ? "" : " · Annahme AUS"), 216), px + 15, py + 153, Ui.BLUE);

        Ui.text(g, "SPIELE", px + 10, py + 167, Ui.GREEN);
        Ui.textRight(g, Ui.fit(c.status, 170), px + 236, py + 167, Ui.GRAY);

        // Rechte Spalte
        Ui.round(g, px + 244, py + 50, 138, 162, Ui.BOX_DARK);
        switch (tab) {
            case 1 -> renderStats(g, c);
            case 2 -> renderPayouts(g, c);
            default -> renderHistory(g, c);
        }

        // Footer-Schriftzug
        String credit = "* MADE BY LEOROYAL187 *";
        int cw = Ui.tr().getWidth(credit) + 16;
        int cx = px + PW / 2 - cw / 2, cy = py + PH - 5;
        Ui.round(g, cx - 1, cy - 1, cw + 2, 14, Ui.BORDER);
        Ui.round(g, cx, cy, cw, 12, Ui.PANEL);
        Ui.textCenter(g, credit, px + PW / 2, cy + 2, Ui.GOLD);

        super.render(g, mx, my, delta);
    }

    private void renderHistory(DrawContext g, Casino c) {
        int x = px + 248, r = px + 378;
        String bal = Ui.signed(c.sessionProfit) + "  (" + pct(c.sessionProfit, c.sessionWagered) + ")";
        Ui.text(g, bal, x, py + 74, Ui.profitColor(c.sessionProfit));
        Ui.text(g, "Host-Bilanz · Session", x, py + 85, Ui.GRAY);
        Ui.text(g, c.sessionGames + " Spiele", x, py + 95, Ui.GRAY);

        if (c.history.isEmpty()) {
            Ui.textCenter(g, "Noch keine Spiele.", px + 313, py + 150, Ui.DIM);
            return;
        }
        int y = py + 122;
        for (Casino.Hist h : c.history) {
            if (y > py + 202) break;
            long host = h.bet() - h.payout();
            String right = Ui.signed(host);
            Ui.textRight(g, right, r, y, Ui.profitColor(host));
            Ui.text(g, Ui.fit(h.name() + " " + h.game().shortLabel, 128 - Ui.tr().getWidth(right) - 4), x, y, Ui.WHITE);
            y += 10;
        }
    }

    private void renderPayouts(DrawContext g, Casino c) {
        int x = px + 248;
        Ui.text(g, "Klick = /pay kopieren", x, py + 74, Ui.GRAY);
        int total = c.payoutView().size();
        if (total == 0) Ui.textCenter(g, "Keine offenen Auszahlungen.", px + 313, py + 140, Ui.DIM);
        else if (total > 6) Ui.text(g, "+ " + (total - 6) + " weitere", x, py + 184, Ui.DIM);
    }

    private void renderStats(DrawContext g, Casino c) {
        int x = px + 248, r = px + 378, y = py + 74;
        long tw = 0, tp = 0; int th = 0, ts = 0;
        for (Game game : Game.values()) {
            Data.Stats s = c.d.stats(game);
            statRow(g, game.shortLabel, s.wagered, s.profit, s.hostWins, s.playerWins, x, r, y);
            tw += s.wagered; tp += s.profit; th += s.hostWins; ts += s.playerWins;
            y += 22;
        }
        g.fill(x, y - 3, r, y - 2, 0x40FFFFFF);
        statRow(g, "Gesamt", tw, tp, th, ts, x, r, y);
    }

    private void statRow(DrawContext g, String name, long wagered, long profit, int hw, int pw, int x, int r, int y) {
        Ui.text(g, name, x, y, Ui.WHITE);
        Ui.textRight(g, "H" + hw + " S" + pw, r, y, Ui.GRAY);
        Ui.text(g, Ui.fit(Ui.signed(profit) + " · " + pct(profit, wagered), 128), x, y + 10, Ui.profitColor(profit));
    }
}
