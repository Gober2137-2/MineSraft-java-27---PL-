import java.io.*;
import java.net.*;
import java.util.*;

public class Network {
    public boolean active = false, isHost = false, connected = false;
    public float otherX = -100, otherY = -100, otherZ = -100, otherYaw = 0;
    public List<String> chatHistory = new ArrayList<>();
    private DataOutputStream out;
    private World world;

    public Network(World world) { this.world = world; }

    public void addChat(String msg) {
        chatHistory.add(msg);
        if (chatHistory.size() > 7) chatHistory.remove(0);
    }

    public void startHost() {
        if (active) return;
        active = true; isHost = true;
        new Thread(() -> {
            try (ServerSocket server = new ServerSocket(25565)) {
                addChat("[System] Serwer LAN uruchomiony (25565)");
                while (active) {
                    Socket client = server.accept();
                    world.generate();
                    addChat("[System] Gracz dolaczyl - zresetowano swiat!");
                    setupStreams(client);
                    sendFullMap();
                }
            } catch (Exception e) { addChat("[Blad] " + e.getMessage()); }
        }).start();
    }

    public void sendFullMap() {
        if (!connected || out == null) return;
        try {
            synchronized (out) {
                out.writeByte(3);
                for (int x = 0; x < world.WX; x++)
                    for (int y = 0; y < world.WY; y++)
                        for (int z = 0; z < world.WZ; z++) out.writeInt(world.blocks[x][y][z]);
                out.flush();
            }
        } catch (Exception e) { connected = false; }
    }

    public void join(String ip) {
        if (active) return;
        active = true; isHost = false;
        new Thread(() -> {
            try {
                Socket socket = new Socket(ip, 25565);
                setupStreams(socket);
            } catch (Exception e) {
                addChat("[Blad polaczenia] " + e.getMessage());
                active = false;
            }
        }).start();
    }

    private void setupStreams(Socket socket) throws IOException {
        socket.setTcpNoDelay(true);
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        connected = true;
        addChat("[System] Polaczono z drugim graczem!");

        while (connected) {
            byte packet = in.readByte();
            if (packet == 1) {
                otherX = in.readFloat(); otherY = in.readFloat(); otherZ = in.readFloat(); otherYaw = in.readFloat();
            } else if (packet == 2) {
                world.blocks[in.readInt()][in.readInt()][in.readInt()] = in.readInt();
            } else if (packet == 3) {
                for (int x = 0; x < world.WX; x++)
                    for (int y = 0; y < world.WY; y++)
                        for (int z = 0; z < world.WZ; z++) world.blocks[x][y][z] = in.readInt();
            } else if (packet == 4) {
                addChat(in.readUTF());
            }
        }
    }

    public void sendPos(float x, float y, float z, float yaw) {
        if (!connected || out == null) return;
        try { synchronized (out) { out.writeByte(1); out.writeFloat(x); out.writeFloat(y); out.writeFloat(z); out.writeFloat(yaw); out.flush(); } } catch (Exception e) { connected = false; }
    }

    public void sendBlock(int x, int y, int z, int type) {
        if (!connected || out == null) return;
        try { synchronized (out) { out.writeByte(2); out.writeInt(x); out.writeInt(y); out.writeInt(z); out.writeInt(type); out.flush(); } } catch (Exception e) { connected = false; }
    }

    public void sendChat(String msg) {
        addChat(msg);
        if (!connected || out == null) return;
        try { synchronized (out) { out.writeByte(4); out.writeUTF(msg); out.flush(); } } catch (Exception e) { connected = false; }
    }
}
