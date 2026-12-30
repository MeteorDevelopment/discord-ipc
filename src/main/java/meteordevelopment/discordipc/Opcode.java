package meteordevelopment.discordipc;

public enum Opcode {
    Handshake,
    Frame,
    Close,
    Ping,
    Pong;

    private static final Opcode[] VALUES = values();

    /** @return the opcode or null if it is unknown */
    public static Opcode valueOf(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : null;
    }
}
