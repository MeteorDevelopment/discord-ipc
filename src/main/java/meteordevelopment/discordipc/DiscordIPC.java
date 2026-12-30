package meteordevelopment.discordipc;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import meteordevelopment.discordipc.connection.Connection;

import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** All methods can be called from any thread. Callbacks are called on the read thread. */
public class DiscordIPC {
    /** Code passed to the error callback when the connection is lost without Discord sending a reason */
    public static final int DISCONNECTED = -1;

    private static final Gson GSON = new Gson();

    /** Guards all fields below, never held while calling user callbacks */
    private static final Object LOCK = new Object();

    private static BiConsumer<Integer, String> onError = DiscordIPC::defaultErrorCallback;
    private static Consumer<String> onJoin;
    private static Consumer<IPCUser> onJoinRequest;
    private static Consumer<String> onSpectate;
    private static Consumer<ActivityInvite> onInvite;

    private static Connection c;
    private static Runnable onReady;

    private static boolean ready;
    /** Activity to send once ready, JsonNull clears the activity, null if there is nothing to send */
    private static JsonElement queuedActivity;

    private static IPCUser user;

    /** Sets the error callback, also called with {@link #DISCONNECTED} when the connection is lost */
    public static void setOnError(BiConsumer<Integer, String> onError) {
        synchronized (LOCK) {
            DiscordIPC.onError = onError;
        }
    }

    /**
     * Sets the callback called when the user joins someone else's party
     * @param onJoin receives the secret set by the other user with {@link RichPresence#setJoinSecret(String)}
     */
    public static void setOnJoin(Consumer<String> onJoin) {
        synchronized (LOCK) {
            boolean subscribe = ready && DiscordIPC.onJoin == null && onJoin != null;
            DiscordIPC.onJoin = onJoin;
            if (subscribe) subscribe("ACTIVITY_JOIN");
        }
    }

    /**
     * Sets the callback called when someone asks to join the user's party, answer with {@link #respondToJoinRequest(String, boolean)}
     * @param onJoinRequest receives the user who wants to join
     */
    public static void setOnJoinRequest(Consumer<IPCUser> onJoinRequest) {
        synchronized (LOCK) {
            boolean subscribe = ready && DiscordIPC.onJoinRequest == null && onJoinRequest != null;
            DiscordIPC.onJoinRequest = onJoinRequest;
            if (subscribe) subscribe("ACTIVITY_JOIN_REQUEST");
        }
    }

    /**
     * Sets the callback called when the user spectates someone else
     * @param onSpectate receives the secret set by the other user with {@link RichPresence#setSpectateSecret(String)}
     */
    public static void setOnSpectate(Consumer<String> onSpectate) {
        synchronized (LOCK) {
            boolean subscribe = ready && DiscordIPC.onSpectate == null && onSpectate != null;
            DiscordIPC.onSpectate = onSpectate;
            if (subscribe) subscribe("ACTIVITY_SPECTATE");
        }
    }

    /** Sets the callback called when the user receives an invite to join someone else's party */
    public static void setOnInvite(Consumer<ActivityInvite> onInvite) {
        synchronized (LOCK) {
            boolean subscribe = ready && DiscordIPC.onInvite == null && onInvite != null;
            DiscordIPC.onInvite = onInvite;
            if (subscribe) subscribe("ACTIVITY_INVITE");
        }
    }

    /**
     * Tries to open a connection to a locally running Discord instance, an already open connection is closed first.
     * On Windows this can block for about a second if Discord is running but busy.
     * @param appId the application id to use
     * @param onReady callback called when a successful connection happens, from that point {@link #getUser()} will return non-null object up until {@link #stop()} is called or the connection is lost
     * @return true if a connection was opened successfully
     */
    public static boolean start(long appId, Runnable onReady) {
        stop();

        // Open connection
        Connection connection = Connection.open();
        if (connection == null) return false;

        synchronized (LOCK) {
            // Another thread could have called start in the meantime
            stop();

            // Handshake
            JsonObject o = new JsonObject();
            o.addProperty("v", 1);
            o.addProperty("client_id", Long.toString(appId));
            if (!connection.write(Opcode.Handshake, o)) return false;

            c = connection;
            DiscordIPC.onReady = onReady;

            connection.start(packet -> onPacket(connection, packet), DiscordIPC::onClosed);
        }

        return true;
    }

    /**
     * @return true if it is currently connected to a local Discord instance
     */
    public static boolean isConnected() {
        synchronized (LOCK) {
            return c != null;
        }
    }

    /**
     * @return the user that is logged in in the connected Discord instance
     */
    public static IPCUser getUser() {
        synchronized (LOCK) {
            return user;
        }
    }

    /**
     * Sets account's activity
     * @param presence the rich presence to set the activity to, null to clear the activity
     * @throws IllegalStateException if the presence has a combination of values which Discord doesn't accept
     */
    public static void setActivity(RichPresence presence) {
        JsonElement activity = presence != null ? presence.toJson() : JsonNull.INSTANCE;

        synchronized (LOCK) {
            if (c == null) return;

            queuedActivity = activity;
            if (ready) sendActivity();
        }
    }

    /**
     * Answers a request received by the {@link #setOnJoinRequest(Consumer)} callback
     * @param userId the id of the user who wants to join
     * @param accept true to let the user join, false to decline
     */
    public static void respondToJoinRequest(String userId, boolean accept) {
        JsonObject args = new JsonObject();
        args.addProperty("user_id", userId);

        JsonObject o = new JsonObject();
        o.addProperty("cmd", accept ? "SEND_ACTIVITY_JOIN_INVITE" : "CLOSE_ACTIVITY_REQUEST");
        o.add("args", args);

        synchronized (LOCK) {
            if (ready) sendCommand(o);
        }
    }

