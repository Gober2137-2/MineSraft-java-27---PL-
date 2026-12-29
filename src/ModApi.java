import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.*;

public class ModApi {
    public interface Mod {
        String getName();
        void onEnable(ModContext ctx);
    }

    public static class ModContext {
        public long window;
        public World world;
        public Network net;
        public int renderRange = 36;
        public boolean vsync = true;
        public Map<String, Runnable> commands = new HashMap<>();

        public void registerCommand(String name, Runnable action) {
            commands.put(name.toLowerCase(), action);
        }

        public void log(String msg) {
            if (net != null) net.addChat("[Mod] " + msg);
            System.out.println("[Mod] " + msg);
        }
    }

    public static List<Mod> loadMods(ModContext ctx) {
        List<Mod> loaded = new ArrayList<>();
        File dir = new File("mods");
        if (!dir.exists()) dir.mkdirs();

        File[] files = dir.listFiles((d, name) -> name.endsWith(".jar"));
        if (files == null) return loaded;

        for (File f : files) {
            try {
                URLClassLoader loader = new URLClassLoader(new URL[]{f.toURI().toURL()}, ModApi.class.getClassLoader());
                Class<?> cls = loader.loadClass("ModEntry");
                Mod mod = (Mod) cls.getDeclaredConstructor().newInstance();
                mod.onEnable(ctx);
                loaded.add(mod);
                ctx.log("Zaladowano mod: " + mod.getName() + " (" + f.getName() + ")");
            } catch (Exception e) {
                ctx.log("Blad ladowania " + f.getName() + ": " + e.getMessage());
            }
        }
        return loaded;
    }
}
