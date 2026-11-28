package de.casinomod;

public enum Game {
    DICE("Würfel", "Würfel"),
    BLACKJACK("Blackjack", "Blackjack"),
    PAPER("Papier-Schere-Stein", "Papier"),
    ROULETTE("Roulette", "Roulette"),
    FIFTY("50/50", "50/50");

    public final String label, shortLabel;
    Game(String label, String shortLabel) { this.label = label; this.shortLabel = shortLabel; }
}
