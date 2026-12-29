import org.lwjgl.BufferUtils;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.*;
import static org.lwjgl.opengl.GL11.*;

public class Hud {
    private Map<String, int[]> textCache = new HashMap<>();
    private int frames = 0, fps = 0;
    private long lastFpsTime = System.currentTimeMillis();

    private int[] getTex(String text, int size) {
        String key = size + "_" + text;
        if (textCache.containsKey(key)) return textCache.get(key);

        Font font = new Font("Monospaced", Font.BOLD, size);
        BufferedImage tmp = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = tmp.createGraphics();
        g2.setFont(font);
        int w = Math.max(10, g2.getFontMetrics().stringWidth(text) + 10), h = size + 14;
        g2.dispose();

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        g2 = img.createGraphics();
        g2.setFont(font);
        g2.setColor(Color.BLACK); g2.drawString(text, 5, size + 4);
        g2.setColor(Color.WHITE); g2.drawString(text, 3, size + 2);
        g2.dispose();

        ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int p = img.getRGB(x, y);
                buf.put((byte) ((p >> 16) & 0xFF)).put((byte) ((p >> 8) & 0xFF)).put((byte) (p & 0xFF)).put((byte) ((p >> 24) & 0xFF));
            }
        buf.flip();

        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, buf);

        if (textCache.size() > 150) {
            for (int[] val : textCache.values()) glDeleteTextures(val[0]);
            textCache.clear();
        }
        int[] res = new int[]{id, w, h};
        textCache.put(key, res);
        return res;
    }

    public void drawStr(String text, int size, float x, float y, boolean center) {
        if (text.isEmpty()) return;
        int[] t = getTex(text, size);
        float rx = center ? x - t[1] / 2.0f : x;
        glEnable(GL_TEXTURE_2D);
        glBindTexture(GL_TEXTURE_2D, t[0]);
        glColor4f(1, 1, 1, 1);
        glBegin(GL_QUADS);
        glTexCoord2f(0, 0); glVertex2f(rx, y); glTexCoord2f(1, 0); glVertex2f(rx + t[1], y);
        glTexCoord2f(1, 1); glVertex2f(rx + t[1], y + t[2]); glTexCoord2f(0, 1); glVertex2f(rx, y + t[2]);
        glEnd();
        glDisable(GL_TEXTURE_2D);
    }

    public void render(int state, int sel, Network net, String inputIp, String localIp, boolean creative, boolean flying, boolean chatOpen, String chatInput, boolean craftOpen, int hp, int[] hotbar, int[] counts, float worldTime, ModApi.ModContext modCtx) {
        frames++;
        long now = System.currentTimeMillis();
        if (now - lastFpsTime >= 1000) {
            fps = frames;
            frames = 0;
            lastFpsTime = now;
        }

        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glMatrixMode(GL_PROJECTION); glLoadIdentity(); glOrtho(0, 800, 600, 0, -1, 1);
        glMatrixMode(GL_MODELVIEW); glLoadIdentity();

        if (state == 1) {
            glColor3f(1, 1, 1); glLineWidth(2.0f); glBegin(GL_LINES);
            glVertex2f(390, 300); glVertex2f(410, 300); glVertex2f(400, 290); glVertex2f(400, 310);
            glEnd();

            int hour = (int) ((worldTime * 24) % 24);
            String info = "FPS: " + fps + " | " + (creative ? "CREATIVE" : "SURVIVAL HP:" + hp) + (flying ? " [LOT]" : "") + " | " + String.format("%02d:00", hour);
            drawStr(info, 14, 10, 8, false);
            drawStr(World.getBlockName(hotbar[sel - 1]) + (creative ? "" : " (" + counts[sel - 1] + ")"), 16, 400, 512, true);

            for (int i = 1; i <= 9; i++) {
                float bx = 135 + (i - 1) * 60;
                glColor4f(i == sel ? 1 : 0.2f, i == sel ? 1 : 0.2f, i == sel ? 1 : 0.2f, 0.85f);
                rect(bx - 3, 540, bx + 47, 590);
                int id = hotbar[i - 1];
                if (id > 0 && (creative || counts[i - 1] > 0)) {
                    glEnable(GL_TEXTURE_2D);
                    glBindTexture(GL_TEXTURE_2D, TextureFnd.getTex(id, false));
                    glColor3f(1, 1, 1);
                    glBegin(GL_QUADS);
                    glTexCoord2f(0, 0); glVertex2f(bx, 543); glTexCoord2f(1, 0); glVertex2f(bx + 44, 543);
                    glTexCoord2f(1, 1); glVertex2f(bx + 44, 587); glTexCoord2f(0, 1); glVertex2f(bx, 587);
                    glEnd();
                    glDisable(GL_TEXTURE_2D);
                    if (!creative) drawStr("" + counts[i - 1], 12, bx + 28, 570, false);
                }
            }

            if (craftOpen) {
                glColor4f(0, 0, 0, 0.85f); rect(180, 130, 620, 420);
                glColor3f(1, 1, 1); drawStr("CRAFTING (Klawisz E zamyka)", 18, 400, 145, true);
                drawCraftBtn(210, 195, "1: Deski (x4) <- 1x Drewno");
                drawCraftBtn(210, 245, "2: Drzwi (x1) <- 2x Deski");
                drawCraftBtn(210, 295, "3: Lozko (x1) <- 3x Deski");
                drawCraftBtn(210, 345, "4: Pochodnia (x4) <- 1x Drewno");
            }

            if (modCtx != null) {
                for (ModApi.Action a : modCtx.render2DHooks) a.run();
            }

            int cy = 480 - net.chatHistory.size() * 20;
            if (!net.chatHistory.isEmpty()) {
                glColor4f(0, 0, 0, chatOpen ? 0.55f : 0.25f);
                rect(8, cy - 4, 580, 485);
                for (String msg : net.chatHistory) {
                    drawStr(msg, 14, 14, cy, false);
                    cy += 20;
                }
            }

            if (chatOpen) {
                glColor4f(0, 0, 0, 0.80f);
                rect(8, 492, 780, 520);
                String cur = (System.currentTimeMillis() % 1000 > 500) ? "_" : "";
                drawStr("> " + chatInput + cur, 15, 14, 493, false);
            }
        } else if (state == 3) {
            glColor4f(0, 0, 0, 0.80f); rect(0, 0, 800, 600);
            drawStr("MineSraft 3D: Java dedytion 1.8", 32, 400, 90, true);
            glColor3f(1, 1, 1); rect(218, 228, 582, 282);
            glColor3f(0.12f, 0.12f, 0.15f); rect(220, 230, 580, 280);
            String cur = (System.currentTimeMillis() % 1000 > 500) ? "_" : "";
            drawStr("IP: " + inputIp + cur, 22, 400, 238, true);

            glColor3f(0.25f, 0.72f, 0.25f); rect(260, 310, 540, 360);
            drawStr("POLACZ (ENTER)", 20, 400, 320, true);
            glColor3f(0.50f, 0.50f, 0.55f); rect(260, 380, 540, 430);
            drawStr("WROC", 20, 400, 390, true);
        } else {
            glColor4f(0, 0, 0, state == 0 ? 0.75f : 0.55f); rect(0, 0, 800, 600);
            drawStr("MineSraft 3D: Java dedytion 1.8", 32, 400, 75, true);
            if (net.isHost) drawStr("Twoje IP LAN: " + localIp + (net.connected ? " (POLACZONO)" : " (Czekam...)"), 17, 400, 130, true);

            glColor3f(0.25f, 0.72f, 0.25f); rect(260, 190, 540, 240);
            drawStr(state == 0 ? "GRAJ (SINGLE)" : "WZNOW GRE", 22, 400, 200, true);
            glColor3f(0.20f, 0.55f, 0.80f); rect(260, 260, 540, 310);
            drawStr("HOSTUJ LAN (25565)", 20, 400, 270, true);
            glColor3f(0.85f, 0.55f, 0.15f); rect(260, 330, 540, 380);
            drawStr("DOLACZ LAN (WPISZ IP)", 20, 400, 340, true);
            glColor3f(0.78f, 0.25f, 0.25f); rect(260, 400, 540, 450);
            drawStr("WYJDZ", 22, 400, 410, true);
        }

        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
    }

    private void drawCraftBtn(float x, float y, String label) {
        glColor3f(0.25f, 0.25f, 0.30f); rect(x, y, x + 380, y + 38);
        drawStr(label, 15, x + 15, y + 8, false);
    }

    public void rect(float x1, float y1, float x2, float y2) {
        glBegin(GL_QUADS); glVertex2f(x1, y1); glVertex2f(x2, y1); glVertex2f(x2, y2); glVertex2f(x1, y2); glEnd();
    }
}