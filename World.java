import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static org.lwjgl.opengl.GL11.*;

public class World {
    public final int WX = 64, WY = 32, WZ = 64;
    public int renderRange = 36;
    public boolean isClient = false;
    public Map<Long, Integer> blocks = new ConcurrentHashMap<>();
    public Set<Long> generatedChunks = ConcurrentHashMap.newKeySet();
    public List<int[]> torches = new CopyOnWriteArrayList<>();
    public List<Mob> mobs = new CopyOnWriteArrayList<>();
    private int lastTex = -1;

    public static Map<Integer, String> customNames = new ConcurrentHashMap<>();
    public static Set<Integer> nonSolidBlocks = ConcurrentHashMap.newKeySet();
    public static Set<Integer> transparentBlocks = ConcurrentHashMap.newKeySet();

    static {
        nonSolidBlocks.addAll(Arrays.asList(0, 11, 13));
        transparentBlocks.addAll(Arrays.asList(0, 10, 11, 12, 13));
    }

    public static class Mob {
        public float x, y, z, yaw, hp = 10;
        public long lastHit = 0;
        public Mob(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }
    }

    public World() {
        if (!loadMap("world.map")) generate();
    }

    public static long key(int x, int y, int z) {
        return ((x & 0x1FFFFFL) << 42) | ((y & 0xFFFFFL) << 21) | (z & 0x1FFFFFL);
    }

