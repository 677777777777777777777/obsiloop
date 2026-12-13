package pl.obsiloop;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class ObsiLoop implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Config.load();
        KeyBinding gui = key("key.obsiloop.gui", GLFW.GLFW_KEY_RIGHT_SHIFT);
        KeyBinding toggle = key("key.obsiloop.toggle", GLFW.GLFW_KEY_K);
        Bot bot = new Bot();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (gui.wasPressed()) mc.setScreen(new GlassScreen(bot));
            while (toggle.wasPressed()) bot.toggle(mc);
            bot.tick(mc);
        });
        HudRenderCallback.EVENT.register((c, t) -> bot.hud(c, MinecraftClient.getInstance()));
        WorldRenderEvents.END.register(ctx -> bot.frame(MinecraftClient.getInstance()));
    }

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(name, InputUtil.Type.KEYSYM, code, "category.obsiloop"));
    }
}
