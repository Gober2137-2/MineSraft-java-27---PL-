import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.Random;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryUtil.*;

public class Main {
    public long window;
    public World world;
    public Hud hud;
    public Network net;
    public ModApi.ModContext modCtx = new ModApi.ModContext();
    public int state = 0, prevMenuState = 0, selectedBlock = 2;
    public String inputIp = "127.0.0.1", localIp = "127.0.0.1";

    public boolean creative = true, flying = false, chatOpen = false, craftOpen = false, ignoreNextChar = false;
    public String chatInput = "";
    public long lastSpaceTime = 0, lastDamageTime = 0;

    public float px = 16.0f, py = 12.0f, pz = 16.0f, velY = 0.0f, yaw = 45.0f, pitch = 20.0f;
    public float lastPx = 16.0f, lastPy = 12.0f, lastPz = 16.0f;
    public float speedMultiplier = 1.0f, worldTime = 0.35f;
    public int hp = 20;

    public int[] hotbar = {1, 2, 3, 4, 6, 9, 10, 12, 13};
    public int[] counts = {10, 10, 10, 8, 8, 8, 2, 1, 4};

    public boolean onGround = false, firstMouse = true, f2Pressed = false, escPressed = false;
    public double lastX = 400, lastY = 300;
    public int[] targetBlock = null;
    private Random rand = new Random();

