package de.casinomod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Kernlogik: Einzahlungen, PM-Automatik, Spiele, Auszahlung per /pay. */
public class Casino {
    public static final Casino I = new Casino();

    /**
     * ANPASSEN: Format der "Du hast Geld erhalten"-Nachricht. Das Muster ist am Zeilenanfang verankert,
     * damit Spieler per Chat/Flüstern keine falschen Zahlungen vortäuschen können.
     */
    public static final Pattern PAID = Pattern.compile(
        "^\\W{0,6}(\\w{3,16}) (?:paid|sent|has paid|has sent) you \\$?([\\d.,]+\\s?[kKmMbB]?)");

    /** ANPASSEN: Format privater Nachrichten (Gruppe 1 = Absender, Gruppe 2 = Text). */
    public static final List<Pattern> WHISPER = List.of(
        Pattern.compile("^\\[(\\w{3,16}) ?(?:->|→|»|>) ?(?:me|You|you|Du|du)\\]\\s*(.+)$"),
        Pattern.compile("^(\\w{3,16}) whispers to you:\\s*(.+)$"),
        Pattern.compile("^(?:From|from) (\\w{3,16}):?\\s*(.+)$"));

    /** ANPASSEN: Befehle. PAY_COMMAND wird NICHT gesendet, sondern per Klick in die Zwischenablage kopiert. */
    public static final String PAY_COMMAND = "/pay %s %d";
    public static final String MSG_COMMAND = "msg %s %s";

    private static final int COLLECT_TICKS = 40;  // Auto-Modus: auf weitere Einsätze desselben Spielers warten
    private static final int COMMAND_DELAY = 25;  // Abstand zwischen Server-Befehlen (Anti-Spam)
    private static final Set<Integer> RED = Set.of(1,3,5,7,9,12,14,16,18,19,21,23,25,27,30,32,34,36);

    public static class Deposit {
        public final String name;
        public final long amount;
        public final int tick;
        public long expires;
        public boolean selected;
        public int stage;                 // 0 = wartet auf Spiel, 1 = wartet auf Aktion, 2 = Blackjack läuft
        public Game game;                 // per PM gewähltes Spiel
        public List<Integer> bjP, bjD;
        Deposit(String name, long amount, int tick, long expires) {
            this.name = name; this.amount = amount; this.tick = tick; this.expires = expires;
        }
        public boolean expired() { return System.currentTimeMillis() > expires; }
    }
    /** Offene Auszahlung: wird NICHT automatisch bezahlt, sondern per Knopf als /pay-Befehl kopiert. */
    public static class Payout {
        public final String name;
        public final long amount;
        public final boolean refund;   // Rückzahlung (Einsatz zurück) statt Gewinn
        public boolean copied;
        Payout(String name, long amount, boolean refund) { this.name = name; this.amount = amount; this.refund = refund; }
    }
    public static String payCommand(Payout p) { return String.format(PAY_COMMAND, p.name, p.amount); }
    public record Hist(String name, Game game, long bet, long payout) {}
    private record Result(long payout, String text) {}

    public final Data d = Data.load();
    public final List<Deposit> deposits = new ArrayList<>();
    public final Deque<Hist> history = new ArrayDeque<>();
    public final List<Payout> payouts = new ArrayList<>();
    public boolean payoutAlert = false;   // springt im Menü auf den Pay-Tab
    public long sessionProfit = 0, sessionWagered = 0;
    public int sessionGames = 0;
    public int modCount = 0;            // wird bei jeder Änderung erhöht → Screen aktualisiert sich
    public String status = "Bereit";

    private final Deque<String> commands = new ArrayDeque<>();
    private final Random rnd = new Random();
    private int ticks = 0, cooldown = 0;

