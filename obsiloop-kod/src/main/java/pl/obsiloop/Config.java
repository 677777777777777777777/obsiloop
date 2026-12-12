package pl.obsiloop;

import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;

public class Config {
    public static String topic = "";
    public static boolean notify = true, stopOnLow = true, smooth = true;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("obsiloop.properties");

    public static void load() {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) { p.load(r); } catch (IOException ignored) {}
        topic = p.getProperty("topic", "");
        notify = Boolean.parseBoolean(p.getProperty("notify", "true"));
        stopOnLow = Boolean.parseBoolean(p.getProperty("stopOnLow", "true"));
        smooth = Boolean.parseBoolean(p.getProperty("smooth", "true"));
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("topic", topic);
        p.setProperty("notify", "" + notify);
        p.setProperty("stopOnLow", "" + stopOnLow);
        p.setProperty("smooth", "" + smooth);
        try (Writer w = Files.newBufferedWriter(FILE)) { p.store(w, "ObsiLoop"); } catch (IOException ignored) {}
    }
}
