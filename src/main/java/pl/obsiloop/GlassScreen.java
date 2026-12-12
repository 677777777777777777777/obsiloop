package pl.obsiloop;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Menu w stylu liquid glass. */
public class GlassScreen extends Screen {
    private static final int W = 390, H = 220;
    private static final int[] COLORS = {0x6EA8FF, 0xB58CFF, 0x5FE0B0, 0xFF8FB8, 0xFFC45C};
    private static final String[] NAMES = {"Niebieski", "Fiolet", "Mieta", "Roz", "Zloty"};
    private static int offX, offY, tab;

    private final Bot bot;
    private final float[] hover = new float[10], knob = new float[10];
    private float open, mouseX, mouseY;
    private long last = System.nanoTime();
    private int dragSlider = -1;
    private boolean dragWindow, typing;

    public GlassScreen(Bot bot) { super(Text.literal("ObsiLoop")); this.bot = bot; }

    private int wx() { return (width - W) / 2 + offX; }
    private int wy() { return (height - H) / 2 + offY; }
    private float scale() { return Config.scale * (0.9f + 0.1f * open); }
    // mysz przeliczona na wspolrzedne przeskalowanego okna
    private float localX(double x) { float c = wx() + W / 2f; return c + (float) (x - c) / scale(); }
    private float localY(double y) { float c = wy() + H / 2f; return c + (float) (y - c) / scale(); }

    private String[] labels() {
        return tab == 0
                ? new String[]{"Bot", "Powiadomienia", "Stop przy 10", "Plynna kamera", "Test ntfy"}
                : new String[]{"Kolor", "Rozmiar", "Przezroczystosc", "Rozmycie", "Cien", "Obwodka", "Ruchoma obwodka", "Zaciemnienie"};
    }

    private boolean value(int i) {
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

        for (int t = 0; t < 2; t++) {
            int ty = y + 38 + t * 24;
            if (tab == t) glass(c, x + 12, ty, 74, 20, 8, 0.9f);
            text(c, t == 0 ? "Bot" : "Wyglad", x + 20, ty + 6, tab == t ? 0xFFFFFF : 0xC8D2E0);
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
            if (h > 0.05f) c.fill(cx + 9, cy + down + 1, cx + 125, cy + down + 2, argb((int) (h * 90), 0));
            text(c, labels[i], cx + 8, cy + down + 7, 0xFFFFFF);

            if (tab == 1 && i == 0) {
                text(c, NAMES[Config.accent], cx + 8, cy + down + 19, accent);
            } else if (tab == 1 && i <= 2) {
                float v = i == 1 ? (Config.scale - 0.6f) / 0.8f : Config.opacity;
                int fill = (int) (v * 118);
                round(c, cx + 8, cy + down + 21, 118, 4, 2, argb(70, 0xFFFFFF), argb(70, 0xFFFFFF));
                c.fill(cx + 8, cy + down + 21, cx + 8 + fill, cy + down + 25, argb(255, accent));
                round(c, cx + 5 + fill, cy + down + 19, 7, 8, 3, -1, -1);
            } else if (!(tab == 0 && i == 4)) {
                int sx = cx + 104, sy = cy + down + 17;
                int track = value(i) ? argb(230, accent) : argb(70, 0xFFFFFF);
                round(c, sx, sy, 22, 11, 5, track, track);
                round(c, sx + 1 + Math.round(knob[i] * 11), sy + 1, 9, 9, 4, -1, -1);
            }
        }

        if (tab == 0) {
            glass(c, x + 100, y + H - 46, 276, 30, 10, typing ? 1f : Config.opacity);
            text(c, "ntfy:", x + 108, y + H - 35, accent);
            String shown = Config.topic.isEmpty() && !typing ? "kliknij i wpisz temat" : Config.topic;
            String cursor = typing && now / 400_000_000L % 2 == 0 ? "_" : "";
            text(c, textRenderer.trimToWidth(shown, 225, true) + cursor, x + 138, y + H - 35, 0xFFFFFF);
        }
        c.getMatrices().pop();
    }