    // ------------------------------------------------------------------ Info
    public static String serverAddress() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ServerInfo si = mc.getCurrentServerEntry();
        if (si != null) return si.address;
        if (mc.isInSingleplayer()) return "Singleplayer";
        return mc.world == null ? "-" : "Unbekannt";
    }
    public static String playerName() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null ? mc.player.getName().getString() : "-";
    }
    public static String serverTitle() {
        String a = serverAddress();
        if (!a.contains(".")) return "CASINO";
        String[] p = a.split("[.:]");
        String base = p.length >= 3 ? p[1] : p[0];
        return base.toUpperCase() + " CASINO";
    }

    /** Voreinstellungen (Manuell/Auto): was der Host für den Spieler festlegt. */
    public String[] options(Game g) {
        return switch (g) {
            case PAPER -> new String[]{"Stein", "Papier", "Schere", "Zufall"};
            case ROULETTE -> new String[]{"Rot", "Schwarz", "Gerade", "Ungerade", "1-18", "19-36", "Zufall"};
            case FIFTY -> d.fiftyMode == 0
                ? new String[]{"Rot", "Schwarz", "Zufall"}
                : new String[]{"Kopf", "Zahl", "Zufall"};
            default -> new String[0];
        };
    }

    // ------------------------------------------------------------------ Eingang
    public void onMessage(String text) {
        if (!d.accepting) return;
        if ("PM".equals(d.mode)) {
            for (Pattern p : WHISPER) {
                Matcher w = p.matcher(text);
                if (w.find()) { onWhisper(w.group(1), w.group(2).trim()); return; }
            }
        }
        Matcher m = PAID.matcher(text);
        if (m.find()) handlePayment(m.group(1), parse(m.group(2)));
    }

    private void handlePayment(String name, long amount) {
        if (amount <= 0) return;
        if (amount < d.min || amount > d.max) {
            addPayout(name, amount, true);
            say("§e" + name + " hat " + Ui.money(amount) + " außerhalb von Min/Max gesendet → Rückzahlung im Pay-Tab.");
            return;
        }
        long exp = d.expireMinutes <= 0 ? Long.MAX_VALUE : System.currentTimeMillis() + d.expireMinutes * 60_000L;
        deposits.add(new Deposit(name, amount, ticks, exp));
        modCount++;
        if ("PM".equals(d.mode)) {
            msg(name, "Einzahlung " + Ui.money(amount) + " erhalten. Waehle: blackjack, roulette, paper, 50/50 oder wuerfel");
        }
    }

    // ------------------------------------------------------------------ PM-Automatik
    private void onWhisper(String name, String text) {
        Deposit dep = null;
        for (Deposit x : deposits) if (x.name.equalsIgnoreCase(name) && !x.expired()) { dep = x; break; }
        if (dep == null) return;
        String t = text.toLowerCase(Locale.ROOT).trim();

        switch (dep.stage) {
            case 0 -> {
                Game g = parseGame(t);
                if (g == null) { msg(dep.name, "Unbekanntes Spiel. Waehle: blackjack, roulette, paper, 50/50 oder wuerfel"); return; }
                dep.game = g;
                switch (g) {
                    case DICE -> finish(dep, g, dice(dep.amount));
                    case BLACKJACK -> bjStart(dep);
                    default -> { dep.stage = 1; msg(dep.name, prompt(g)); }
                }
            }
            case 1 -> playAction(dep, t);
            case 2 -> bjAction(dep, t);
            default -> {}
        }
        modCount++;
    }

    private static Game parseGame(String t) {
        if (t.contains("blackjack") || t.equals("bj")) return Game.BLACKJACK;
        if (t.contains("roulette")) return Game.ROULETTE;
        if (t.contains("paper") || t.contains("papier") || t.equals("rps")) return Game.PAPER;
        if (t.contains("50") || t.contains("coinflip") || t.equals("cf") || t.contains("flip")) return Game.FIFTY;
        if (t.contains("dice") || t.contains("wuerfel") || t.contains("würfel")) return Game.DICE;
        return null;
    }

    private static String prompt(Game g) {
        return switch (g) {
            case ROULETTE -> "Roulette: schreibe rot, schwarz, gerade, ungerade, 1-18 oder 19-36";
            case PAPER -> "Paper: schreibe stein, papier oder schere";
            default -> "50/50: schreibe rot, schwarz, kopf oder zahl";
        };
    }

    private void playAction(Deposit dep, String t) {
        switch (dep.game) {
            case ROULETTE -> {
                int p = t.contains("ungerade") || t.contains("odd") ? 3
                    : t.contains("gerade") || t.contains("even") ? 2
                    : t.contains("rot") || t.contains("red") ? 0
                    : t.contains("schwarz") || t.contains("black") ? 1
                    : t.contains("1-18") || t.contains("low") ? 4
                    : t.contains("19-36") || t.contains("high") ? 5 : -1;
                if (p < 0) { msg(dep.name, prompt(Game.ROULETTE)); return; }
                finish(dep, Game.ROULETTE, roulette(dep.amount, p));
            }
            case PAPER -> {
                int p = t.contains("stein") || t.contains("rock") ? 0
                    : t.contains("papier") || t.contains("paper") ? 1
                    : t.contains("schere") || t.contains("scissor") ? 2 : -1;
                if (p < 0) { msg(dep.name, prompt(Game.PAPER)); return; }
                finish(dep, Game.PAPER, paper(dep.amount, p));
            }
            case FIFTY -> {
                int mode, p;
                if (t.contains("rot") || t.contains("red")) { mode = 0; p = 0; }
                else if (t.contains("schwarz") || t.contains("black")) { mode = 0; p = 1; }
                else if (t.contains("kopf") || t.contains("head")) { mode = 1; p = 0; }
                else if (t.contains("zahl") || t.contains("tail")) { mode = 1; p = 1; }
                else { msg(dep.name, prompt(Game.FIFTY)); return; }
                finish(dep, Game.FIFTY, fifty(dep.amount, mode, p));
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ Manuell / Auto
    /** Spielt die markierten Einzahlungen mit der gewählten Spielart. Gibt die Anzahl zurück. */
    public int playSelected(Game g) {
        List<Deposit> sel = new ArrayList<>();
        for (Deposit x : deposits) if (x.selected && !x.expired()) sel.add(x);
        // Reihenfolge: Spieler 1 mit allen Einsätzen, dann Spieler 2, ...
        Map<String, List<Deposit>> byPlayer = new LinkedHashMap<>();
        for (Deposit x : sel) byPlayer.computeIfAbsent(x.name.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(x);
        int n = 0;
        for (List<Deposit> list : byPlayer.values()) for (Deposit x : list) { playPreset(x, g); n++; }
        status = n == 0 ? "Keine Einzahlung markiert – Standardspiel: " + g.label : n + " Einzahlung(en) gespielt: " + g.label;
        modCount++;
        return n;
    }

    private void playPreset(Deposit dep, Game g) {
        long bet = dep.amount;
        Result r = switch (g) {
            case DICE -> dice(bet);
            case BLACKJACK -> blackjackAuto(bet);
            case PAPER -> { int p = d.pick(Game.PAPER); yield paper(bet, p >= 3 ? rnd.nextInt(3) : p); }
            case ROULETTE -> { int p = d.pick(Game.ROULETTE); yield roulette(bet, p >= 6 ? rnd.nextInt(6) : p); }
            case FIFTY -> { int p = d.pick(Game.FIFTY); yield fifty(bet, d.fiftyMode, p >= 2 ? rnd.nextInt(2) : p); }
        };
        finish(dep, g, r);
    }

    public void deleteSelected() { deposits.removeIf(x -> x.selected); modCount++; }
    public void deleteExpired() { deposits.removeIf(Deposit::expired); modCount++; }
    public void reactivate() {
        boolean any = deposits.stream().anyMatch(x -> x.selected);
        for (Deposit x : deposits) if (any ? x.selected : x.expired()) { x.expires = Long.MAX_VALUE; x.selected = false; }
        modCount++;
    }
    private void addPayout(String name, long amount, boolean refund) {
        payouts.add(new Payout(name, amount, refund));
        payoutAlert = true;
        modCount++;
    }
    /** Offene zuerst, danach bereits kopierte. */
    public List<Payout> payoutView() {
        List<Payout> v = new ArrayList<>();
        for (Payout p : payouts) if (!p.copied) v.add(p);
        for (Payout p : payouts) if (p.copied) v.add(p);
        return v;
    }
    public int pendingPayouts() { int n = 0; for (Payout p : payouts) if (!p.copied) n++; return n; }
    public void clearDonePayouts() { payouts.removeIf(p -> p.copied); modCount++; }
    public void clearHistory() { history.clear(); sessionProfit = 0; sessionWagered = 0; sessionGames = 0; modCount++; }
    public void resetStats() { d.stats.clear(); d.save(); modCount++; }

    // ------------------------------------------------------------------ Tick
    public void tick(MinecraftClient mc) {
        ticks++;
        if (mc.player == null) return;
        if (cooldown > 0) { cooldown--; return; }

        if (!commands.isEmpty()) {
            if (mc.getNetworkHandler() != null) mc.getNetworkHandler().sendChatCommand(commands.poll());
            cooldown = COMMAND_DELAY;
            return;
        }
        if ("AUTO".equals(d.mode) && d.accepting) autoStep();
    }

    private void autoStep() {
        Deposit first = null;
        for (Deposit x : deposits) if (x.stage == 0 && !x.expired()) { first = x; break; }
        if (first == null) return;
        List<Deposit> mine = new ArrayList<>();
        int last = 0;
        for (Deposit x : deposits) {
            if (x.stage == 0 && !x.expired() && x.name.equalsIgnoreCase(first.name)) { mine.add(x); last = Math.max(last, x.tick); }
        }
        if (ticks - last < COLLECT_TICKS) return;
        for (Deposit x : mine) playPreset(x, d.current());
        modCount++;
    }

    // ------------------------------------------------------------------ Abschluss
    private void finish(Deposit dep, Game g, Result r) {
        long bet = dep.amount;
        Data.Stats s = d.stats(g);
        s.wagered += bet;
        s.profit += bet - r.payout();
        if (r.payout() == 0) s.hostWins++;
        else if (r.payout() == bet) s.pushes++;
        else s.playerWins++;
        d.save();

        sessionProfit += bet - r.payout();
        sessionWagered += bet;
        sessionGames++;
        history.addFirst(new Hist(dep.name, g, bet, r.payout()));
        while (history.size() > 60) history.removeLast();

        if (r.payout() > 0) addPayout(dep.name, r.payout(), r.payout() == bet);
        if (dep.game != null) { // Spiel lief per PM → Ergebnis zurückmelden
            msg(dep.name, r.text() + " | " + (r.payout() == 0 ? "Verloren" : r.payout() == bet ? "Einsatz kommt zurueck" : "Gewonnen: " + Ui.money(r.payout()) + " - Auszahlung folgt"));
        }
        deposits.remove(dep);
        modCount++;

        String color = r.payout() == 0 ? "§c" : (r.payout() == bet ? "§e" : "§a");
        say(color + "[" + g.label + "] " + dep.name + ": " + r.text() + " | Einsatz " + Ui.money(bet) + " → " + Ui.money(r.payout()));
    }

    // ------------------------------------------------------------------ Spiele
    private Result tie(long bet, String t) {
        return d.tieLose ? new Result(0, t + " (Tie = Lose)") : new Result(bet, t + " (Push)");
    }

    private Result dice(long bet) {
        int h = 1 + rnd.nextInt(6), p = 1 + rnd.nextInt(6);
        String t = "Du " + p + " vs Host " + h;
        if (p > h) return new Result(bet * 2, t);
        if (p == h) return tie(bet, t);
        return new Result(0, t);
    }

    private Result paper(long bet, int p) {
        String[] n = {"Stein", "Papier", "Schere"};
        int h = rnd.nextInt(3);
        String t = "Du " + n[p] + " vs Host " + n[h];
        if (p == h) return tie(bet, t);
        return new Result((p - h + 3) % 3 == 1 ? bet * 2 : 0, t); // Papier>Stein, Schere>Papier, Stein>Schere
    }

    private Result roulette(long bet, int pick) {
        String[] opt = {"Rot", "Schwarz", "Gerade", "Ungerade", "1-18", "19-36"};
        int n = rnd.nextInt(37);
        boolean win = n != 0 && switch (pick) {
            case 0 -> RED.contains(n);
            case 1 -> !RED.contains(n);
            case 2 -> n % 2 == 0;
            case 3 -> n % 2 == 1;
            case 4 -> n <= 18;
            default -> n >= 19;
        };
        String col = n == 0 ? "Gruen" : (RED.contains(n) ? "Rot" : "Schwarz");
        return new Result(win ? bet * 2 : 0, opt[pick] + " – Kugel " + n + " (" + col + ")");
    }

    private Result fifty(long bet, int mode, int pick) {
        String[] o = mode == 0 ? new String[]{"Rot", "Schwarz"} : new String[]{"Kopf", "Zahl"};
        int outcome = rnd.nextInt(2);
        return new Result(pick == outcome ? bet * 2 : 0, "Du " + o[pick] + " – Ergebnis " + o[outcome]);
    }

    // --- Blackjack ---
    private int card() { return 1 + rnd.nextInt(13); }

    private static int value(List<Integer> hand) {
        int sum = 0, aces = 0;
        for (int c : hand) { if (c == 1) { aces++; sum += 11; } else sum += Math.min(c, 10); }
        while (sum > 21 && aces > 0) { sum -= 10; aces--; }
        return sum;
    }
    private static String name(int c) { return c == 1 ? "A" : c == 11 ? "J" : c == 12 ? "Q" : c == 13 ? "K" : String.valueOf(c); }
    private static String show(List<Integer> h) {
        StringBuilder sb = new StringBuilder();
        for (int c : h) sb.append(name(c)).append(' ');
        return sb.toString().trim();
    }

    private Result bjNatural(long bet, List<Integer> p, List<Integer> h) {
        boolean pb = value(p) == 21, hb = value(h) == 21;
        if (pb && hb) return tie(bet, "Beide Blackjack");
        if (pb) return new Result(bet * 5 / 2, "Blackjack! (2,5x)");
        if (hb) return new Result(0, "Dealer hat Blackjack");
        return null;
    }

    private Result bjResolve(long bet, List<Integer> p, List<Integer> h) {
        int pv = value(p);
        if (pv > 21) return new Result(0, "Ueberkauft (" + pv + ")");
        while (value(h) < 17) h.add(card());
        int hv = value(h);
        String t = "Du " + pv + " vs Dealer " + hv + " [" + show(h) + "]";
        if (hv > 21) return new Result(bet * 2, t + " Dealer ueberkauft");
        if (pv > hv) return new Result(bet * 2, t);
        if (pv == hv) return tie(bet, t);
        return new Result(0, t);
    }

    private Result blackjackAuto(long bet) { // Spieler zieht bis 17, Dealer ebenso
        List<Integer> p = new ArrayList<>(List.of(card(), card()));
        List<Integer> h = new ArrayList<>(List.of(card(), card()));
        Result nat = bjNatural(bet, p, h);
        if (nat != null) return nat;
        while (value(p) < 17) p.add(card());
        return bjResolve(bet, p, h);
    }

    private void bjStart(Deposit dep) {
        dep.bjP = new ArrayList<>(List.of(card(), card()));
        dep.bjD = new ArrayList<>(List.of(card(), card()));
        Result nat = bjNatural(dep.amount, dep.bjP, dep.bjD);
        if (nat != null) { finish(dep, Game.BLACKJACK, nat); return; }
        dep.stage = 2;
        bjPrompt(dep);
    }

    private void bjPrompt(Deposit dep) {
        msg(dep.name, "Deine Hand: " + show(dep.bjP) + " = " + value(dep.bjP)
            + " | Dealer: " + name(dep.bjD.get(0)) + " | schreibe hit oder stand");
    }

    private void bjAction(Deposit dep, String t) {
        if (t.equals("hit") || t.equals("h") || t.contains("karte")) {
            dep.bjP.add(card());
            int v = value(dep.bjP);
            if (v >= 21) finish(dep, Game.BLACKJACK, bjResolve(dep.amount, dep.bjP, dep.bjD));
            else bjPrompt(dep);
        } else if (t.equals("stand") || t.equals("s") || t.contains("halt")) {
            finish(dep, Game.BLACKJACK, bjResolve(dep.amount, dep.bjP, dep.bjD));
        } else {
            bjPrompt(dep);
        }
    }

    // ------------------------------------------------------------------ Hilfsfunktionen
    private void msg(String name, String text) { commands.add(String.format(MSG_COMMAND, name, text)); }

    private void say(String s) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.sendMessage(Text.literal("§7[Casino] §r" + s), false);
    }

    /** "500", "5k", "2.5m", "1b" (b = Milliarden, m = Millionen, k = Tausend) */
    public static long parse(String raw) {
        String s = raw.trim().replace(",", "").replace(" ", "").replace("$", "").toLowerCase(Locale.ROOT);
        double mult = 1;
        if (s.endsWith("k")) { mult = 1e3; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("m")) { mult = 1e6; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("b")) { mult = 1e9; s = s.substring(0, s.length() - 1); }
        try { return Math.round(Double.parseDouble(s) * mult); } catch (NumberFormatException e) { return -1; }
    }
}
