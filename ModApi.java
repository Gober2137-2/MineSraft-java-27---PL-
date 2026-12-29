import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.*;

public class ModApi {
    public interface Mod {
        String getName();
        void onEnable(ModContext ctx);
    }

    public interface Action extends Runnable {}
    public interface KeyHook { void onKey(int key, int action); }
    public interface MouseHook { boolean onMouse(int button, int action, int[] target); }

    public static class ModContext {
        public Main game;
        public World world;
        public Hud hud;
        public Network net;
        public long window;
        public boolean vsync = true;
        public int renderRange = 36;

        public Map<String, Runnable> commands = new HashMap<>();
        public List<Action> tickHooks = new ArrayList<>();
        public List<Action> render3DHooks = new ArrayList<>();
        public List<Action> render2DHooks = new ArrayList<>();
        public List<KeyHook> keyHooks = new ArrayList<>();
        public List<MouseHook> mouseHooks = new ArrayList<>();

        public void registerCommand(String cmd, Runnable action) { commands.put(cmd.toLowerCase(), action); }
        public void registerCommand(String cmd, Action action) { commands.put(cmd.toLowerCase(), action); }
        public void onTick(Action a) { tickHooks.add(a); }
        public void onRender3D(Action a) { render3DHooks.add(a); }
        public void onRender2D(Action a) { render2DHooks.add(a); }
        public void onKey(KeyHook h) { keyHooks.add(h); }
        public void onMouse(MouseHook h) { mouseHooks.add(h); }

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
                ctx.log("Zaladowano: " + mod.getName());
            } catch (Exception e) {
                ctx.log("Blad " + f.getName() + ": " + e.getMessage());
            }
        }
        return loaded;
    }
}
