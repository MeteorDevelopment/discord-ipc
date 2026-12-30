package meteordevelopment.discordipc.connection;

import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;

public class WinConnection extends Connection {
    private static final int POLL_DELAY_MS = 100;

    private final RandomAccessFile raf;

    WinConnection(String name) throws IOException {
        this.raf = new RandomAccessFile(name, "rw");
    }

    @Override
    protected void write(ByteBuffer buffer) throws IOException {
        raf.write(buffer.array(), buffer.position(), buffer.remaining());
    }

    @Override
    protected void readFully(ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            // A blocking read would also block writes to the same pipe, so wait until there is something to read.
            // For pipes the length is the number of bytes which can currently be read.
            long available = raf.length();

            if (available <= 0) {
                try {
                    Thread.sleep(POLL_DELAY_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException();
                }
                continue;
            }

            int read = raf.read(buffer.array(), buffer.position(), (int) Math.min(available, buffer.remaining()));
            if (read == -1) throw new EOFException("Discord closed the connection");
            buffer.position(buffer.position() + read);
        }
    }

    @Override
    public void close() {
        try {
            raf.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
