import java.io.*;
import java.util.Random;
import static org.lwjgl.opengl.GL11.*;

public class World {
    public final int WX = 32, WY = 16, WZ = 32;
    public int[][][] blocks = new int[WX][WY][WZ];

    public World() {
        generate();
    }

    public void generate() {
        blocks = new int[WX][WY][WZ];
        Random rand = new Random(12345);
        for (int x = 0; x < WX; x++)
            for (int z = 0; z < WZ; z++) {
                int h = 3 + (int) Math.round(Math.sin(x * 0.25) * 1.5 + Math.cos(z * 0.25) * 1.5);
                if (h < 2) h = 2;
                for (int y = 0; y < h; y++) {
                    if (y == h - 1) blocks[x][y][z] = 2;
                    else if (y == 0) blocks[x][y][z] = 3;
                    else blocks[x][y][z] = 1;
                }
                if (x > 3 && x < WX - 4 && z > 3 && z < WZ - 4 && (Math.abs(x - 16) > 3 || Math.abs(z - 16) > 3))
                    if (rand.nextInt(38) == 0) placeTree(x, h, z);
            }
    }

    public boolean saveMap(String fileName) {
        if (!fileName.endsWith(".map")) fileName += ".map";
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(fileName)))) {
            out.writeInt(0x4D415031);
            out.writeInt(WX); out.writeInt(WY); out.writeInt(WZ);
            for (int x = 0; x < WX; x++)
                for (int y = 0; y < WY; y++)
                    for (int z = 0; z < WZ; z++) out.writeByte(blocks[x][y][z]);
            return true;
        } catch (Exception e) { return false; }
    }

    public boolean loadMap(String fileName) {
        if (!fileName.endsWith(".map")) fileName += ".map";
        File f = new File(fileName);
        if (!f.exists()) return false;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            if (in.readInt() != 0x4D415031) return false;
            int sx = in.readInt(), sy = in.readInt(), sz = in.readInt();
            for (int x = 0; x < sx; x++)
                for (int y = 0; y < sy; y++)
                    for (int z = 0; z < sz; z++) {
                        int val = in.readByte();
                        if (x < WX && y < WY && z < WZ) blocks[x][y][z] = val;
                    }
            return true;
        } catch (Exception e) { return false; }
    }

    private void placeTree(int tx, int ty, int tz) {
        for (int y = 0; y < 4; y++) if (ty + y < WY) blocks[tx][ty + y][tz] = 4;
        for (int lx = tx - 2; lx <= tx + 2; lx++)
            for (int lz = tz - 2; lz <= tz + 2; lz++)
                for (int ly = ty + 2; ly <= ty + 4; ly++)
                    if (lx >= 0 && lx < WX && ly >= 0 && ly < WY && lz >= 0 && lz < WZ) {
                        if (Math.abs(lx - tx) == 2 && Math.abs(lz - tz) == 2 && ly == ty + 4) continue;
                        if (blocks[lx][ly][lz] == 0) blocks[lx][ly][lz] = 5;
                    }
    }

    public boolean isSolid(int x, int y, int z) {
        return !(x < 0 || x >= WX || y < 0 || y >= WY || z < 0 || z >= WZ) && blocks[x][y][z] != 0;
    }

    public int[] raycast(float px, float py, float pz, float yaw, float pitch) {
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        float dx = (float) (Math.sin(yr) * Math.cos(pr));
        float dy = (float) (-Math.sin(pr));
        float dz = (float) (-Math.cos(yr) * Math.cos(pr));

        int prevX = (int) Math.floor(px), prevY = (int) Math.floor(py), prevZ = (int) Math.floor(pz);
        for (float d = 0.0f; d < 5.5f; d += 0.05f) {
            int bx = (int) Math.floor(px + dx * d), by = (int) Math.floor(py + dy * d), bz = (int) Math.floor(pz + dz * d);
            if (isSolid(bx, by, bz)) return new int[]{bx, by, bz, prevX, prevY, prevZ};
            prevX = bx; prevY = by; prevZ = bz;
        }
        return null;
    }

    public static float[] getBlockColor(int t) {
        if (t == 1) return new float[]{0.52f, 0.33f, 0.18f};
        if (t == 2) return new float[]{0.25f, 0.78f, 0.22f};
        if (t == 3) return new float[]{0.55f, 0.55f, 0.58f};
        if (t == 4) return new float[]{0.36f, 0.22f, 0.10f};
        if (t == 5) return new float[]{0.14f, 0.55f, 0.14f};
        if (t == 6) return new float[]{0.76f, 0.60f, 0.36f};
        if (t == 7) return new float[]{0.42f, 0.42f, 0.45f};
        if (t == 8) return new float[]{0.90f, 0.85f, 0.55f};
        if (t == 9) return new float[]{0.72f, 0.25f, 0.20f};
        return new float[]{1, 1, 1};
    }

    public static String getBlockName(int t) {
        String[] names = {"", "Ziemia", "Trawa", "Kamien", "Drewno", "Liscie", "Deski", "Bruk", "Piasek", "Cegla"};
        return (t >= 1 && t <= 9) ? names[t] : "";
    }

    public void render(int[] target, Network net) {
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(1.0f, 1.0f);

        glBegin(GL_QUADS);
        for (int x = 0; x < WX; x++)
            for (int y = 0; y < WY; y++)
                for (int z = 0; z < WZ; z++) {
                    int t = blocks[x][y][z];
                    if (t == 0) continue;
                    float[] c = getBlockColor(t);

                    if (!isSolid(x, y + 1, z)) {
                        glColor3f(c[0], c[1], c[2]);
                        glVertex3f(x, y + 1, z); glVertex3f(x, y + 1, z + 1);
                        glVertex3f(x + 1, y + 1, z + 1); glVertex3f(x + 1, y + 1, z);
                    }
                    if (!isSolid(x, y - 1, z)) {
                        float[] bc = (t == 2) ? getBlockColor(1) : c;
                        glColor3f(bc[0] * 0.65f, bc[1] * 0.65f, bc[2] * 0.65f);
                        glVertex3f(x, y, z); glVertex3f(x + 1, y, z);
                        glVertex3f(x + 1, y, z + 1); glVertex3f(x, y, z + 1);
                    }
                    if (!isSolid(x, y, z + 1)) drawColorSide(x, y, z + 1, x + 1, z + 1, c, 0.92f);
                    if (!isSolid(x, y, z - 1)) drawColorSide(x + 1, y, z, x, z, c, 0.78f);
                    if (!isSolid(x + 1, y, z)) drawColorSide(x + 1, y, z + 1, x + 1, z, c, 0.85f);
                    if (!isSolid(x - 1, y, z)) drawColorSide(x, y, z, x, z + 1, c, 0.85f);
                }
        glEnd();
        glDisable(GL_POLYGON_OFFSET_FILL);

        glColor3f(0, 0, 0); glLineWidth(1.2f); glBegin(GL_LINES);
        for (int x = 0; x < WX; x++)
            for (int y = 0; y < WY; y++)
                for (int z = 0; z < WZ; z++) {
                    if (blocks[x][y][z] == 0) continue;
                    if (isSolid(x, y + 1, z) && isSolid(x, y - 1, z) && isSolid(x, y, z + 1) && isSolid(x, y, z - 1) && isSolid(x + 1, y, z) && isSolid(x - 1, y, z)) continue;
                    drawBoxLines(x, y, z, x + 1, y + 1, z + 1);
                }
        glEnd();

        if (target != null) {
            glColor3f(1, 1, 1); glLineWidth(3.0f); glBegin(GL_LINES);
            drawBoxLines(target[0] - 0.004f, target[1] - 0.004f, target[2] - 0.004f, target[0] + 1.004f, target[1] + 1.004f, target[2] + 1.004f);
            glEnd();
        }
        if (net != null && net.connected) renderOtherPlayer(net.otherX, net.otherY, net.otherZ, net.otherYaw);
    }

    private void drawColorSide(float x1, float y, float z1, float x2, float z2, float[] c, float shade) {
        glColor3f(c[0] * shade, c[1] * shade, c[2] * shade);
        glVertex3f(x1, y, z1); glVertex3f(x2, y, z2);
        glVertex3f(x2, y + 1, z2); glVertex3f(x1, y + 1, z1);
    }

    private void renderOtherPlayer(float x, float y, float z, float yaw) {
        glPushMatrix(); glTranslatef(x, y, z); glRotatef(-yaw, 0, 1, 0);
        glBegin(GL_QUADS);
        drawBox(-0.22f, 0.0f, -0.12f, 0.22f, 0.7f, 0.12f, 0.15f, 0.20f, 0.65f);
        drawBox(-0.24f, 0.7f, -0.14f, 0.24f, 1.35f, 0.14f, 0.10f, 0.65f, 0.75f);
        drawBox(-0.22f, 1.35f, -0.22f, 0.22f, 1.80f, 0.22f, 0.85f, 0.65f, 0.50f);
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
