package meteordevelopment.discordipc;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public class RichPresence {
    public static final int MAX_BUTTONS = 2;
    public static final int MAX_BUTTON_LABEL_LENGTH = 32;
    public static final int MAX_BUTTON_URL_LENGTH = 512;

    private String details;
    private String state;

    private Assets assets;
    private Timestamps timestamps;
    private Party party;
    private String joinSecret;
    private final List<Button> buttons = new ArrayList<>();

    public void setDetails(String details) {
        this.details = details;
    }

    public void setState(String state) {
        this.state = state;
    }

    public void setLargeImage(String key, String text) {
        if (assets == null) assets = new Assets();
        assets.large_image = key;
        assets.large_text = text;
    }

    public void setSmallImage(String key, String text) {
        if (assets == null) assets = new Assets();
        assets.small_image = key;
        assets.small_text = text;
    }

    public void setStart(long time) {
        if (timestamps == null) timestamps = new Timestamps();
        timestamps.start = time;
    }

    public void setEnd(long time) {
        if (timestamps == null) timestamps = new Timestamps();
        timestamps.end = time;
    }

    /**
     * Adds a button which opens a link. Discord allows at most {@value #MAX_BUTTONS} and they can't be combined with {@link #setJoinSecret(String)}.
     * @param label the text of the button, at most {@value #MAX_BUTTON_LABEL_LENGTH} characters
     * @param url the http(s) link to open, at most {@value #MAX_BUTTON_URL_LENGTH} characters
     */
    public void addButton(String label, String url) {
        if (buttons.size() >= MAX_BUTTONS) throw new IllegalStateException("Rich presence can have at most " + MAX_BUTTONS + " buttons");
        if (label == null || label.isBlank() || label.length() > MAX_BUTTON_LABEL_LENGTH) throw new IllegalArgumentException("Button label needs to have 1 to " + MAX_BUTTON_LABEL_LENGTH + " characters");
        if (url == null || url.length() > MAX_BUTTON_URL_LENGTH || !(url.startsWith("https://") || url.startsWith("http://"))) throw new IllegalArgumentException("Button url needs to be a http(s) link with at most " + MAX_BUTTON_URL_LENGTH + " characters");

        buttons.add(new Button(label, url));
    }

    public void clearButtons() {
        buttons.clear();
    }

    /**
     * Sets the party the user is in, shown as "(size of max)" after the state
     * @param id unique id of the party, the same for everyone in it
     * @param size the current number of members
     * @param max the maximum number of members
     */
    public void setParty(String id, int size, int max) {
        if (id == null || id.isEmpty()) throw new IllegalArgumentException("Party id can't be empty");
        if (size < 1 || max < size) throw new IllegalArgumentException("Party size needs to be at least 1 and at most the maximum size");

        party = new Party(id, size, max);
    }

    /** Removes the party and the join secret, which can't be used without one */
    public void clearParty() {
        party = null;
        joinSecret = null;
    }

    /**
     * Lets other users join. Requires {@link #setParty(String, int, int)} and can't be combined with {@link #addButton(String, String)}.
     * @param joinSecret passed to {@link DiscordIPC#setOnJoin(java.util.function.Consumer)} of the user who joins, needs to be different from the party id. Null to disable joining.
     */
    public void setJoinSecret(String joinSecret) {
        this.joinSecret = joinSecret;
    }

    /** @throws IllegalStateException if the presence has a combination of values which Discord doesn't accept */
    public JsonObject toJson() {
        if (joinSecret != null) {
            if (!buttons.isEmpty()) throw new IllegalStateException("Discord doesn't allow buttons and a join secret at the same time");
            if (party == null) throw new IllegalStateException("Join secret requires a party");
            if (joinSecret.equals(party.id())) throw new IllegalStateException("Join secret needs to be different from the party id");
        }

        // Main
        JsonObject o = new JsonObject();

        if (details != null) o.addProperty("details", details);
        if (state != null) o.addProperty("state", state);

        // Assets
        if (assets != null) {
            JsonObject a = new JsonObject();

            if (assets.large_image != null) a.addProperty("large_image", assets.large_image);
            if (assets.large_text != null) a.addProperty("large_text", assets.large_text);
            if (assets.small_image != null) a.addProperty("small_image", assets.small_image);
            if (assets.small_text != null) a.addProperty("small_text", assets.small_text);

            o.add("assets", a);
        }

        // Timestamps
        if (timestamps != null) {
            JsonObject t = new JsonObject();

            if (timestamps.start != null) t.addProperty("start", timestamps.start);
            if (timestamps.end != null) t.addProperty("end", timestamps.end);

            o.add("timestamps", t);
        }

        // Party
        if (party != null) {
            JsonArray size = new JsonArray();
            size.add(party.size());
            size.add(party.max());

            JsonObject p = new JsonObject();
            p.addProperty("id", party.id());
            p.add("size", size);

            o.add("party", p);
        }

        // Secrets
        if (joinSecret != null) {
            JsonObject s = new JsonObject();
            s.addProperty("join", joinSecret);

            o.add("secrets", s);
        }

        // Buttons
        if (!buttons.isEmpty()) {
            JsonArray b = new JsonArray();

            for (Button button : buttons) {
                JsonObject e = new JsonObject();
                e.addProperty("label", button.label());
                e.addProperty("url", button.url());
                b.add(e);
            }

            o.add("buttons", b);
        }

        return o;
    }

    public static class Assets {
        public String large_image, large_text;
        public String small_image, small_text;
    }

    public static class Timestamps {
        public Long start;
        public Long end;
    }

    private record Party(String id, int size, int max) {}

    private record Button(String label, String url) {}
}