    /** Closes the connection to the locally running Discord instance if it is open */
    public static void stop() {
        synchronized (LOCK) {
            if (c != null) {
                c.close();

                c = null;
                onReady = null;
                ready = false;
                queuedActivity = null;
                user = null;
            }
        }
    }

    private static void sendActivity() {
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        args.add("activity", queuedActivity);

        JsonObject o = new JsonObject();
        o.addProperty("cmd", "SET_ACTIVITY");
        o.add("args", args);

        sendCommand(o);
        queuedActivity = null;
    }

    private static void subscribe(String event) {
        JsonObject o = new JsonObject();
        o.addProperty("cmd", "SUBSCRIBE");
        o.addProperty("evt", event);
        o.add("args", new JsonObject());

        sendCommand(o);
    }

    private static void sendCommand(JsonObject o) {
        o.addProperty("nonce", UUID.randomUUID().toString());
        c.write(Opcode.Frame, o);
    }

    private static void onPacket(Connection connection, Packet packet) {
        JsonObject o = packet.data();

        switch (packet.opcode()) {
            case Ping -> connection.write(Opcode.Pong, o);
            case Close -> {
                // Stop first so that losing the connection is not reported a second time
                if (stopIfCurrent(connection)) error(getInt(o, "code"), getString(o, "message"));
            }
            case Frame -> {
                String event = getString(o, "evt");
                if (event == null) return; // Response to a command

                JsonObject data = getObject(o, "data");

                switch (event) {
                    case "ERROR" -> error(getInt(data, "code"), getString(data, "message"));
                    case "READY" -> onReady(connection, data);
                    case "ACTIVITY_JOIN" -> {
                        Consumer<String> callback;
                        synchronized (LOCK) { callback = onJoin; }

                        String secret = getString(data, "secret");
                        if (callback != null && secret != null) runCallback(() -> callback.accept(secret));
                    }
                    case "ACTIVITY_JOIN_REQUEST" -> {
                        Consumer<IPCUser> callback;
                        synchronized (LOCK) { callback = onJoinRequest; }

                        IPCUser requester = GSON.fromJson(data.get("user"), IPCUser.class);
                        if (callback != null && requester != null) runCallback(() -> callback.accept(requester));
                    }
                    case "ACTIVITY_SPECTATE" -> {
                        Consumer<String> callback;
                        synchronized (LOCK) { callback = onSpectate; }

                        String secret = getString(data, "secret");
                        if (callback != null && secret != null) runCallback(() -> callback.accept(secret));
                    }
                    case "ACTIVITY_INVITE" -> {
                        Consumer<ActivityInvite> callback;
                        synchronized (LOCK) { callback = onInvite; }

                        ActivityInvite invite = parseInvite(data);
                        if (callback != null && invite.user() != null) runCallback(() -> callback.accept(invite));
                    }
                }
            }
        }
    }

    private static ActivityInvite parseInvite(JsonObject data) {
        JsonObject activity = getObject(data, "activity");
        JsonObject party = getObject(activity, "party");

        int size = 0;
        int max = 0;
        if (party.get("size") instanceof JsonArray a && a.size() == 2) {
            size = a.get(0).getAsInt();
            max = a.get(1).getAsInt();
        }

        return new ActivityInvite(
            GSON.fromJson(data.get("user"), IPCUser.class),
            getString(activity, "name"),
            getString(party, "id"),
            size,
            max,
            getString(data, "channel_id"),
            getString(data, "message_id")
        );
    }

    private static void onReady(Connection connection, JsonObject data) {
        IPCUser readyUser = GSON.fromJson(data.get("user"), IPCUser.class);
        Runnable callback;

        synchronized (LOCK) {
            if (c != connection) return;

            user = readyUser;
            ready = true;
            callback = onReady;

            if (onJoin != null) subscribe("ACTIVITY_JOIN");
            if (onJoinRequest != null) subscribe("ACTIVITY_JOIN_REQUEST");
            if (onSpectate != null) subscribe("ACTIVITY_SPECTATE");
            if (onInvite != null) subscribe("ACTIVITY_INVITE");
            if (queuedActivity != null) sendActivity();
        }

        if (callback != null) runCallback(callback);
    }

    private static void onClosed(Connection connection, Exception reason) {
        // Not current if it was closed by calling stop
        if (stopIfCurrent(connection)) error(DISCONNECTED, "Connection lost: " + reason);
    }

    private static boolean stopIfCurrent(Connection connection) {
        synchronized (LOCK) {
            if (c != connection) return false;

            stop();
            return true;
        }
    }

    private static void error(int code, String message) {
        BiConsumer<Integer, String> callback;
        synchronized (LOCK) { callback = onError; }

        if (callback != null) runCallback(() -> callback.accept(code, message));
    }

    /** Exceptions thrown by user code must not stop the read thread */
    private static void runCallback(Runnable callback) {
        try {
            callback.run();
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
    }

    // Discord sends explicit nulls for unused fields

    private static String getString(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    private static int getInt(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e != null && e.isJsonPrimitive() ? e.getAsInt() : 0;
    }

    private static JsonObject getObject(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    private static void defaultErrorCallback(int code, String message) {
        System.err.println("Discord IPC error " + code + " with message: " + message);
    }
}
