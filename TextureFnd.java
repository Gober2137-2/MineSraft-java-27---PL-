import org.lwjgl.BufferUtils;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;

public class TextureFnd {
    private static int[] textures = new int[15]; // 1..9 boki/calosc, 10=gora trawy, 11=gora drewna

    public static void init() {
        File f = new File("textures.fnd");
        if (!f.exists()) createDefaultFnd(f);
        loadFnd(f);
    }

    public static int getTex(int blockId, boolean isTop) {
        if (blockId == 2 && isTop) return textures[10];
        if (blockId == 4 && isTop) return textures[11];
        if (blockId >= 1 && 9 >= blockId) return textures[blockId];
        return textures[1];
    }

    private static void createDefaultFnd(File f) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(f))) {
            pw.println("# FORMAT TEKSTUR .FND (16x16 PIKSELI NA BLOK)");
            pw.println("# Kolory: G=zielony, g=ciemny zielony, B=brazowy, b=ciemny braz, L=jasny braz");
            pw.println("# S=szary, s=ciemny szary, W=bialy, Y=piaskowy, R=ceglasty, K=kora");
            Random r = new Random(42);
            // 1: Ziemia, 2: Trawa bok, 3: Kamien, 4: Drewno bok, 5: Liscie, 6: Deski, 7: Bruk, 8: Piasek, 9: Cegla, 10: Trawa gora, 11: Drewno gora
            for (int id = 1; 11 >= id; id++) {
                pw.println("BLOCK " + id);
                for (int y = 0; 16 > y; y++) {
                    StringBuilder row = new StringBuilder();
                    for (int x = 0; 16 > x; x++) {
                        row.append(genPixel(id, x, y, r));
                    }
                    pw.println(row.toString());
                }
            }
        } catch (Exception e) { System.err.println("Blad tworzenia .fnd: " + e.getMessage()); }
    }

    private static char genPixel(int id, int x, int y, Random r) {
        if (id == 1) return r.nextInt(4) == 0 ? 'b' : 'B'; // Ziemia
        if (id == 2) { // Trawa bok (postrzepiony zwis u gory)
            int drop = 2 + (x * 7 % 3);
            if (drop >= y) return (y == drop) ? 'g' : 'G';
            return r.nextInt(4) == 0 ? 'b' : 'B';
        }
        if (id == 3) return r.nextInt(5) == 0 ? 's' : 'S'; // Kamien
        if (id == 4) return (x % 3 == 0) ? 'b' : 'K'; // Kora drewna
        if (id == 5) return (x + y) % 2 == 0 ? 'g' : 'G'; // Liscie
        if (id == 6) return (y % 4 == 0) ? 'B' : 'L'; // Deski
        if (id == 7) return ((x % 4 == 0) || (y % 4 == 0)) ? 's' : 'S'; // Bruk
        if (id == 8) return r.nextInt(5) == 0 ? 'W' : 'Y'; // Piasek
        if (id == 9) return (y % 4 == 0 || (x + (y / 4) * 4) % 8 == 0) ? 'W' : 'R'; // Cegla
        if (id == 10) return r.nextInt(3) == 0 ? 'g' : 'G'; // Trawa gora
        if (id == 11) return (x == 0 || x == 15 || y == 0 || y == 15) ? 'K' : 'L'; // Drewno gora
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
                } else if (curId >= 1 && 14 >= curId && 16 > row) {
                    for (int x = 0; 16 > x && line.length() > x; x++) {
                        pixels[row][x] = charToRgb(line.charAt(x));
                    }
                    row++;
                    if (row == 16) textures[curId] = uploadTexture(pixels);
                }
            }
        } catch (Exception e) { System.err.println("Blad odczytu .fnd: " + e.getMessage()); }
    }

    private static int charToRgb(char c) {
        if (c == 'G') return 0x38B832; // Jasna zielen
        if (c == 'g') return 0x227A20; // Ciemna zielen
        if (c == 'B') return 0x85542E; // Braz
        if (c == 'b') return 0x5E3A1E; // Ciemny braz
        if (c == 'L') return 0xC2995B; // Jasne drewno/deski
        if (c == 'K') return 0x4A2E14; // Kora
        if (c == 'S') return 0x8A8A8F; // Szary
        if (c == 's') return 0x5E5E63; // Ciemny szary
        if (c == 'W') return 0xDCDCDC; // Bialy/zaprawa
        if (c == 'Y') return 0xE6D88C; // Piasek
        if (c == 'R') return 0xB53E32; // Cegla
        return 0xFF00FF;
    }

    private static int uploadTexture(int[][] pixels) {
        ByteBuffer buf = BufferUtils.createByteBuffer(16 * 16 * 4);
        for (int y = 0; 16 > y; y++)
            for (int x = 0; 16 > x; x++) {
                int rgb = pixels[y][x];
                buf.put((byte) ((rgb >> 16) & 0xFF)).put((byte) ((rgb >> 8) & 0xFF)).put((byte) (rgb & 0xFF)).put((byte) 0xFF);
            }
        buf.flip();
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST); // Ostre piksele jak w Minecrafcie!
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 16, 16, 0, GL_RGBA, GL_UNSIGNED_BYTE, buf);
        return id;
    }
}