    /** Szklo: biala mgielka, polysk u gory, jasna krawedz i odblask przy kursorze. */
    private void glass(DrawContext c, int x, int y, int w, int h, int r, float strength) {
        int top = (int) (40 + 110 * strength), bottom = (int) (12 + 70 * strength);
        round(c, x, y, w, h, r, argb(top, 0xF2F7FF), argb(bottom, 0xD6E4FF));
        if (inside(mouseX, mouseY, x, y, w, h)) {
            c.enableScissor(screenX(x + 2), screenY(y + 2), screenX(x + w - 2), screenY(y + h - 2));
            for (int i = 24; i > 4; i -= 5)
                round(c, (int) mouseX - i, (int) mouseY - i, i * 2, i * 2, i, argb(9, 0xFFFFFF), argb(9, 0xFFFFFF));
            c.disableScissor();
        }
        if (!Config.outline) return;
        float move = Config.dynamic ? (float) Math.sin(System.nanoTime() / 6e8 + x * 0.02) * 0.5f + 0.5f : 0.5f;
        for (int i = 0; i < h; i++) {
            int in = inset(i, h, r);
            float t = i / (float) h;
            int color = argb((int) (60 + 150 * Math.max(0, 1 - Math.abs(t - move) * 2.5f)), 0xFFFFFF);
            if (i == 0 || i == h - 1) {
                c.fill(x + in, y + i, x + w - in, y + i + 1, argb(i == 0 ? 220 : 110, 0xFFFFFF));
            } else {
                int edge = Math.max(1, Math.max(inset(i - 1, h, r), inset(i + 1, h, r)) - in);
                c.fill(x + in, y + i, x + in + edge, y + i + 1, color);
                c.fill(x + w - in - edge, y + i, x + w - in, y + i + 1, color);
            }
        }
    }

    private int screenX(int x) { float m = wx() + W / 2f; return Math.round(m + (x - m) * scale()); }
    private int screenY(int y) { float m = wy() + H / 2f; return Math.round(m + (y - m) * scale()); }

    private static int inset(int row, int h, int r) {
        int edge = Math.min(row, h - 1 - row);
        if (edge >= r) return 0;
        double d = r - edge - 0.5;
        return r - (int) Math.round(Math.sqrt(r * r - d * d));
    }

    private static void round(DrawContext c, int x, int y, int w, int h, int r, int top, int bottom) {
        for (int i = 0; i < h; i++) {
            int in = inset(i, h, r);
            c.fill(x + in, y + i, x + w - in, y + i + 1, mix(top, bottom, i / (float) h));
        }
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
        c.drawText(textRenderer, s, x, y, argb(255, rgb), true);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return false;
        float lx = localX(mx), ly = localY(my);
        int x = wx(), y = wy();
        typing = tab == 0 && inside(lx, ly, x + 100, y + H - 46, 276, 30);
        for (int t = 0; t < 2; t++)
            if (inside(lx, ly, x + 12, y + 38 + t * 24, 74, 20)) { tab = t; return true; }
        for (int i = 0; i < labels().length; i++) {
            if (!inside(lx, ly, cardX(i), cardY(i), 134, 32)) continue;
            if (tab == 0) {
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
        dragWindow = inside(lx, ly, x, y, W, H) && !typing;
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
        if (typing) addText(String.valueOf(chr));
        return typing;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (typing) {
            if (key == 259 && !Config.topic.isEmpty()) Config.topic = Config.topic.substring(0, Config.topic.length() - 1);
            if (isPaste(key)) addText(client.keyboard.getClipboard());
            if (key != 256) return true; // 256 = Esc
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private void addText(String s) {
        String t = Config.topic + s.replaceAll("[^A-Za-z0-9_-]", "");
        Config.topic = t.substring(0, Math.min(t.length(), 64));
    }

    @Override
    public void removed() { Config.save(); }

    @Override
    public boolean shouldPause() { return false; }
}
