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
    private long window;
    private World world;
    private Hud hud;
    private Network net;
    private int state = 0, prevMenuState = 0, selectedBlock = 2;
    private String inputIp = "127.0.0.1", localIp = "127.0.0.1";

    private boolean creative = true, flying = false, chatOpen = false, ignoreNextChar = false;
    private String chatInput = "";
    private long lastSpaceTime = 0;

    private float px = 16.0f, py = 7.0f, pz = 16.0f, velY = 0.0f, yaw = 45.0f, pitch = 20.0f;
    private float lastPx = 16.0f, lastPy = 7.0f, lastPz = 16.0f;
    private float speedMultiplier = 1.0f;

    private boolean onGround = false, firstMouse = true, f2Pressed = false, escPressed = false;
    private double lastX = 400, lastY = 300;
    private int[] targetBlock = null;

    public void run(String[] args) {
        if (args.length > 0) inputIp = args[0];
        localIp = detectLocalIp();

        if (!glfwInit()) throw new IllegalStateException("Blad GLFW");
        glfwWindowHint(GLFW_RESIZABLE, GLFW_FALSE);
        window = glfwCreateWindow(800, 600, "MineSraft 3D", NULL, NULL);

        glfwSetScrollCallback(window, (win, xoff, yoff) -> {
            if (state != 1 || chatOpen) return;
            if (yoff > 0) selectedBlock--;
            if (yoff < 0) selectedBlock++;
            if (selectedBlock < 1) selectedBlock = 9;
            if (selectedBlock > 9) selectedBlock = 1;
        });

        glfwSetCharCallback(window, (win, codepoint) -> {
            if (ignoreNextChar) {
                ignoreNextChar = false;
                return;
            }
            char c = (char) codepoint;
            if (state == 3) {
                if ((Character.isDigit(c) || c == '.') && inputIp.length() < 15) inputIp += c;
            } else if (state == 1 && chatOpen) {
                if (c >= 32 && c <= 126 && chatInput.length() < 120) chatInput += c;
            }
        });

        glfwSetKeyCallback(window, (win, key, scancode, action, mods) -> {
            if (state == 3 && (action == GLFW_PRESS || action == GLFW_REPEAT)) {
                if (key == GLFW_KEY_BACKSPACE && inputIp.length() > 0) {
                    inputIp = inputIp.substring(0, inputIp.length() - 1);
                } else if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) {
                    connectToIp();
                }
                return;
            }

            if (state == 1 && action == GLFW_PRESS) {
                if (!chatOpen && (key == GLFW_KEY_T || key == GLFW_KEY_SLASH)) {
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
                if (key == GLFW_KEY_SPACE && creative) {
                    long now = System.currentTimeMillis();
                    if (now - lastSpaceTime < 300) {
                        flying = !flying;
                        velY = 0;
                    }
                    lastSpaceTime = now;
                }
            }
            if (state == 1 && chatOpen && (action == GLFW_PRESS || action == GLFW_REPEAT)) {
                if (key == GLFW_KEY_BACKSPACE && chatInput.length() > 0) {
                    chatInput = chatInput.substring(0, chatInput.length() - 1);
                }
            }
        });

        glfwSetCursorPosCallback(window, (win, xpos, ypos) -> {
            if (state != 1 || chatOpen) return;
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
            } else if (state == 1 && !chatOpen && targetBlock != null) {
                if (button == GLFW_MOUSE_BUTTON_LEFT) {
                    int bx = targetBlock[0], by = targetBlock[1], bz = targetBlock[2];
                    world.blocks[bx][by][bz] = 0;
                    net.sendBlock(bx, by, bz, 0);
                } else if (button == GLFW_MOUSE_BUTTON_RIGHT) {
                    int nx = targetBlock[3], ny = targetBlock[4], nz = targetBlock[5];
                    if (nx >= 0 && world.WX > nx && ny >= 0 && world.WY > ny && nz >= 0 && world.WZ > nz) {
                        world.blocks[nx][ny][nz] = selectedBlock;
                        if (collides()) world.blocks[nx][ny][nz] = 0;
                        else net.sendBlock(nx, ny, nz, selectedBlock);
                    }
                }
            }
        });

        glfwMakeContextCurrent(window);
        glfwSwapInterval(1);
        GL.createCapabilities();
        glEnable(GL_DEPTH_TEST);
        glClearColor(0.5f, 0.8f, 1.0f, 0.0f);

        world = new World();
        net = new Network(world);
        hud = new Hud();
        net.addChat("[System] Wpisz ///help na czacie (klawisz / lub T)");

        while (!glfwWindowShouldClose(window)) {
            if (glfwGetKey(window, GLFW_KEY_ESCAPE) == GLFW_PRESS) {
                if (!escPressed && !chatOpen) {
                    if (state == 3) setState(prevMenuState);
                    else if (state != 0) setState(state == 1 ? 2 : 1);
                    escPressed = true;
                }
            } else escPressed = false;

            if (glfwGetKey(window, GLFW_KEY_F2) == GLFW_PRESS) {
                if (!f2Pressed) { takeScreenshot(); f2Pressed = true; }
            } else f2Pressed = false;

            if (state == 1) {
                if (!chatOpen) {
                    for (int k = 0; 9 > k; k++) {
                        if (glfwGetKey(window, GLFW_KEY_1 + k) == GLFW_PRESS) selectedBlock = k + 1;
                    }
                    updatePhysics();
                }
                targetBlock = world.raycast(px, py + 1.62f, pz, yaw, pitch);
                net.sendPos(px, py, pz, yaw);
            } else if (state == 0 || state == 3) {
                yaw += 0.2f;
            }

            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            glMatrixMode(GL_PROJECTION); glLoadIdentity();
            float top = (float) Math.tan(Math.toRadians(35.0)) * 0.1f, aspect = 800.0f / 600.0f;
            glFrustum(-top * aspect, top * aspect, -top, top, 0.1f, 100.0f);
            glMatrixMode(GL_MODELVIEW); glLoadIdentity();

            glRotatef(pitch, 1, 0, 0);
            glRotatef(yaw, 0, 1, 0);
            glTranslatef(-px, -(py + 1.62f), -pz);

            world.render(state == 1 ? targetBlock : null, net);
            hud.render(state, selectedBlock, net, inputIp, localIp, creative, flying, chatOpen, chatInput);

            glfwSwapBuffers(window);
            glfwPollEvents();
        }
        glfwDestroyWindow(window);
        glfwTerminate();
    }

    private void saveLastPosition() {
        lastPx = px;
        lastPy = py;
        lastPz = pz;
    }

    private void executeChatOrCommand(String text) {
        if (text.isEmpty()) return;
        if (!text.startsWith("///")) {
            net.sendChat((net.isHost ? "[Host] " : "[Gracz] ") + text);
            return;
        }
        String[] p = text.split(" ");
        String cmd = p[0].toLowerCase();
        if (cmd.equals("///help")) {
            net.addChat("Komendy: ///gm 1|0, ///tp X Y Z, ///back, ///speed [1-10], ///time day|night, ///fill all id:1,2, ///save, ///load, ///new, ///clear");
        } else if ((cmd.equals("///gamemode") || cmd.equals("///gm")) && p.length > 1) {
            if (p[1].equals("1") || p[1].equalsIgnoreCase("creative")) {
                creative = true;
                net.addChat("[System] Tryb gry: Creative (2x Spacja = lot)");
            } else if (p[1].equals("0") || p[1].equalsIgnoreCase("survival")) {
                creative = false; flying = false;
                net.addChat("[System] Tryb gry: Survival");
            }
        } else if (cmd.equals("///tp") && p.length == 4) {
            try {
                float newX = Float.parseFloat(p[1]);
                float newY = Float.parseFloat(p[2]);
float newZ = Float.parseFloat(p[3]);
saveLastPosition();
px = newX; py = newY; pz = newZ;
velY = 0;
net.addChat("[System] Teleportowano na " + px + " " + py + " " + pz);
} catch (Exception e) { net.addChat("[Blad] Uzycie: ///tp 16 10 16"); }
} else if (cmd.equals("///back")) {
float tempX = px, tempY = py, tempZ = pz;
px = lastPx; py = lastPy; pz = lastPz;
lastPx = tempX; lastPy = tempY; lastPz = tempZ;
velY = 0;
net.addChat("[System] Cofnieto na: " + px + " " + py + " " + pz);
} else if (cmd.equals("///speed")) {
if (p.length > 1) {
try {
float s = Float.parseFloat(p[1]);
if (s >= 0.1f && s <= 10.0f) {
speedMultiplier = s;
net.addChat("[System] Predkosc ustawiona na: " + speedMultiplier + "x");
} else {
net.addChat("[Blad] Podaj wartosc od 0.1 do 10");
}
} catch (Exception e) { net.addChat("[Blad] Uzycie: ///speed [1-10]"); }
} else {
speedMultiplier = 1.0f;
net.addChat("[System] Zresetowano predkosc do 1.0x");
}
} else if (cmd.equals("///time") && p.length > 1) {
if (p[1].equalsIgnoreCase("night")) {
glClearColor(0.05f, 0.06f, 0.15f, 0);
net.addChat("[System] Ustawiono noc");
} else {
glClearColor(0.5f, 0.8f, 1.0f, 0);
net.addChat("[System] Ustawiono dzien");
}
} else if (cmd.equals("///fill")) {
try {
Random fillRand = new Random();
int x1 = 0, y1 = 0, z1 = 0, x2 = world.WX - 1, y2 = world.WY - 1, z2 = world.WZ - 1;
String idArg = "";
if (p.length >= 3 && p[1].equalsIgnoreCase("all")) {
idArg = p[2];
} else if (p.length >= 8) {
x1 = Math.max(0, Math.min(world.WX - 1, Integer.parseInt(p[1])));
y1 = Math.max(0, Math.min(world.WY - 1, Integer.parseInt(p[2])));
z1 = Math.max(0, Math.min(world.WZ - 1, Integer.parseInt(p[3])));
x2 = Math.max(0, Math.min(world.WX - 1, Integer.parseInt(p[4])));
y2 = Math.max(0, Math.min(world.WY - 1, Integer.parseInt(p[5])));
z2 = Math.max(0, Math.min(world.WZ - 1, Integer.parseInt(p[6])));
idArg = p[7];
} else {
net.addChat("[Blad] Uzycie: ///fill all id:1,2,3 lub ///fill x1 y1 z1 x2 y2 z2 id:1,2");
return;
}
if (idArg.toLowerCase().startsWith("id:")) idArg = idArg.substring(3);
String[] idTokens = idArg.split(",");
int[] ids = new int[idTokens.length];
for (int i = 0; i < idTokens.length; i++) {
ids[i] = Integer.parseInt(idTokens[i].trim());
if (0 > ids[i] || ids[i] > 9) ids[i] = 0;
}
int minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
int minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
int minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
for (int x = minX; maxX >= x; x++) {
for (int y = minY; maxY >= y; y++) {
for (int z = minZ; maxZ >= z; z++) {
world.blocks[x][y][z] = ids[fillRand.nextInt(ids.length)];
}
}
}
if (net.isHost) net.sendFullMap();
net.addChat("[System] Wypelniono obszar blokami (" + idArg + ")");
} catch (Exception e) {
net.addChat("[Blad] Niepoprawna skladnia ///fill!");
}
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
float baseSpeed = flying ? 0.14f : 0.08f;
float speed = baseSpeed * speedMultiplier;
float dx = 0, dz = 0;
double rad = Math.toRadians(yaw);
if (glfwGetKey(window, GLFW_KEY_W) == GLFW_PRESS) { dx += Math.sin(rad) * speed; dz -= Math.cos(rad) * speed; }
if (glfwGetKey(window, GLFW_KEY_S) == GLFW_PRESS) { dx -= Math.sin(rad) * speed; dz += Math.cos(rad) * speed; }
if (glfwGetKey(window, GLFW_KEY_A) == GLFW_PRESS) { dx -= Math.cos(rad) * speed; dz -= Math.sin(rad) * speed; }
if (glfwGetKey(window, GLFW_KEY_D) == GLFW_PRESS) { dx += Math.cos(rad) * speed; dz += Math.sin(rad) * speed; }
if (glfwGetKey(window, GLFW_KEY_R) == GLFW_PRESS) {
saveLastPosition();
px = 16; py = 8; pz = 16; velY = 0;
}
if (flying) {
velY = 0;
if (glfwGetKey(window, GLFW_KEY_SPACE) == GLFW_PRESS) velY = speed;
if (glfwGetKey(window, GLFW_KEY_LEFT_SHIFT) == GLFW_PRESS) velY = -speed;
} else {
if (glfwGetKey(window, GLFW_KEY_SPACE) == GLFW_PRESS && onGround) { velY = 0.16f; onGround = false; }
velY -= 0.008f;
if (-0.4f > velY) velY = -0.4f;
}
px += dx; if (collides()) px -= dx;
pz += dz; if (collides()) pz -= dz;
py += velY;
if (collides()) {
py -= velY;
if (0 > velY && !flying) onGround = true;
velY = 0;
} else if (!flying) onGround = false;
}
private boolean collides() {
for (int x = (int) Math.floor(px - 0.3f); (int) Math.floor(px + 0.3f) >= x; x++)
for (int y = (int) Math.floor(py); (int) Math.floor(py + 1.8f) >= y; y++)
for (int z = (int) Math.floor(pz - 0.3f); (int) Math.floor(pz + 0.3f) >= z; z++)
if (world.isSolid(x, y, z)) return true;
return false;
}
private void takeScreenshot() {
glReadBuffer(GL_FRONT);
ByteBuffer buf = BufferUtils.createByteBuffer(800 * 600 * 4);
glReadPixels(0, 0, 800, 600, GL_RGBA, GL_UNSIGNED_BYTE, buf);
BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
for (int x = 0; 800 > x; x++)
for (int y = 0; 600 > y; y++) {
int i = (x + 800 * y) * 4;
img.setRGB(x, 599 - y, (0xFF << 24) | ((buf.get(i) & 0xFF) << 16) | ((buf.get(i + 1) & 0xFF) << 8) | (buf.get(i + 2) & 0xFF));
}
try { ImageIO.write(img, "PNG", new File("screenshot_" + System.currentTimeMillis() + ".png")); } catch (Exception ignored) {}
}
public static void main(String[] args) { new Main().run(args); }
}