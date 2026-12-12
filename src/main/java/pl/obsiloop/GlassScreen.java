package pl.obsiloop;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.ColorHelper;

public class GlassScreen extends Screen {
    private final Bot bot;
    private final float[] hover = new float[5];
    private float open;
    private long last = System.nanoTime();
    private TextFieldWidget topic;

    public GlassScreen(Bot bot) { super(Text.literal("ObsiLoop")); this.bot = bot; }

    private int left() { return width / 2 - 100; }
    private int top() { return height / 2 - 105; }
    private int rowY(int i) { return top() + 62 + i * 28; }

    @Override
    protected void init() {
        topic = new TextFieldWidget(textRenderer, left() + 14, top() + 36, 172, 12, Text.literal("ntfy"));
        topic.setDrawsBackground(false);
        topic.setMaxLength(64);
        topic.setPlaceholder(Text.literal("temat ntfy..."));
        topic.setText(Config.topic);
        topic.setChangedListener(s -> Config.topic = s.trim());
        addDrawableChild(topic);
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        super.renderBackground(c, mx, my, delta); // rozmycie tla
        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1e9f, 0.05f);
        last = now;
        open += (1 - open) * (1 - (float) Math.exp(-12 * dt));
        int x = left(), y = top();
        int a = (int) (open * 70);
        glass(c, x, y, 200, 210, 10, ColorHelper.getArgb(a, 255, 255, 255));
        c.drawCenteredTextWithShadow(textRenderer, "ObsiLoop", width / 2, y + 12, 0xFFFFFFFF);
        glass(c, x + 10, y + 30, 180, 22, 6, 0x30FFFFFF);
        String[] labels = {
            "Bot: " + state(bot.enabled), "Powiadomienia: " + state(Config.notify),
            "Stop przy 10 uzyc: " + state(Config.stopOnLow), "Plynna kamera: " + state(Config.smooth),
            "Test ntfy" };
        for (int i = 0; i < labels.length; i++) {
            boolean over = over(i, mx, my);
            hover[i] += ((over ? 1 : 0) - hover[i]) * (1 - (float) Math.exp(-14 * dt));
            float h = hover[i];
            int sink = Math.round(h * 2), by = rowY(i) + sink;
            // cien maleje, gdy szklo sie "zapada"
            int shadow = 4 - Math.round(h * 3);
            round(c, x + 10 + shadow / 2, rowY(i) + shadow, 180, 22, 6, 0x50000000);
            glass(c, x + 10, by, 180, 22, 6, ColorHelper.getArgb((int) (55 - h * 25), 255 - (int) (h * 90), 255 - (int) (h * 40), 255));
            c.fill(x + 16, by + 1, x + 184, by + 2, ColorHelper.getArgb((int) (h * 110), 0, 0, 0));
            c.drawCenteredTextWithShadow(textRenderer, labels[i], width / 2, by + 7, 0xFFFFFFFF);
        }
    }

    private static String state(boolean b) { return b ? "§aON" : "§cOFF"; }

    private boolean over(int i, double mx, double my) {
        return mx >= left() + 10 && mx < left() + 190 && my >= rowY(i) && my < rowY(i) + 22;
    }

    private void glass(DrawContext c, int x, int y, int w, int h, int r, int color) {
        round(c, x - 1, y - 1, w + 2, h + 2, r + 1, 0x38FFFFFF); // krawedz
        round(c, x, y, w, h, r, color);
        c.fillGradient(x + r, y + 1, x + w - r, y + h / 2, 0x28FFFFFF, 0x00FFFFFF); // polysk
    }

    private static void round(DrawContext c, int x, int y, int w, int h, int r, int color) {
        for (int i = 0; i < r; i++) {
            int in = r - (int) Math.round(Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
            c.fill(x + in, y + i, x + w - in, y + i + 1, color);
            c.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
        c.fill(x, y + r, x + w, y + h - r, color);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) for (int i = 0; i < hover.length; i++) {
            if (!over(i, mx, my)) continue;
            switch (i) {
                case 0 -> { bot.toggle(client); if (bot.enabled) close(); }
                case 1 -> Config.notify = !Config.notify;
                case 2 -> Config.stopOnLow = !Config.stopOnLow;
                case 3 -> Config.smooth = !Config.smooth;
                default -> Bot.ntfy("Test z ObsiLoop");
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void removed() { Config.save(); }

    @Override
    public boolean shouldPause() { return false; }
}
