package de.casinomod;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Eingabe für Minimum/Maximum: 500, 5k, 2.5m, 1b ... */
public class AmountScreen extends Screen {
    private static final int PW = 230, PH = 104;
    private final Screen parent;
    private final boolean isMax;
    private TextFieldWidget field;
    private String error = "";
    private int px, py;

    public AmountScreen(Screen parent, boolean isMax) {
        super(Text.literal(isMax ? "Maximum" : "Minimum"));
        this.parent = parent;
        this.isMax = isMax;
    }

    @Override public boolean shouldPause() { return false; }
    @Override public void renderBackground(DrawContext c, int mx, int my, float delta) {}
    @Override public void close() { client.setScreen(parent); }

    @Override
    protected void init() {
        Data d = Casino.I.d;
        px = (width - PW) / 2;
        py = (height - PH) / 2;
        field = new TextFieldWidget(textRenderer, px + 10, py + 36, PW - 20, 18, Text.literal(""));
        field.setMaxLength(24);
        field.setText(Ui.plain(isMax ? d.max : d.min));
        addDrawableChild(field);
        setInitialFocus(field);

        addDrawableChild(Ui.button(px + 10, py + 78, 100, 16, () -> "Speichern", () -> Ui.PURPLE, this::save));
        addDrawableChild(Ui.button(px + PW - 110, py + 78, 100, 16, () -> "Abbrechen", () -> Ui.RED_BTN, this::close));
    }

    private void save() {
        Data d = Casino.I.d;
        long v = Casino.parse(field.getText());
        if (v <= 0) { error = "Ungültiger Betrag (z. B. 500, 5k, 2.5m, 1b)"; return; }
        if (isMax && v < d.min) { error = "Maximum muss ≥ Minimum sein"; return; }
        if (!isMax && v > d.max) { error = "Minimum muss ≤ Maximum sein"; return; }
        if (isMax) d.max = v; else d.min = v;
        d.save();
        Casino.I.modCount++;
        close();
    }

    @Override
    public void render(DrawContext g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xAA000000);
        Ui.round(g, px - 1, py - 1, PW + 2, PH + 2, Ui.BORDER);
        Ui.round(g, px, py, PW, PH, Ui.PANEL);
        Ui.text(g, isMax ? "MAXIMUM EINSATZ" : "MINIMUM EINSATZ", px + 10, py + 10, isMax ? Ui.RED : Ui.GREEN);
        Ui.text(g, "k = Tausend · m = Millionen · b = Milliarden", px + 10, py + 22, Ui.DIM);
        if (!error.isEmpty()) Ui.text(g, Ui.fit(error, PW - 20), px + 10, py + 60, Ui.RED);
        super.render(g, mx, my, delta);
    }
}
