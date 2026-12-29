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
        if (chatHistory.size() > 14) chatHistory.remove(0);
    }

    public void startHost() {
        if (active) return;
        active = true; isHost = true;
        new Thread(() -> {
            try (ServerSocket server = new ServerSocket(25565)) {
                addChat("[System] Serwer LAN uruchomiony (25565)");
                Socket client = server.accept();
                setupStreams(client);
                sendFullMap();
            } catch (Exception e) { addChat("[Blad] " + e.getMessage()); }
        }).start();
    }

    public void sendFullMap() {
        if (!connected || out == null) return;
        try {
            synchronized (out) {
                out.writeByte(3);
                // 1. Wyslanie listy wygenerowanych chunkow
                List<Long> chunks = new ArrayList<>(world.generatedChunks);
                out.writeInt(chunks.size());
                for (long ck : chunks) out.writeLong(ck);

                // 2. Wyslanie wszystkich blokow ze swiata hosta
                List<Map.Entry<Long, Integer>> entries = new ArrayList<>(world.blocks.entrySet());
                out.writeInt(entries.size());
                for (Map.Entry<Long, Integer> e : entries) {
                    out.writeLong(e.getKey());
                    out.writeInt(e.getValue());
                }
                out.flush();
                addChat("[System] Wyslano mape do gracza (" + entries.size() + " blokow)");
            }
        } catch (Exception e) {
            connected = false;
        }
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
        addChat("[System] Polaczono! Pobieranie mapy...");

        while (connected) {
            byte packet = in.readByte();
            if (packet == 1) {
                otherX = in.readFloat(); otherY = in.readFloat(); otherZ = in.readFloat(); otherYaw = in.readFloat();
            } else if (packet == 2) {
                world.setBlock(in.readInt(), in.readInt(), in.readInt(), in.readInt());
            } else if (packet == 3) {
                // Odbior calej mapy od hosta
                world.blocks.clear();
                world.generatedChunks.clear();
                world.torches.clear();

                int chunkCount = in.readInt();
                for (int i = 0; i < chunkCount; i++) {
                    world.generatedChunks.add(in.readLong());
                }

                int blockCount = in.readInt();
                for (int i = 0; i < blockCount; i++) {
                    long k = in.readLong();
                    int id = in.readInt();
                    world.blocks.put(k, id);
                    if (id == 13) {
                        int x = (int) ((k >> 42) & 0x1FFFFF); if ((x & 0x100000) != 0) x |= ~0x1FFFFF;
                        int y = (int) ((k >> 21) & 0xFFFFF);  if ((y & 0x80000) != 0)  y |= ~0xFFFFF;
                        int z = (int) (k & 0x1FFFFF);         if ((z & 0x100000) != 0) z |= ~0x1FFFFF;
                        world.torches.add(new int[]{x, y, z});
                    }
                }
                addChat("[System] Pobrano mape hosta (" + blockCount + " blokow)!");
            } else if (packet == 4) {
                addChat(in.readUTF());
            } else if (packet == 5) {
                world.blocks.clear();
                world.torches.clear();
                world.mobs.clear();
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

    public void sendClearMap() {
        if (!connected || out == null) return;
        try { synchronized (out) { out.writeByte(5); out.flush(); } } catch (Exception e) { connected = false; }
    }
}
