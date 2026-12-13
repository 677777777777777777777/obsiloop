package pl.obsiloop;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Menu w stylu liquid glass. */
public class GlassScreen extends Screen {
    static final Style FONT = Style.EMPTY.withFont(Identifier.of("obsiloop", "ui"));
    private static final int W = 390, H = 220;
    private static final int[] COLORS = {0x6EA8FF, 0xB58CFF, 0x5FE0B0, 0xFF8FB8, 0xFFC45C};
    private static final String[] NAMES = {"Niebieski", "Fiolet", "Mieta", "Roz", "Zloty"};
    private static int offX, offY, tab;

    private final Bot bot;
    private final float[] hover = new float[10], knob = new float[10];
    private float open, mouseX, mouseY;
    private long last = System.nanoTime();
    private int dragSlider = -1;
    private boolean dragWindow;
    private int typing; // 0 nic, 1 ntfy, 2 ilosc, 3 cena

    public GlassScreen(Bot bot) { super(Text.literal("ObsiLoop")); this.bot = bot; }

    private int wx() { return (width - W) / 2 + offX; }
    private int wy() { return (height - H) / 2 + offY; }
    private float scale() { return Config.scale * (0.9f + 0.1f * open); }
    // mysz przeliczona na wspolrzedne przeskalowanego okna
    private float localX(double x) { float c = wx() + W / 2f; return c + (float) (x - c) / scale(); }
    private float localY(double y) { float c = wy() + H / 2f; return c + (float) (y - c) / scale(); }

    private String[] labels() {
        if (tab == 2) return new String[]{"Auto sprzedaz", "Ilosc (1-64)", "Cena", "Efekty kopania", "Cena z /ah", "Min. cena (/ah)"};
        return tab == 0
                ? new String[]{"Bot", "Powiadomienia", "Stop przy 10", "Plynna kamera", "Test ntfy"}
                : new String[]{"Kolor", "Rozmiar", "Przezroczystosc", "Rozmycie", "Cien", "Obwodka", "Ruchoma obwodka", "Zaciemnienie"};
    }

    private boolean value(int i) {
        if (tab == 2) return i == 0 ? Config.sellOn : i == 4 ? Config.ahPrice : i == 3 && Config.effects;
        if (tab == 0) return new boolean[]{bot.enabled, Config.notify, Config.stopOnLow, Config.smooth, false}[i];
        return new boolean[]{false, false, false, Config.blur, Config.shadow, Config.outline, Config.dynamic, Config.dim}[i];
    }

    private int cardX(int i) { return wx() + 100 + (i % 2) * 142; }
    private int cardY(int i) { return wy() + 14 + (i / 2) * 38; }
    private static boolean inside(float mx, float my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        if (Config.blur) super.renderBackground(c, mx, my, delta);
    }

    protected void renderDarkening(DrawContext c) {
        if (Config.dim) c.fill(0, 0, width, height, 0x60000000);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        if (!Config.blur) renderDarkening(c);
        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1e9f, 0.05f);
        last = now;
        open = ease(open, 1, 11, dt);
        mouseX = localX(mx);
        mouseY = localY(my);
        int x = wx(), y = wy(), accent = COLORS[Config.accent];

        c.getMatrices().push();
        c.getMatrices().translate(x + W / 2f, y + H / 2f, 0);
        c.getMatrices().scale(scale(), scale(), 1);
        c.getMatrices().translate(-(x + W / 2f), -(y + H / 2f), 0);

        if (Config.shadow)
            for (int i = 8; i > 0; i -= 2) round(c, x - i, y - i + 4, W + 2 * i, H + 2 * i, 16 + i, argb(14, 0), argb(14, 0));
        glass(c, x, y, W, H, 16, Config.opacity);
        glass(c, x + 6, y + 6, 86, H - 12, 12, Config.opacity * 0.6f);
        text(c, "ObsiLoop", x + 16, y + 17, 0xFFFFFF);

        for (int t = 0; t < 3; t++) {
            int ty = y + 38 + t * 24;
            if (tab == t) glass(c, x + 12, ty, 74, 20, 8, 0.9f);
            text(c, t == 0 ? "Bot" : t == 1 ? "Wyglad" : "Sprzedaz", x + 20, ty + 6, tab == t ? 0xFFFFFF : 0xC8D2E0);
        }

