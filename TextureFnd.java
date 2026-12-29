import org.lwjgl.BufferUtils;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;

public class TextureFnd {
    public static int[] textures = new int[256];

    public static void init() {
        File f = new File("textures.fnd");
        if (!f.exists()) createDefaultFnd(f);
        loadFnd(f);
    }

    public static void registerCustomTexture(int id, int[][] pixels16x16) {
        if (id >= 0 && id < textures.length) {
            textures[id] = uploadTexture(pixels16x16);
        }
    }

    public static int getTex(int blockId, boolean isTop) {
        if (blockId == 2 && isTop) return textures[240];
        if (blockId == 4 && isTop) return textures[241];
        if (blockId == 11) return textures[10];
        if (blockId >= 1 && blockId < textures.length && textures[blockId] != 0) return textures[blockId];
        return textures[1];
    }

    private static void createDefaultFnd(File f) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(f))) {
            Random r = new Random(42);
            int[] ids = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 13, 240, 241};
            for (int id : ids) {
                pw.println("BLOCK " + id);
                for (int y = 0; y < 16; y++) {
                    StringBuilder row = new StringBuilder();
                    for (int x = 0; x < 16; x++) row.append(genPixel(id, x, y, r));
                    pw.println(row.toString());
                }
            }
        } catch (Exception ignored) {}
    }

    private static char genPixel(int id, int x, int y, Random r) {
        if (id == 1) return r.nextInt(4) == 0 ? 'b' : 'B';
        if (id == 2) {
            int drop = 2 + (x * 7 % 3);
            if (drop >= y) return (y == drop) ? 'g' : 'G';
            return r.nextInt(4) == 0 ? 'b' : 'B';
        }
        if (id == 3) return r.nextInt(5) == 0 ? 's' : 'S';
        if (id == 4) return (x % 3 == 0) ? 'b' : 'K';
        if (id == 5) return (x + y) % 2 == 0 ? 'g' : 'G';
        if (id == 6) return (y % 4 == 0) ? 'B' : 'L';
        if (id == 7) return ((x % 4 == 0) || (y % 4 == 0)) ? 's' : 'S';
        if (id == 8) return r.nextInt(5) == 0 ? 'W' : 'Y';
        if (id == 9) return (y % 4 == 0 || (x + (y / 4) * 4) % 8 == 0) ? 'W' : 'R';
        if (id == 10) return (x == 0 || x == 15 || y == 0 || y == 15 || (x > 3 && x < 12 && y > 2 && y < 7)) ? 'K' : (x == 12 && y == 8 ? 'Y' : 'L');
        if (id == 12) return (x < 4) ? 'W' : 'R';
        if (id == 13) return (y < 4) ? 'Y' : 'K';
        if (id == 240) return r.nextInt(3) == 0 ? 'g' : 'G';
        if (id == 241) return (x == 0 || x == 15 || y == 0 || y == 15) ? 'K' : 'L';
        return 'B';
    }

    private static void loadFnd(File f) {
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            int curId = -1, row = 0;
            int[][] pixels = new int[16][16];
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("BLOCK ")) {
                    curId = Integer.parseInt(line.substring(6).trim());
                    row = 0;
                } else if (curId >= 1 && curId < textures.length && row < 16) {
                    for (int x = 0; x < 16 && x < line.length(); x++) pixels[row][x] = charToRgb(line.charAt(x));
                    row++;
                    if (row == 16) textures[curId] = uploadTexture(pixels);
                }
            }
        } catch (Exception ignored) {}
    }

    private static int charToRgb(char c) {
        if (c == 'G') return 0x38B832;
        if (c == 'g') return 0x227A20;
        if (c == 'B') return 0x85542E;
        if (c == 'b') return 0x5E3A1E;
        if (c == 'L') return 0xC2995B;
        if (c == 'K') return 0x4A2E14;
        if (c == 'S') return 0x8A8A8F;
        if (c == 's') return 0x5E5E63;
        if (c == 'W') return 0xF0F0F0;
        if (c == 'Y') return 0xFFD700;
        if (c == 'R') return 0xC83232;
        return 0xFF00FF;
    }

    public static int uploadTexture(int[][] pixels) {
        ByteBuffer buf = BufferUtils.createByteBuffer(16 * 16 * 4);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int rgb = pixels[y][x];
                buf.put((byte) ((rgb >> 16) & 0xFF)).put((byte) ((rgb >> 8) & 0xFF)).put((byte) (rgb & 0xFF)).put((byte) 0xFF);
            }
        buf.flip();
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 16, 16, 0, GL_RGBA, GL_UNSIGNED_BYTE, buf);
        return id;
    }
}