    public void run(String[] args) {
        if (args.length > 0) inputIp = args[0];
        localIp = detectLocalIp();

        if (!glfwInit()) throw new IllegalStateException("Blad GLFW");
        glfwWindowHint(GLFW_RESIZABLE, GLFW_FALSE);
        window = glfwCreateWindow(800, 600, "MineSraft 3D: Java dedytion 2.0", NULL, NULL);

        glfwSetScrollCallback(window, (win, xoff, yoff) -> {
            if (state != 1 || chatOpen || craftOpen) return;
            if (yoff > 0) selectedBlock--;
            if (yoff < 0) selectedBlock++;
            if (selectedBlock < 1) selectedBlock = 9;
            if (selectedBlock > 9) selectedBlock = 1;
        });

        glfwSetCharCallback(window, (win, codepoint) -> {
            if (ignoreNextChar) { ignoreNextChar = false; return; }
            char c = (char) codepoint;
            if (state == 3) {
                if (Character.isDigit(c) || c == '.') inputIp += c;
            } else if (state == 1 && chatOpen) {
                if (c >= 32 && c <= 126) chatInput += c;
            }
        });

        glfwSetKeyCallback(window, (win, key, scancode, action, mods) -> {
            if (state == 3 && (action == GLFW_PRESS || action == GLFW_REPEAT)) {
                if (key == GLFW_KEY_BACKSPACE && inputIp.length() > 0) inputIp = inputIp.substring(0, inputIp.length() - 1);
                else if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) connectToIp();
                return;
            }

            if (state == 1) {
                for (ModApi.KeyHook kh : modCtx.keyHooks) kh.onKey(key, action);
            }

            if (state == 1 && action == GLFW_PRESS) {
                if (!chatOpen && !craftOpen && (key == GLFW_KEY_T || key == GLFW_KEY_SLASH)) {
                    chatOpen = true;
                    ignoreNextChar = true;
                    chatInput = (key == GLFW_KEY_SLASH) ? "///" : "";
                    return;
                }
                if (chatOpen) {
                    if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) {
                        executeChatOrCommand(chatInput.trim());
                        chatOpen = false;
                        chatInput = "";
                    } else if (key == GLFW_KEY_ESCAPE) {
                        chatOpen = false;
                        chatInput = "";
                    }
                    return;
                }
                if (key == GLFW_KEY_E) {
                    craftOpen = !craftOpen;
                    glfwSetInputMode(window, GLFW_CURSOR, craftOpen ? GLFW_CURSOR_NORMAL : GLFW_CURSOR_DISABLED);
                    if (!craftOpen) firstMouse = true;
                    return;
                }
                if (craftOpen) {
                    if (key == GLFW_KEY_1) craftItem(1);
                    if (key == GLFW_KEY_2) craftItem(2);
                    if (key == GLFW_KEY_3) craftItem(3);
                    if (key == GLFW_KEY_4) craftItem(4);
                    return;
                }
                if (key == GLFW_KEY_SPACE && creative) {
                    long now = System.currentTimeMillis();
                    if (now - lastSpaceTime < 300) { flying = !flying; velY = 0; }
                    lastSpaceTime = now;
                }
            }
            if (state == 1 && chatOpen && (action == GLFW_PRESS || action == GLFW_REPEAT)) {
                if (key == GLFW_KEY_BACKSPACE && chatInput.length() > 0) chatInput = chatInput.substring(0, chatInput.length() - 1);
            }
        });

        glfwSetCursorPosCallback(window, (win, xpos, ypos) -> {
            if (state != 1 || chatOpen || craftOpen) return;
            if (firstMouse) { lastX = xpos; lastY = ypos; firstMouse = false; }
            yaw += (float) (xpos - lastX) * 0.15f;
            pitch += (float) (ypos - lastY) * 0.15f;
            lastX = xpos; lastY = ypos;
            if (pitch > 89.0f) pitch = 89.0f;
            if (pitch < -89.0f) pitch = -89.0f;
        });

        glfwSetMouseButtonCallback(window, (win, button, action, mods) -> {
            if (action != GLFW_PRESS) return;
            double[] mx = new double[1], my = new double[1];
            glfwGetCursorPos(window, mx, my);

            if (state == 0 || state == 2) {
                if (button == GLFW_MOUSE_BUTTON_LEFT && mx[0] >= 260 && mx[0] <= 540) {
                    if (my[0] >= 190 && my[0] <= 240) setState(1);
                    if (my[0] >= 260 && my[0] <= 310) { net.startHost(); setState(1); }
                    if (my[0] >= 330 && my[0] <= 380) { prevMenuState = state; setState(3); }
                    if (my[0] >= 400 && my[0] <= 450) glfwSetWindowShouldClose(window, true);
                }
            } else if (state == 3) {
                if (button == GLFW_MOUSE_BUTTON_LEFT && mx[0] >= 260 && mx[0] <= 540) {
                    if (my[0] >= 310 && my[0] <= 360) connectToIp();
                    if (my[0] >= 380 && my[0] <= 430) setState(prevMenuState);
                }
            } else if (state == 1 && craftOpen && button == GLFW_MOUSE_BUTTON_LEFT) {
                if (mx[0] >= 210 && mx[0] <= 590) {
                    if (my[0] >= 195 && my[0] <= 233) craftItem(1);
                    if (my[0] >= 245 && my[0] <= 283) craftItem(2);
                    if (my[0] >= 295 && my[0] <= 333) craftItem(3);
                    if (my[0] >= 345 && my[0] <= 383) craftItem(4);
                }
            } else if (state == 1 && !chatOpen && !craftOpen) {
                for (ModApi.MouseHook mh : modCtx.mouseHooks) {
                    if (mh.onMouse(button, action, targetBlock)) return;
                }

                if (button == GLFW_MOUSE_BUTTON_LEFT) {
                    if (hitMob()) return;
                    if (targetBlock != null) {
                        int bx = targetBlock[0], by = targetBlock[1], bz = targetBlock[2];
                        int broken = world.getBlock(bx, by, bz);
                        if (!creative && broken > 0) addItemToInv(broken == 11 ? 10 : broken, 1);
                        world.setBlock(bx, by, bz, 0);
                        net.sendBlock(bx, by, bz, 0);
                    }
                } else if (button == GLFW_MOUSE_BUTTON_RIGHT) {
                    if (targetBlock != null) {
                        int bx = targetBlock[0], by = targetBlock[1], bz = targetBlock[2];
                        int clicked = world.getBlock(bx, by, bz);
                        if (clicked == 10 || clicked == 11) {
                            int nextState = (clicked == 10) ? 11 : 10;
                            world.setBlock(bx, by, bz, nextState);
                            net.sendBlock(bx, by, bz, nextState);
                            return;
                        }
                        if (clicked == 12) {
                            worldTime = 0.30f;
                            hp = 20;
                            net.addChat("[System] Przespales noc! Zdrowie odnowione.");
                            return;
                        }
                    }

                    int nx, ny, nz;
                    if (targetBlock != null) {
                        nx = targetBlock[3]; ny = targetBlock[4]; nz = targetBlock[5];
                    } else {
                        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
                        float dx = (float) (Math.sin(yr) * Math.cos(pr));
                        float dy = (float) (-Math.sin(pr));
                        float dz = (float) (-Math.cos(yr) * Math.cos(pr));
                        nx = (int) Math.floor(px + dx * 3.5f);
                        ny = (int) Math.floor(py + 1.62f + dy * 3.5f);
                        nz = (int) Math.floor(pz + dz * 3.5f);
                    }

                    int blockToPlace = hotbar[selectedBlock - 1];
                    if (!creative && counts[selectedBlock - 1] <= 0) return;
                    if (world.getBlock(nx, ny, nz) == 0) {
                        world.setBlock(nx, ny, nz, blockToPlace);
                        if (collides()) world.setBlock(nx, ny, nz, 0);
                        else {
                            if (!creative) counts[selectedBlock - 1]--;
                            net.sendBlock(nx, ny, nz, blockToPlace);
                        }
                    }
                }
            }
        });

        glfwMakeContextCurrent(window);
        GL.createCapabilities();
        glEnable(GL_DEPTH_TEST);

        TextureFnd.init();