        String[] labels = labels();
        for (int i = 0; i < labels.length; i++) {
            int cx = cardX(i), cy = cardY(i);
            hover[i] = ease(hover[i], inside(mouseX, mouseY, cx, cy, 134, 32) ? 1 : 0, 14, dt);
            knob[i] = ease(knob[i], value(i) ? 1 : 0, 14, dt);
            float h = hover[i];
            int down = Math.round(h * 2), shade = 4 - Math.round(h * 3);
            if (Config.shadow) round(c, cx + 1, cy + shade, 132, 32, 10, argb(40, 0), argb(40, 0));
            glass(c, cx, cy + down, 134, 32, 10, Config.opacity * (0.9f - h * 0.35f));
            if (h > 0.05f) c.fill(cx + 9, cy + down + 2, cx + 125, cy + down + 3, argb((int) (h * 90), 0));
            text(c, labels[i], cx + 8, cy + down + 7, 0xFFFFFF);

            if (tab == 1 && i == 0) {
                text(c, NAMES[Config.accent], cx + 8, cy + down + 19, accent);
            } else if (tab == 1 && i <= 2) {
                float v = i == 1 ? (Config.scale - 0.6f) / 0.8f : Config.opacity;
                int fill = (int) (v * 118);
                round(c, cx + 8, cy + down + 21, 118, 4, 2, argb(70, 0xFFFFFF), argb(70, 0xFFFFFF));
                c.fill(cx + 8, cy + down + 21, cx + 8 + fill, cy + down + 25, argb(255, accent));
                round(c, cx + 5 + fill, cy + down + 19, 7, 8, 3, -1, -1);
            } else if (tab == 2 && (i == 1 || i == 2 || i == 5)) {
                String v = i == 1 ? Config.amount : i == 2 ? Config.price : Config.minPrice;
                if (i == 2 && Config.ahPrice) text(c, "wylaczona (cena z /ah)", cx + 8, cy + down + 19, 0x9AA4B4);
                else text(c, v + (typing == (i == 5 ? 4 : i + 1) ? "_" : v.isEmpty() ? "kliknij i wpisz" : ""), cx + 8, cy + down + 19, accent);
            } else if (!(tab == 0 && i == 4)) {
                int sx = cx + 104, sy = cy + down + 17;
                int track = value(i) ? argb(230, accent) : argb(70, 0xFFFFFF);
                round(c, sx, sy, 22, 11, 5, track, track);
                round(c, sx + 1 + Math.round(knob[i] * 11), sy + 1, 9, 9, 4, -1, -1);
            }
        }