    public static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
    }

    public int getBlock(int x, int y, int z) {
        return blocks.getOrDefault(key(x, y, z), 0);
    }

    public void setBlock(int x, int y, int z, int id) {
        long k = key(x, y, z);
        int prev = blocks.getOrDefault(k, 0);
        if (prev == 13) torches.removeIf(t -> t[0] == x && t[1] == y && t[2] == z);
        if (id == 0) blocks.remove(k);
        else {
            blocks.put(k, id);
            if (id == 13 && prev != 13) torches.add(new int[]{x, y, z});
        }
    }

    public void generate() {
        blocks.clear();
        generatedChunks.clear();
        torches.clear();
        mobs.clear();
        ensureChunksAround(16, 16);
    }

    public void ensureChunksAround(float px, float pz) {
        if (isClient) return;
        int pcx = Math.floorDiv((int) Math.floor(px), 16);
        int pcz = Math.floorDiv((int) Math.floor(pz), 16);
        int radius = 3;

        for (int cx = pcx - radius; cx <= pcx + radius; cx++) {
            for (int cz = pcz - radius; cz <= pcz + radius; cz++) {
                long ck = chunkKey(cx, cz);
                if (!generatedChunks.contains(ck)) {
                    generatedChunks.add(ck);
                    generateChunk(cx, cz);
                }
            }
        }
    }

    private void generateChunk(int cx, int cz) {
        int startX = cx * 16;
        int startZ = cz * 16;
        Random rand = new Random(cx * 341873128712L + cz * 132897987541L + 12345L);

        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = startX + lx;
                int z = startZ + lz;
                double n1 = Math.sin(x * 0.12) * 2.5 + Math.cos(z * 0.12) * 2.5;
                double n2 = Math.sin((x + z) * 0.05) * 2.0;
                int h = 5 + (int) Math.round(n1 + n2);
                if (h < 2) h = 2;

                for (int y = 0; y < h; y++) {
                    if (y == h - 1) setBlock(x, y, z, 2);
                    else if (y == 0) setBlock(x, y, z, 3);
                    else if (y < h - 3) setBlock(x, y, z, 3);
                    else setBlock(x, y, z, 1);
                }

                if (lx >= 2 && lx <= 13 && lz >= 2 && lz <= 13 && (Math.abs(x - 16) > 4 || Math.abs(z - 16) > 4)) {
                    if (rand.nextInt(42) == 0) placeTree(x, h, z);
                }
            }
        }
    }

    public boolean saveMap(String fileName) {
        if (!fileName.endsWith(".map")) fileName += ".map";
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(fileName)))) {
            out.writeInt(0x4D415034);
            out.writeInt(generatedChunks.size());
            for (long ck : generatedChunks) out.writeLong(ck);
            out.writeInt(blocks.size());
            for (Map.Entry<Long, Integer> e : blocks.entrySet()) {
                out.writeLong(e.getKey());
                out.writeInt(e.getValue());
            }
            return true;
        } catch (Exception e) { return false; }
    }

    public boolean loadMap(String fileName) {
        if (!fileName.endsWith(".map")) fileName += ".map";
        File f = new File(fileName);
        if (!f.exists()) return false;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            int magic = in.readInt();
            if (magic != 0x4D415034) return false;
            blocks.clear();
            generatedChunks.clear();
            torches.clear();
            int chunkCount = in.readInt();
            for (int i = 0; i < chunkCount; i++) generatedChunks.add(in.readLong());
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                long k = in.readLong();
                int id = in.readInt();
                blocks.put(k, id);
                if (id == 13) {
                    int x = (int) ((k >> 42) & 0x1FFFFFL); if ((x & 0x100000) != 0) x |= ~0x1FFFFF;
                    int y = (int) ((k >> 21) & 0xFFFFFL);  if ((y & 0x80000) != 0)  y |= ~0xFFFFF;
                    int z = (int) (k & 0x1FFFFFL);         if ((z & 0x100000) != 0) z |= ~0x1FFFFF;
                    torches.add(new int[]{x, y, z});
                }
            }
            return true;
        } catch (Exception e) { return false; }
    }

    private void placeTree(int tx, int ty, int tz) {
        for (int y = 0; y < 4; y++) setBlock(tx, ty + y, tz, 4);
        for (int lx = tx - 2; lx <= tx + 2; lx++)
            for (int lz = tz - 2; lz <= tz + 2; lz++)
                for (int ly = ty + 2; ly <= ty + 4; ly++) {
                    if (Math.abs(lx - tx) == 2 && Math.abs(lz - tz) == 2 && ly == ty + 4) continue;
                    if (getBlock(lx, ly, lz) == 0) setBlock(lx, ly, lz, 5);
                }
    }

    public boolean isSolid(int x, int y, int z) {
        return !nonSolidBlocks.contains(getBlock(x, y, z));
    }

    public boolean isOpaque(int x, int y, int z) {
        return !transparentBlocks.contains(getBlock(x, y, z));
    }

    public int[] raycast(float px, float py, float pz, float yaw, float pitch) {
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        float dx = (float) (Math.sin(yr) * Math.cos(pr));
        float dy = (float) (-Math.sin(pr));
        float dz = (float) (-Math.cos(yr) * Math.cos(pr));

        int prevX = (int) Math.floor(px), prevY = (int) Math.floor(py), prevZ = (int) Math.floor(pz);
        for (float d = 0.0f; d < 32.0f; d += 0.08f) {
            int bx = (int) Math.floor(px + dx * d), by = (int) Math.floor(py + dy * d), bz = (int) Math.floor(pz + dz * d);
            int b = getBlock(bx, by, bz);
            if (b != 0 && b != 14) {
                return new int[]{bx, by, bz, prevX, prevY, prevZ};
            }
            prevX = bx; prevY = by; prevZ = bz;
        }
        return null;
    }

    public static String getBlockName(int t) {
        if (customNames.containsKey(t)) return customNames.get(t);
        String[] names = {"", "Ziemia", "Trawa", "Kamien", "Drewno", "Liscie", "Deski", "Bruk", "Piasek", "Cegla", "Drzwi", "Drzwi (otw)", "Lozko", "Pochodnia"};
        return (t >= 1 && t < names.length) ? names[t] : "Blok #" + t;
    }

    private float getLightAt(int x, int y, int z, float sunLight) {
        if (torches.isEmpty() || sunLight >= 0.98f) return sunLight;
        float best = sunLight;
        for (int[] t : torches) {
            int dx = Math.abs(t[0] - x);
            if (dx > 6) continue;
            int dy = Math.abs(t[1] - y);
            if (dy > 6) continue;
            int dz = Math.abs(t[2] - z);
            if (dz > 6) continue;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float l = 1.0f - dist / 6.5f;
            if (l > best) best = l;
        }
        return Math.min(1.0f, best);
    }

    private void bindTex(int texId) {
        if (lastTex != texId) {
            glBindTexture(GL_TEXTURE_2D, texId);
            lastTex = texId;
        }
    }

    public void render(int[] target, Network net, float sunLight, float camX, float camY, float camZ, List<ModApi.Action> render3DHooks) {
        ensureChunksAround(camX, camZ);

        glEnable(GL_TEXTURE_2D);
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(1.0f, 1.0f);
        lastTex = -1;

        int cx = (int) Math.floor(camX), cy = (int) Math.floor(camY), cz = (int) Math.floor(camZ);
        int range = renderRange;

        for (Map.Entry<Long, Integer> entry : blocks.entrySet()) {
            long k = entry.getKey();
            int x = (int) ((k >> 42) & 0x1FFFFFL); if ((x & 0x100000) != 0) x |= ~0x1FFFFF;
            if (Math.abs(x - cx) > range) continue;
            int y = (int) ((k >> 21) & 0xFFFFFL);  if ((y & 0x80000) != 0)  y |= ~0xFFFFF;
            if (Math.abs(y - cy) > range) continue;
            int z = (int) (k & 0x1FFFFFL);         if ((z & 0x100000) != 0) z |= ~0x1FFFFF;
            if (Math.abs(z - cz) > range) continue;

            int t = entry.getValue();
            if (t == 14) continue;

            boolean topOpen = !isOpaque(x, y + 1, z);
            boolean botOpen = !isOpaque(x, y - 1, z);
            boolean fOpen = !isOpaque(x, y, z + 1);
            boolean bOpen = !isOpaque(x, y, z - 1);
            boolean rOpen = !isOpaque(x + 1, y, z);
            boolean lOpen = !isOpaque(x - 1, y, z);

if (!transparentBlocks.contains(t) && !topOpen && !botOpen && !fOpen && !bOpen && !rOpen && !lOpen) continue;
float light = (t == 13) ? 1.0f : getLightAt(x, y, z, sunLight);
if (t == 10 || t == 11) {
bindTex(TextureFnd.getTex(t, false));
if (t == 10) renderBoxCustom(x, y, z + 0.4f, x + 1, y + 1, z + 0.6f, light, 1f);
else renderBoxCustom(x, y, z, x + 0.2f, y + 1, z + 1, light, 1f);
continue;
}
if (t == 12) {
bindTex(TextureFnd.getTex(t, false));
renderBoxCustom(x, y, z, x + 1, y + 0.55f, z + 1, light, 1f);
continue;
}
if (t == 13) {
bindTex(TextureFnd.getTex(t, false));
renderBoxCustom(x + 0.42f, y, z + 0.42f, x + 0.58f, y + 0.75f, z + 0.58f, 1.0f, 1f);
continue;
}
if (topOpen) {
bindTex(TextureFnd.getTex(t, true));
glColor3f(light, light, light);
glBegin(GL_QUADS);
glTexCoord2f(0, 0); glVertex3f(x, y + 1, z);
glTexCoord2f(0, 1); glVertex3f(x, y + 1, z + 1);
glTexCoord2f(1, 1); glVertex3f(x + 1, y + 1, z + 1);
glTexCoord2f(1, 0); glVertex3f(x + 1, y + 1, z);
glEnd();
}
if (botOpen) {
bindTex(TextureFnd.getTex(t == 2 ? 1 : t, false));
glColor3f(0.65f * light, 0.65f * light, 0.65f * light);
glBegin(GL_QUADS);
glTexCoord2f(0, 0); glVertex3f(x, y, z);
glTexCoord2f(1, 0); glVertex3f(x + 1, y, z);
glTexCoord2f(1, 1); glVertex3f(x + 1, y, z + 1);
glTexCoord2f(0, 1); glVertex3f(x, y, z + 1);
glEnd();
}
bindTex(TextureFnd.getTex(t, false));
if (fOpen) drawTexSide(x, y, z + 1, x + 1, z + 1, 0.95f * light);
if (bOpen) drawTexSide(x + 1, y, z, x, z, 0.80f * light);
if (rOpen) drawTexSide(x + 1, y, z + 1, x + 1, z, 0.88f * light);
if (lOpen) drawTexSide(x, y, z, x, z + 1, 0.88f * light);
}
glEnable(GL_BLEND);
glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
bindTex(TextureFnd.getTex(14, true));
for (Map.Entry<Long, Integer> entry : blocks.entrySet()) {
if (entry.getValue() != 14) continue;
long k = entry.getKey();
int x = (int) ((k >> 42) & 0x1FFFFFL); if ((x & 0x100000) != 0) x |= ~0x1FFFFF;
if (Math.abs(x - cx) > range) continue;
int y = (int) ((k >> 21) & 0xFFFFFL);  if ((y & 0x80000) != 0)  y |= ~0xFFFFF;
if (Math.abs(y - cy) > range) continue;
int z = (int) (k & 0x1FFFFFL);         if ((z & 0x100000) != 0) z |= ~0x1FFFFF;
if (Math.abs(z - cz) > range) continue;
if (getBlock(x, y + 1, z) != 14 && !isOpaque(x, y + 1, z)) {
glColor4f(sunLight, sunLight, sunLight, 0.72f);
glBegin(GL_QUADS);
glTexCoord2f(0, 0); glVertex3f(x, y + 0.88f, z);
glTexCoord2f(0, 1); glVertex3f(x, y + 0.88f, z + 1);
glTexCoord2f(1, 1); glVertex3f(x + 1, y + 0.88f, z + 1);
glTexCoord2f(1, 0); glVertex3f(x + 1, y + 0.88f, z);
glEnd();
}
}
glDisable(GL_BLEND);
glDisable(GL_POLYGON_OFFSET_FILL);
glDisable(GL_TEXTURE_2D);
if (render3DHooks != null) {
for (ModApi.Action a : render3DHooks) a.run();
}
if (target != null) {
glColor3f(1, 1, 1); glLineWidth(3.0f); glBegin(GL_LINES);
drawBoxLines(target[0] - 0.004f, target[1] - 0.004f, target[2] - 0.004f, target[0] + 1.004f, target[1] + 1.004f, target[2] + 1.004f);
glEnd();
}
if (net != null && net.connected) renderHumanoid(net.otherX, net.otherY, net.otherZ, net.otherYaw, 0.10f, 0.65f, 0.75f);
for (Mob m : mobs) renderHumanoid(m.x, m.y, m.z, m.yaw, 0.25f, 0.65f, 0.20f);
}
private void renderBoxCustom(float x0, float y0, float z0, float x1, float y1, float z1, float l, float a) {
glColor4f(l, l, l, a);
glBegin(GL_QUADS);
glTexCoord2f(0, 0); glVertex3f(x0, y1, z0); glTexCoord2f(0, 1); glVertex3f(x0, y1, z1);
glTexCoord2f(1, 1); glVertex3f(x1, y1, z1); glTexCoord2f(1, 0); glVertex3f(x1, y1, z0);
glTexCoord2f(0, 1); glVertex3f(x0, y0, z1); glTexCoord2f(1, 1); glVertex3f(x1, y0, z1);
glTexCoord2f(1, 0); glVertex3f(x1, y1, z1); glTexCoord2f(0, 0); glVertex3f(x0, y1, z1);
glTexCoord2f(0, 1); glVertex3f(x1, y0, z0); glTexCoord2f(1, 1); glVertex3f(x0, y0, z0);
glTexCoord2f(1, 0); glVertex3f(x0, y1, z0); glTexCoord2f(0, 0); glVertex3f(x1, y1, z0);
glTexCoord2f(0, 1); glVertex3f(x1, y0, z1); glTexCoord2f(1, 1); glVertex3f(x1, y0, z0);
glTexCoord2f(1, 0); glVertex3f(x1, y1, z0); glTexCoord2f(0, 0); glVertex3f(x1, y1, z1);
glTexCoord2f(0, 1); glVertex3f(x0, y0, z0); glTexCoord2f(1, 1); glVertex3f(x0, y0, z1);
glTexCoord2f(1, 0); glVertex3f(x0, y1, z1); glTexCoord2f(0, 0); glVertex3f(x0, y1, z0);
glEnd();
}
private void drawTexSide(float x1, float y, float z1, float x2, float z2, float shade) {
glColor3f(shade, shade, shade);
glBegin(GL_QUADS);
glTexCoord2f(0, 1); glVertex3f(x1, y, z1);
glTexCoord2f(1, 1); glVertex3f(x2, y, z2);
glTexCoord2f(1, 0); glVertex3f(x2, y + 1, z2);
glTexCoord2f(0, 0); glVertex3f(x1, y + 1, z1);
glEnd();
}
private void renderHumanoid(float x, float y, float z, float yaw, float sr, float sg, float sb) {
glPushMatrix(); glTranslatef(x, y, z); glRotatef(-yaw, 0, 1, 0);
glBegin(GL_QUADS);
drawBox(-0.22f, 0.0f, -0.12f, 0.22f, 0.7f, 0.12f, 0.15f, 0.20f, 0.65f);
drawBox(-0.24f, 0.7f, -0.14f, 0.24f, 1.35f, 0.14f, sr, sg, sb);
drawBox(-0.22f, 1.35f, -0.22f, 0.22f, 1.80f, 0.22f, 0.45f, 0.75f, 0.40f);
glEnd(); glPopMatrix();
}
private void drawBox(float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b) {
glColor3f(r, g, b); glVertex3f(x0, y1, z0); glVertex3f(x0, y1, z1); glVertex3f(x1, y1, z1); glVertex3f(x1, y1, z0);
glColor3f(r * 0.8f, g * 0.8f, b * 0.8f);
glVertex3f(x0, y0, z1); glVertex3f(x1, y0, z1); glVertex3f(x1, y1, z1); glVertex3f(x0, y1, z1);
glVertex3f(x1, y0, z0); glVertex3f(x0, y0, z0); glVertex3f(x0, y1, z0); glVertex3f(x1, y1, z0);
glVertex3f(x1, y0, z1); glVertex3f(x1, y0, z0); glVertex3f(x1, y1, z0); glVertex3f(x1, y1, z1);
glVertex3f(x0, y0, z0); glVertex3f(x0, y0, z1); glVertex3f(x0, y1, z1); glVertex3f(x0, y1, z0);
}
private void drawBoxLines(float x0, float y0, float z0, float x1, float y1, float z1) {
line(x0, y0, z0, x1, y0, z0); line(x1, y0, z0, x1, y0, z1); line(x1, y0, z1, x0, y0, z1); line(x0, y0, z1, x0, y0, z0);
line(x0, y1, z0, x1, y1, z0); line(x1, y1, z0, x1, y1, z1); line(x1, y1, z1, x0, y1, z1); line(x0, y1, z1, x0, y1, z0);
line(x0, y0, z0, x0, y1, z0); line(x1, y0, z0, x1, y1, z0); line(x1, y0, z1, x1, y1, z1); line(x0, y0, z1, x0, y1, z1);
}
private void line(float x1, float y1, float z1, float x2, float y2, float z2) { glVertex3f(x1, y1, z1); glVertex3f(x2, y2, z2); }
}