world = new World();
net = new Network(world);
hud = new Hud();
net.addChat("[System] Wpisz ///help | Folder modow: mods/");
modCtx.game = this;
modCtx.window = window;
modCtx.world = world;
modCtx.hud = hud;
modCtx.net = net;
ModApi.loadMods(modCtx);
glfwSwapInterval(modCtx.vsync ? 1 : 0);
while (!glfwWindowShouldClose(window)) {
if (glfwGetKey(window, GLFW_KEY_ESCAPE) == GLFW_PRESS) {
if (!escPressed && !chatOpen && !craftOpen) {
if (state == 3) setState(prevMenuState);
else if (state != 0) setState(state == 1 ? 2 : 1);
escPressed = true;
}
} else escPressed = false;
if (glfwGetKey(window, GLFW_KEY_F2) == GLFW_PRESS) {
if (!f2Pressed) { takeScreenshot(); f2Pressed = true; }
} else f2Pressed = false;
worldTime = (worldTime + 0.00007f) % 1.0f;
float sun = (float) Math.max(0.18, Math.sin(worldTime * Math.PI * 2.0) * 0.5 + 0.55);
glClearColor(0.5f * sun, 0.8f * sun, 1.0f * sun, 1.0f);
if (state == 1) {
if (!chatOpen && !craftOpen) {
for (int k = 0; k < 9; k++) {
if (glfwGetKey(window, GLFW_KEY_1 + k) == GLFW_PRESS) selectedBlock = k + 1;
}
updatePhysics();
}
for (ModApi.Action a : modCtx.tickHooks) a.run();
updateMobs(sun < 0.45f);
targetBlock = world.raycast(px, py + 1.62f, pz, yaw, pitch);
net.sendPos(px, py, pz, yaw);
} else if (state == 0 || state == 3) {
yaw += 0.2f;
}
glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
glMatrixMode(GL_PROJECTION); glLoadIdentity();
float top = (float) Math.tan(Math.toRadians(35.0)) * 0.1f, aspect = 800.0f / 600.0f;
glFrustum(-top * aspect, top * aspect, -top, top, 0.1f, 180.0f);
glMatrixMode(GL_MODELVIEW); glLoadIdentity();
glRotatef(pitch, 1, 0, 0);
glRotatef(yaw, 0, 1, 0);
glTranslatef(-px, -(py + 1.62f), -pz);
world.render(state == 1 ? targetBlock : null, net, sun, px, py, pz, modCtx.render3DHooks);
hud.render(state, selectedBlock, net, inputIp, localIp, creative, flying, chatOpen, chatInput, craftOpen, hp, hotbar, counts, worldTime, modCtx);
glfwSwapBuffers(window);
glfwPollEvents();
}
if (!world.isClient) world.saveMap("world.map");
glfwDestroyWindow(window);
glfwTerminate();
}
private void addItemToInv(int id, int amount) {
for (int i = 0; i < 9; i++) {
if (hotbar[i] == id) { counts[i] += amount; return; }
}
hotbar[selectedBlock - 1] = id;
counts[selectedBlock - 1] += amount;
}
private void craftItem(int recipe) {
if (recipe == 1 && (creative || consumeItem(4, 1))) { addItemToInv(6, 4); net.addChat("[Crafting] Wytworzono: Deski x4"); }
else if (recipe == 2 && (creative || consumeItem(6, 2))) { addItemToInv(10, 1); net.addChat("[Crafting] Wytworzono: Drzwi x1"); }
else if (recipe == 3 && (creative || consumeItem(6, 3))) { addItemToInv(12, 1); net.addChat("[Crafting] Wytworzono: Lozko x1"); }
else if (recipe == 4 && (creative || consumeItem(4, 1))) { addItemToInv(13, 4); net.addChat("[Crafting] Wytworzono: Pochodnia x4"); }
else net.addChat("[Crafting] Brak surowcow w ekwipunku!");
}
private boolean consumeItem(int id, int amount) {
for (int i = 0; i < 9; i++) {
if (hotbar[i] == id && counts[i] >= amount) { counts[i] -= amount; return true; }
}
return false;
}
private boolean hitMob() {
for (int i = world.mobs.size() - 1; i >= 0; i--) {
World.Mob m = world.mobs.get(i);
float dist = (float) Math.hypot(m.x - px, m.z - pz);
if (dist < 4.0f && Math.abs(m.y - py) < 2.2f) {
m.hp -= 4;
m.x += (m.x - px) * 0.5f;
m.z += (m.z - pz) * 0.5f;
if (m.hp <= 0) {
world.mobs.remove(i);
net.addChat("[Walka] Pokonano Zombie!");
}
return true;
}
}
return false;
}
private void updateMobs(boolean isNight) {
if (creative || world.isClient) { world.mobs.clear(); return; }
if (isNight && world.mobs.size() < 8 && rand.nextInt(180) == 0) {
int mx = (int) px + rand.nextInt(32) - 16;
int mz = (int) pz + rand.nextInt(32) - 16;
for (int my = (int) py + 15; my > (int) py - 15; my--) {
if (world.isSolid(mx, my - 1, mz) && !world.isSolid(mx, my, mz)) {
world.mobs.add(new World.Mob(mx + 0.5f, my, mz + 0.5f));
break;
}
}
}
for (World.Mob m : world.mobs) {
float dx = px - m.x, dz = pz - m.z;
float dist = (float) Math.hypot(dx, dz);
if (dist > 0.8f && dist < 24.0f) {
m.yaw = (float) Math.toDegrees(Math.atan2(dx, -dz));
float nx = m.x + (dx / dist) * 0.035f;
float nz = m.z + (dz / dist) * 0.035f;
if (!world.isSolid((int) Math.floor(nx), (int) Math.floor(m.y), (int) Math.floor(nz))) {
m.x = nx; m.z = nz;
} else if (!world.isSolid((int) Math.floor(nx), (int) Math.floor(m.y + 1), (int) Math.floor(nz))) {
m.x = nx; m.z = nz; m.y += 1.0f;
}
}
if (!world.isSolid((int) Math.floor(m.x), (int) Math.floor(m.y - 0.1f), (int) Math.floor(m.z)) && m.y > -20) m.y -= 0.1f;
if (dist < 1.2f && Math.abs(m.y - py) < 1.8f && System.currentTimeMillis() - lastDamageTime > 1000) {
hp -= 2;
lastDamageTime = System.currentTimeMillis();
if (hp <= 0) {
hp = 20; px = 16; py = 12; pz = 16;
net.addChat("[Smierc] Zostales pokonany przez Zombie!");
}
}
}
}
private void saveLastPosition() { lastPx = px; lastPy = py; lastPz = pz; }
public void executeChatOrCommand(String text) {
if (text.isEmpty()) return;
if (!text.startsWith("///")) {
net.sendChat((net.isHost ? "[Host] " : "[Gracz] ") + text);
return;
}
String[] p = text.split(" ");
String cmd = p[0].toLowerCase();
if (cmd.equals("///help")) {
net.addChat("Komendy: ///gm 1|0, ///tp X Y Z, ///back, ///speed , ///time day|night, ///mapclear, ///remap @s &cmd, ///spawn, ///save, ///load, ///new, ///clear");
} else if ((cmd.equals("///gamemode") || cmd.equals("///gm")) && p.length > 1) {
if (p[1].equals("1") || p[1].equalsIgnoreCase("creative")) {
creative = true;
net.addChat("[System] Tryb gry: Creative");
} else if (p[1].equals("0") || p[1].equalsIgnoreCase("survival")) {
creative = false; flying = false; hp = 20;
net.addChat("[System] Tryb gry: Survival");
}
} else if (cmd.equals("///tp") && p.length == 4) {
try {
float newX = Float.parseFloat(p[1]), newY = Float.parseFloat(p[2]), newZ = Float.parseFloat(p[3]);
saveLastPosition();
px = newX; py = newY; pz = newZ; velY = 0;
net.addChat("[System] Teleportowano na " + px + " " + py + " " + pz);
} catch (Exception e) { net.addChat("[Blad] Uzycie: ///tp 16 12 16"); }
} else if (cmd.equals("///back")) {
float tx = px, ty = py, tz = pz;
px = lastPx; py = lastPy; pz = lastPz;
lastPx = tx; lastPy = ty; lastPz = tz; velY = 0;
net.addChat("[System] Cofnieto na: " + px + " " + py + " " + pz);
} else if (cmd.equals("///speed")) {
if (p.length > 1) {
try {
speedMultiplier = Float.parseFloat(p[1]);
net.addChat("[System] Predkosc: " + speedMultiplier + "x");
} catch (Exception e) { net.addChat("[Blad] Podaj liczbe!"); }
} else {
speedMultiplier = 1.0f;
net.addChat("[System] Predkosc: 1.0x");
}
} else if (cmd.equals("///time") && p.length > 1) {
if (p[1].equalsIgnoreCase("night")) { worldTime = 0.80f; net.addChat("[System] Ustawiono noc"); }
else { worldTime = 0.30f; net.addChat("[System] Ustawiono dzien"); }
} else if (cmd.equals("///mapclear")) {
world.blocks.clear();
world.torches.clear();
world.mobs.clear();
net.sendClearMap();
net.addChat("[System] Wyczyszczono cala mape!");
} else if (cmd.equals("///remap")) {
if (p.length >= 3 && p[1].equalsIgnoreCase("@s")) {
String rawChain = text.substring(text.indexOf("@s") + 2).trim();
String[] subCommands = rawChain.split("&&");
for (String sub : subCommands) {
sub = sub.trim();
if (sub.isEmpty()) continue;
if (sub.startsWith("&")) {
sub = "///" + sub.substring(1);
} else if (!sub.startsWith("///")) {
sub = "///" + sub;
}
net.addChat("[Remap @s] -> " + sub);
executeChatOrCommand(sub);
}
} else {
net.addChat("[Blad] Uzycie: ///remap @s &mapclear &&tp 0 0 0");
}
} else if (cmd.equals("///spawn")) {
world.mobs.add(new World.Mob(px + 3, py, pz + 3));
net.addChat("[System] Zrespiono Zombie!");
} else if (cmd.equals("///save")) {
String name = (p.length > 1) ? p[1] : "world.map";
net.addChat(world.saveMap(name) ? "[System] Zapisano mape: " + name : "[Blad] Nie udalo sie zapisac!");
} else if (cmd.equals("///load")) {
String name = (p.length > 1) ? p[1] : "world.map";
if (world.loadMap(name)) {
net.addChat("[System] Wczytano mape: " + name);
if (net.isHost) net.sendFullMap();
} else {
net.addChat("[Blad] Brak pliku: " + name);
}
} else if (cmd.equals("///new")) {
world.generate();
net.addChat("[System] Wygenerowano nowy swiat!");
if (net.isHost) net.sendFullMap();
} else if (cmd.equals("///clear")) {
net.chatHistory.clear();
} else if (modCtx.commands.containsKey(cmd)) {
modCtx.commands.get(cmd).run();
} else {
net.addChat("[Blad] Nieznana komenda. Wpisz ///help");
}
}
private void connectToIp() {
if (inputIp.trim().isEmpty()) inputIp = "127.0.0.1";
net.join(inputIp.trim());
setState(1);
}
private String detectLocalIp() {
try (DatagramSocket socket = new DatagramSocket()) {
socket.connect(InetAddress.getByName("8.8.8.8"), 10002);
return socket.getLocalAddress().getHostAddress();
} catch (Exception e) { return "127.0.0.1"; }
}
private void setState(int newState) {
state = newState;
glfwSetInputMode(window, GLFW_CURSOR, state == 1 ? GLFW_CURSOR_DISABLED : GLFW_CURSOR_NORMAL);
if (state == 1) firstMouse = true;
}
private void updatePhysics() {
float baseSpeed = flying ? 0.09f : 0.045f;
float speed = baseSpeed * speedMultiplier;
float dx = 0, dz = 0;
double rad = Math.toRadians(yaw);
if (glfwGetKey(window, GLFW_KEY_W) == GLFW_PRESS) { dx += Math.sin(rad) * speed; dz -= Math.cos(rad) * speed; }
if (glfwGetKey(window, GLFW_KEY_S) == GLFW_PRESS) { dx -= Math.sin(rad) * speed; dz += Math.cos(rad) * speed; }
if (glfwGetKey(window, GLFW_KEY_A) == GLFW_PRESS) { dx -= Math.cos(rad) * speed; dz -= Math.sin(rad) * speed; }
if (glfwGetKey(window, GLFW_KEY_D) == GLFW_PRESS) { dx += Math.cos(rad) * speed; dz += Math.sin(rad) * speed; }
if (glfwGetKey(window, GLFW_KEY_R) == GLFW_PRESS) {
saveLastPosition();
px = 16; py = 12; pz = 16; velY = 0;
}
if (flying) {
velY = 0;
if (glfwGetKey(window, GLFW_KEY_SPACE) == GLFW_PRESS) velY = speed;
if (glfwGetKey(window, GLFW_KEY_LEFT_SHIFT) == GLFW_PRESS) velY = -speed;
} else {
if (glfwGetKey(window, GLFW_KEY_SPACE) == GLFW_PRESS && onGround) { velY = 0.15f; onGround = false; }
velY -= 0.007f;
if (velY < -0.4f) velY = -0.4f;
}
px += dx; if (collides()) px -= dx;
pz += dz; if (collides()) pz -= dz;
py += velY;
if (collides()) {
py -= velY;
if (velY < 0 && !flying) onGround = true;
velY = 0;
} else if (!flying) onGround = false;
}
private boolean collides() {
for (int x = (int) Math.floor(px - 0.3f); x <= (int) Math.floor(px + 0.3f); x++)
for (int y = (int) Math.floor(py); y <= (int) Math.floor(py + 1.8f); y++)
for (int z = (int) Math.floor(pz - 0.3f); z <= (int) Math.floor(pz + 0.3f); z++)
if (world.isSolid(x, y, z)) return true;
return false;
}
private void takeScreenshot() {
glReadBuffer(GL_FRONT);
ByteBuffer buf = BufferUtils.createByteBuffer(800 * 600 * 4);
glReadPixels(0, 0, 800, 600, GL_RGBA, GL_UNSIGNED_BYTE, buf);
BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
for (int x = 0; x < 800; x++)
for (int y = 0; y < 600; y++) {
int i = (x + 800 * y) * 4;
img.setRGB(x, 599 - y, (0xFF << 24) | ((buf.get(i) & 0xFF) << 16) | ((buf.get(i + 1) & 0xFF) << 8) | (buf.get(i + 2) & 0xFF));
}
try { ImageIO.write(img, "PNG", new File("screenshot_" + System.currentTimeMillis() + ".png")); } catch (Exception ignored) {}
}
public static void main(String[] args) { new Main().run(args); }
}