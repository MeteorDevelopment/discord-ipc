package meteordevelopment.discordipc.connection;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import meteordevelopment.discordipc.Opcode;
import meteordevelopment.discordipc.Packet;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public abstract class Connection {
    private static final int MAX_PIPES = 10;
    private static final int MAX_PACKET_LENGTH = 16 * 1024 * 1024;

    private static final int WIN_BUSY_RETRIES = 10;
    private static final int WIN_BUSY_RETRY_DELAY_MS = 100;

    private static final String[] UNIX_TEMP_PATHS = { "XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP" };

    /** Subdirectories used by the native, Flatpak and Snap versions of Discord */
    private static final String[] UNIX_SUB_PATHS = {
        "",
        "app/com.discordapp.Discord/",
        "app/com.discordapp.DiscordCanary/",
        ".flatpak/com.discordapp.Discord/xdg-run/",
        ".flatpak/com.discordapp.DiscordCanary/xdg-run/",
        "snap.discord/",
        "snap.discord-canary/"
    };

    /**
     * Tries to connect to a locally running Discord instance. {@link #start(Consumer, BiConsumer)} needs to be called to begin receiving packets.
     * @return the connection or null if there is no Discord instance to connect to
     */
    public static Connection open() {
        String os = System.getProperty("os.name").toLowerCase();
        return os.startsWith("windows") ? openWindows() : openUnix();
    }

    private static Connection openWindows() {
        for (int attempt = 0; ; attempt++) {
            for (int i = 0; i < MAX_PIPES; i++) {
                try {
                    return new WinConnection("\\\\.\\pipe\\discord-ipc-" + i);
                } catch (IOException ignored) {}
            }

            // A pipe can exist but have no free instance for a short moment, only retry in that case so that this returns right away when Discord is not running
            if (attempt >= WIN_BUSY_RETRIES || !windowsPipeExists()) return null;

            try {
                Thread.sleep(WIN_BUSY_RETRY_DELAY_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
    }

    private static boolean windowsPipeExists() {
        String[] names = new File("\\\\.\\pipe\\").list((dir, name) -> name.startsWith("discord-ipc-"));
        return names != null && names.length > 0;
    }

    private static Connection openUnix() {
        Set<String> dirs = new LinkedHashSet<>();

        for (String tempPath : UNIX_TEMP_PATHS) {
            String dir = System.getenv(tempPath);
            if (dir != null && !dir.isEmpty()) dirs.add(dir.endsWith("/") ? dir : dir + "/");
        }
        dirs.add("/tmp/");

        for (String dir : dirs) {
            for (String subPath : UNIX_SUB_PATHS) {
                for (int i = 0; i < MAX_PIPES; i++) {
                    try {
                        return new UnixConnection(dir + subPath + "discord-ipc-" + i);
                    } catch (IOException | IllegalArgumentException ignored) {}
                }
            }
        }

        return null;
    }

    /**
     * Starts the read thread
     * @param onPacket called on the read thread for every received packet
     * @param onClosed called on the read thread once, after the connection was closed by either side
     */
    public void start(Consumer<Packet> onPacket, BiConsumer<Connection, Exception> onClosed) {
        Thread thread = new Thread(() -> run(onPacket, onClosed), "Discord IPC - Read thread");
        thread.setDaemon(true);
        thread.start();
    }

    private void run(Consumer<Packet> onPacket, BiConsumer<Connection, Exception> onClosed) {
        Exception reason;

        try {
            ByteBuffer header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);

            while (true) {
                header.clear();
                readFully(header);

                Opcode opcode = Opcode.valueOf(header.getInt(0));
                int length = header.getInt(4);

                if (opcode == null) throw new IOException("Received unknown opcode " + header.getInt(0));
                if (length < 0 || length > MAX_PACKET_LENGTH) throw new IOException("Received invalid packet length " + length);

                ByteBuffer data = ByteBuffer.allocate(length);
                readFully(data);

                String json = new String(data.array(), StandardCharsets.UTF_8);
                onPacket.accept(new Packet(opcode, JsonParser.parseString(json).getAsJsonObject()));
            }
        } catch (IOException | RuntimeException e) {
            reason = e;
        }

        close();
        onClosed.accept(this, reason);
    }

    /**
     * Sends a packet. If that fails the connection gets closed.
     * @return true if the packet was sent
     */
    public synchronized boolean write(Opcode opcode, JsonObject o) {
        byte[] d = o.toString().getBytes(StandardCharsets.UTF_8);

        ByteBuffer packet = ByteBuffer.allocate(d.length + 8).order(ByteOrder.LITTLE_ENDIAN);
        packet.putInt(opcode.ordinal());
        packet.putInt(d.length);
        packet.put(d);
        packet.flip();

        try {
            write(packet);
            return true;
        } catch (IOException e) {
            // Makes the read thread stop and report the disconnect
            close();
            return false;
        }
    }

    /** Writes the entire buffer */
    protected abstract void write(ByteBuffer buffer) throws IOException;

    /** Blocks until the entire buffer is filled, throws an exception if the connection is closed before that */
    protected abstract void readFully(ByteBuffer buffer) throws IOException;

    public abstract void close();
}
