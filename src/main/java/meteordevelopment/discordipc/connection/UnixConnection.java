package meteordevelopment.discordipc.connection;

import java.io.EOFException;
import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;

public class UnixConnection extends Connection {
    private final SocketChannel sc;

    UnixConnection(String name) throws IOException {
        this.sc = SocketChannel.open(UnixDomainSocketAddress.of(name));
    }

    @Override
    protected void write(ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) sc.write(buffer);
    }

    @Override
    protected void readFully(ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            if (sc.read(buffer) == -1) throw new EOFException("Discord closed the connection");
        }
    }

    @Override
    public void close() {
        try {
            sc.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
