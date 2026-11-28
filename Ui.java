package de.casinomod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

import java.util.Locale;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Zeichen-Helfer und eigener Button/Zellen-Widget für das dunkle Lila-Design. */
public final class Ui {
    private Ui() {}

    public static final int BORDER = 0xFFB8892B, PANEL = 0xFF140C28, BOX = 0xFF1B1235, BOX_DARK = 0xFF0F0A1E;
    public static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA, DIM = 0xFF8888A0, GOLD = 0xFFFFC94D,
        GREEN = 0xFF55FF88, RED = 0xFFFF5566, YELLOW = 0xFFFFE066, ORANGE = 0xFFFFA24D, BLUE = 0xFF6FB6FF;
    public static final int PURPLE = 0xFF5B35A8, PURPLE_SEL = 0xFF9A66FF, RED_BTN = 0xFF9B3550,
        BLUE_BTN = 0xFF3F6FB5, MAUVE = 0xFF6B4A78, PILL_G = 0xFF1F3B33, PILL_R = 0xFF3B1F26;

    static TextRenderer tr() { return MinecraftClient.getInstance().textRenderer; }

    // ---- Zeichnen ----
    public static void round(DrawContext c, int x, int y, int w, int h, int color) {
        c.fill(x + 1, y, x + w - 1, y + h, color);
        c.fill(x, y + 1, x + w, y + h - 1, color);
    }
    public static void text(DrawContext c, String s, int x, int y, int color) {
        c.drawTextWithShadow(tr(), s, x, y, color);
    }
    public static void textRight(DrawContext c, String s, int right, int y, int color) {
        c.drawTextWithShadow(tr(), s, right - tr().getWidth(s), y, color);
    }
    public static void textCenter(DrawContext c, String s, int cx, int y, int color) {
        c.drawTextWithShadow(tr(), s, cx - tr().getWidth(s) / 2, y, color);
    }
    public static String fit(String s, int maxW) {
        if (tr().getWidth(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && tr().getWidth(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }
    static int lighten(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 28), g = Math.min(255, ((c >> 8) & 255) + 28), b = Math.min(255, (c & 255) + 28);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ---- Geldformat (k / m / b) ----
    private static String trim(double x) {
        String s = String.format(Locale.US, "%.2f", x);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }
    public static String plain(long v) {
        double a = Math.abs((double) v);
        String s;
        if (a >= 1e9) s = trim(a / 1e9) + "b";
        else if (a >= 1e6) s = trim(a / 1e6) + "m";
        else if (a >= 1e3) s = trim(a / 1e3) + "k";
        else s = String.valueOf((long) a);
        return (v < 0 ? "-" : "") + s;
    }
    public static String money(long v) { return v < 0 ? "-$" + plain(-v) : "$" + plain(v); }
    public static String signed(long v) { return v > 0 ? "+" + money(v) : money(v); }
    public static int profitColor(long v) { return v > 0 ? GREEN : (v < 0 ? RED : GRAY); }

    // ---- Widgets ----
    public interface Painter { void paint(DrawContext c, Cell cell, boolean hover); }

    public static class Cell extends ClickableWidget {
        private final Runnable action;
        private final Painter painter;

        public Cell(int x, int y, int w, int h, Runnable action, Painter painter) {
            super(x, y, w, h, Text.empty());
            this.action = action;
            this.painter = painter;
        }
        @Override protected void renderWidget(DrawContext c, int mx, int my, float delta) {
            painter.paint(c, this, isHovered());
        }
        @Override public void onClick(Click click, boolean doubled) { action.run(); }
        @Override protected void appendClickableNarrations(NarrationMessageBuilder b) {}
    }

    public static Cell button(int x, int y, int w, int h, Supplier<String> label, IntSupplier color, Runnable action) {
        return new Cell(x, y, w, h, action, (c, cell, hover) -> {
            int col = color.getAsInt();
            round(c, cell.getX(), cell.getY(), w, h, hover ? lighten(col) : col);
            c.fill(cell.getX() + 2, cell.getY() + 1, cell.getX() + w - 2, cell.getY() + 2, 0x30FFFFFF);
            textCenter(c, label.get(), cell.getX() + w / 2, cell.getY() + (h - 8) / 2 + 1, WHITE);
        });
    }

    public static Cell pill(int x, int y, int w, int h, Supplier<String> label, int bg, int fg, Runnable action) {
        return new Cell(x, y, w, h, action, (c, cell, hover) -> {
            round(c, cell.getX(), cell.getY(), w, h, hover ? lighten(bg) : bg);
            textCenter(c, label.get(), cell.getX() + w / 2, cell.getY() + (h - 8) / 2 + 1, fg);
        });
    }
}
