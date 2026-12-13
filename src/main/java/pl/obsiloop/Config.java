package pl.obsiloop;

import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;

public class Config {
    public static String topic = "";
    public static boolean notify = true, stopOnLow = true, smooth = true;
    public static boolean blur = true, shadow = true, outline = true, dynamic = true, dim = false;
    public static boolean ahPrice = false;
    public static String minPrice = "";
    public static int accent = 0;
    public static boolean sellOn = false, effects = true;
    public static String amount = "64", price = "";
    public static float scale = 1f, opacity = 0.45f;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("obsiloop.properties");

    public static void load() {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) { p.load(r); } catch (IOException ignored) {}
        topic = p.getProperty("topic", "");
        notify = Boolean.parseBoolean(p.getProperty("notify", "true"));
        stopOnLow = Boolean.parseBoolean(p.getProperty("stopOnLow", "true"));
        smooth = bool(p, "smooth", true);
        blur = bool(p, "blur", true);
        shadow = bool(p, "shadow", true);
        outline = bool(p, "outline", true);
        dynamic = bool(p, "dynamic", true);
        dim = bool(p, "dim", false);
        ahPrice = bool(p, "ahPrice", false);
        minPrice = p.getProperty("minPrice", "");
        sellOn = bool(p, "sellOn", false);
        effects = bool(p, "effects", true);
        amount = p.getProperty("amount", "64");
        price = p.getProperty("price", "");
        try {
            accent = Math.floorMod(Integer.parseInt(p.getProperty("accent", "0")), 5);
            scale = Math.clamp(Float.parseFloat(p.getProperty("scale", "1")), 0.6f, 1.4f);
            opacity = Math.clamp(Float.parseFloat(p.getProperty("opacity", "0.45")), 0f, 1f);
        } catch (NumberFormatException ignored) {}
    }

    private static boolean bool(Properties p, String key, boolean def) {
        return Boolean.parseBoolean(p.getProperty(key, "" + def));
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("topic", topic);
        p.setProperty("notify", "" + notify);
        p.setProperty("stopOnLow", "" + stopOnLow);
        p.setProperty("smooth", "" + smooth);
        p.setProperty("blur", "" + blur);
        p.setProperty("shadow", "" + shadow);
        p.setProperty("outline", "" + outline);
        p.setProperty("dynamic", "" + dynamic);
        p.setProperty("dim", "" + dim);
        p.setProperty("ahPrice", "" + ahPrice);
        p.setProperty("minPrice", minPrice);
        p.setProperty("sellOn", "" + sellOn);
        p.setProperty("effects", "" + effects);
        p.setProperty("amount", amount);
        p.setProperty("price", price);
        p.setProperty("accent", "" + accent);
        p.setProperty("scale", "" + scale);
        p.setProperty("opacity", "" + opacity);
        try (Writer w = Files.newBufferedWriter(FILE)) { p.store(w, "ObsiLoop"); } catch (IOException ignored) {}
    }
}