        if (tab == 0) {
            glass(c, x + 100, y + H - 46, 276, 30, 10, typing == 1 ? 1f : Config.opacity);
            text(c, "ntfy:", x + 108, y + H - 35, accent);
            String shown = Config.topic.isEmpty() && typing != 1 ? "kliknij i wpisz temat" : Config.topic;
            String cursor = typing == 1 && now / 400_000_000L % 2 == 0 ? "_" : "";
            text(c, shown.substring(Math.max(0, shown.length() - 34)) + cursor, x + 138, y + H - 35, 0xFFFFFF);
        }
        c.getMatrices().pop();
    }

    /** Gladkie szklo: gradient, miekka krawedz liczona w prawdziwych pikselach ekranu. */
    private void glass(DrawContext c, int x, int y, int w, int h, int r, float strength) {
        int top = (int) (40 + 110 * strength), bottom = (int) (12 + 70 * strength);
        round(c, x, y, w, h, r, argb(top, 0xF2F7FF), argb(bottom, 0xD6E4FF));
        if (!Config.outline) return;
        float move = Config.dynamic ? (float) Math.sin(System.nanoTime() / 6e8 + x * 0.02) * 0.5f + 0.5f : 0.3f;
        shape(c, x, y, w, h, r, argb(210, 0xFFFFFF), argb((int) (60 + 120 * move), 0xFFFFFF), true);
    }

    private void round(DrawContext c, int x, int y, int w, int h, int r, int top, int bottom) {
        shape(c, x, y, w, h, r, top, bottom, false);
    }

    private void shape(DrawContext c, int x, int y, int w, int h, int r, int top, int bottom, boolean ring) {
        smooth(c, (float) client.getWindow().getScaleFactor() * scale(), x, y, w, h, r, top, bottom, ring);
    }

    static void smooth(DrawContext c, float s, int x, int y, int w, int h, int r, int top, int bottom, boolean ring) {
        int x0 = Math.round(x * s), y0 = Math.round(y * s), x1 = Math.round((x + w) * s), y1 = Math.round((y + h) * s);
        int ph = y1 - y0, pr = Math.min(Math.round(r * s), Math.min(ph, x1 - x0) / 2);
        int line = Math.max(1, Math.round(s * 0.5f));
        c.getMatrices().push();
        c.getMatrices().scale(1 / s, 1 / s, 1);
        for (int i = 0; i < pr; i++) {
            float d = pr - i - 0.5f;
            float in = pr - (float) Math.sqrt((float) pr * pr - d * d);
            int full = (int) Math.ceil(in);
            float cover = full - in;
            for (int flip = 0; flip < 2; flip++) {
                int row = flip == 0 ? y0 + i : y1 - 1 - i;
                int color = mix(top, bottom, (row - y0) / (float) ph);
                if (cover > 0) {
                    int soft = argb((int) ((color >>> 24) * cover), color & 0xFFFFFF);
                    c.fill(x0 + full - 1, row, x0 + full, row + 1, soft);
                    c.fill(x1 - full, row, x1 - full + 1, row + 1, soft);
                }
                if (!ring || i < line) {
                    c.fill(x0 + full, row, x1 - full, row + 1, color);
                } else {
                    float next = pr - (float) Math.sqrt((float) pr * pr - (d + 1) * (d + 1));
                    int len = Math.max(line, (int) Math.ceil(next) - full);
                    c.fill(x0 + full, row, x0 + full + len, row + 1, color);
                    c.fill(x1 - full - len, row, x1 - full, row + 1, color);
                }
            }
        }
        int a = y0 + pr, b = y1 - pr;
        int ca = mix(top, bottom, pr / (float) ph), cb = mix(top, bottom, 1 - pr / (float) ph);
        if (!ring) {
            c.fillGradient(x0, a, x1, b, ca, cb);
        } else {
            c.fillGradient(x0, a, x0 + line, b, ca, cb);
            c.fillGradient(x1 - line, a, x1, b, ca, cb);
        }
        c.getMatrices().pop();
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s <= 24; s += 8) {
            int from = a >>> s & 255, to = b >>> s & 255;
            out |= (int) (from + (to - from) * t) << s;
        }
        return out;
    }

    private static int argb(int a, int rgb) { return a << 24 | rgb; }
    private static float ease(float from, float to, float speed, float dt) {
        return from + (to - from) * (1 - (float) Math.exp(-speed * dt));
    }
    private void text(DrawContext c, String s, int x, int y, int rgb) {
        c.drawText(textRenderer, Text.literal(s).setStyle(FONT), x, y, argb(255, rgb), true);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return false;
        float lx = localX(mx), ly = localY(my);
        int x = wx(), y = wy();
        typing = tab == 0 && inside(lx, ly, x + 100, y + H - 46, 276, 30) ? 1 : 0;
        for (int t = 0; t < 3; t++)
            if (inside(lx, ly, x + 12, y + 38 + t * 24, 74, 20)) { tab = t; return true; }
        for (int i = 0; i < labels().length; i++) {
            if (!inside(lx, ly, cardX(i), cardY(i), 134, 32)) continue;
            if (tab == 2) {
                if (i == 0) Config.sellOn = !Config.sellOn;
                else if (i == 3) Config.effects = !Config.effects;
                else if (i == 4) Config.ahPrice = !Config.ahPrice;
                else if (!(i == 2 && Config.ahPrice)) typing = i == 5 ? 4 : i + 1;
            } else if (tab == 0) {
                switch (i) {
                    case 0 -> { bot.toggle(client); if (bot.enabled) close(); }
                    case 1 -> Config.notify = !Config.notify;
                    case 2 -> Config.stopOnLow = !Config.stopOnLow;
                    case 3 -> Config.smooth = !Config.smooth;
                    default -> Bot.ntfy("Test z ObsiLoop");
                }
            } else {
                switch (i) {
                    case 0 -> Config.accent = (Config.accent + 1) % COLORS.length;
                    case 1, 2 -> { dragSlider = i; slide(lx); }
                    case 3 -> Config.blur = !Config.blur;
                    case 4 -> Config.shadow = !Config.shadow;
                    case 5 -> Config.outline = !Config.outline;
                    case 6 -> Config.dynamic = !Config.dynamic;
                    default -> Config.dim = !Config.dim;
                }
            }
            return true;
        }
        dragWindow = inside(lx, ly, x, y, W, H) && typing == 0;
        return true;
    }

    private void slide(float lx) {
        float v = Math.clamp((lx - cardX(dragSlider) - 8) / 118f, 0f, 1f);
        if (dragSlider == 1) Config.scale = 0.6f + v * 0.8f;
        else Config.opacity = v;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragSlider == 2) slide(localX(mx));
        else if (dragWindow) { offX += (int) Math.round(dx); offY += (int) Math.round(dy); }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragSlider == 1) slide(localX(mx)); // rozmiar po puszczeniu, zeby okno nie skakalo
        dragSlider = -1;
        dragWindow = false;
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (typing != 0) addText(String.valueOf(chr));
        return typing != 0;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (typing != 0) {
            if (key == 259) { // Backspace
                String v = field();
                if (!v.isEmpty()) setField(v.substring(0, v.length() - 1));
            }
            if (isPaste(key)) addText(client.keyboard.getClipboard());
            if (key != 256) return true; // 256 = Esc
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private String field() { return typing == 1 ? Config.topic : typing == 2 ? Config.amount : typing == 3 ? Config.price : Config.minPrice; }

    private void setField(String v) {
        if (typing == 1) Config.topic = v;
        else if (typing == 2) Config.amount = v;
        else if (typing == 3) Config.price = v;
        else Config.minPrice = v;
    }

    private void addText(String s) {
        String allowed = typing == 1 ? "[^A-Za-z0-9_-]" : typing == 2 ? "[^0-9]" : "[^0-9kKmM.]";
        String t = field() + s.replaceAll(allowed, "");
        setField(t.substring(0, Math.min(t.length(), typing == 1 ? 64 : typing == 2 ? 2 : 12)));
    }

    @Override
    public void removed() { Config.save(); }

    @Override
    public boolean shouldPause() { return false; }
}
