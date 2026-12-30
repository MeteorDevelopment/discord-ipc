package meteordevelopment.discordipc;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public class RichPresence {
    public static final int MAX_BUTTONS = 2;
    public static final int MAX_BUTTON_LABEL_LENGTH = 32;
    public static final int MAX_BUTTON_URL_LENGTH = 512;

    private ActivityType type;
    private StatusDisplay statusDisplay;

    private String details, detailsUrl;
    private String state, stateUrl;

    private Assets assets;
    private Timestamps timestamps;
    private Party party;
    private String joinSecret;
    private String spectateSecret;
    private final List<Button> buttons = new ArrayList<>();

    /** Sets the type of the activity, Discord uses {@link ActivityType#Playing} by default */
    public void setType(ActivityType type) {
        this.type = type;
    }

    /** Sets which text is shown in the member list, Discord uses {@link StatusDisplay#Name} by default */
    public void setStatusDisplay(StatusDisplay statusDisplay) {
        this.statusDisplay = statusDisplay;
    }

    public void setDetails(String details) {
        this.details = details;
    }

    /** Sets the http(s) link opened by clicking on the details, null to remove it */
    public void setDetailsUrl(String url) {
        detailsUrl = checkUrl(url);
    }

    public void setState(String state) {
        this.state = state;
    }

    /** Sets the http(s) link opened by clicking on the state, null to remove it */
    public void setStateUrl(String url) {
        stateUrl = checkUrl(url);
    }

    public void setLargeImage(String key, String text) {
        if (assets == null) assets = new Assets();
        assets.large_image = key;
        assets.large_text = text;
    }

    /** Sets the http(s) link opened by clicking on the large image, null to remove it */
    public void setLargeImageUrl(String url) {
        if (assets == null) assets = new Assets();
        assets.large_url = checkUrl(url);
    }

    public void setSmallImage(String key, String text) {
        if (assets == null) assets = new Assets();
        assets.small_image = key;
        assets.small_text = text;
    }

    /** Sets the http(s) link opened by clicking on the small image, null to remove it */
    public void setSmallImageUrl(String url) {
        if (assets == null) assets = new Assets();
        assets.small_url = checkUrl(url);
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
     * Adds a button which opens a link. Discord allows at most {@value #MAX_BUTTONS} and they can't be combined with {@link #setJoinSecret(String)} or {@link #setSpectateSecret(String)}.
     * @param label the text of the button, at most {@value #MAX_BUTTON_LABEL_LENGTH} characters
     * @param url the http(s) link to open, at most {@value #MAX_BUTTON_URL_LENGTH} characters
     */
    public void addButton(String label, String url) {
        if (buttons.size() >= MAX_BUTTONS) throw new IllegalStateException("Rich presence can have at most " + MAX_BUTTONS + " buttons");
        if (label == null || label.isBlank() || label.length() > MAX_BUTTON_LABEL_LENGTH) throw new IllegalArgumentException("Button label needs to have 1 to " + MAX_BUTTON_LABEL_LENGTH + " characters");
        if (url == null || url.length() > MAX_BUTTON_URL_LENGTH) throw new IllegalArgumentException("Button url needs to have 1 to " + MAX_BUTTON_URL_LENGTH + " characters");

        buttons.add(new Button(label, checkUrl(url)));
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

    /**
     * Lets other users spectate. Can't be combined with {@link #addButton(String, String)}.
     * @param spectateSecret passed to {@link DiscordIPC#setOnSpectate(java.util.function.Consumer)} of the user who spectates, needs to be different from the join secret and party id. Null to disable spectating.
     */
    public void setSpectateSecret(String spectateSecret) {
        this.spectateSecret = spectateSecret;
    }

    /** @throws IllegalStateException if the presence has a combination of values which Discord doesn't accept */
    public JsonObject toJson() {
        if ((joinSecret != null || spectateSecret != null) && !buttons.isEmpty()) throw new IllegalStateException("Discord doesn't allow buttons and secrets at the same time");
        if (joinSecret != null) {
            if (party == null) throw new IllegalStateException("Join secret requires a party");
            if (joinSecret.equals(party.id())) throw new IllegalStateException("Join secret needs to be different from the party id");
        }
        if (spectateSecret != null && (spectateSecret.equals(joinSecret) || (party != null && spectateSecret.equals(party.id())))) throw new IllegalStateException("Spectate secret needs to be different from the join secret and party id");

        // Main
        JsonObject o = new JsonObject();

        if (type != null) o.addProperty("type", type.id);
        if (statusDisplay != null) o.addProperty("status_display_type", statusDisplay.ordinal());
        if (details != null) o.addProperty("details", details);
        if (detailsUrl != null) o.addProperty("details_url", detailsUrl);
        if (state != null) o.addProperty("state", state);
        if (stateUrl != null) o.addProperty("state_url", stateUrl);

        // Assets
        if (assets != null) {
            JsonObject a = new JsonObject();

            if (assets.large_image != null) a.addProperty("large_image", assets.large_image);
            if (assets.large_text != null) a.addProperty("large_text", assets.large_text);
            if (assets.large_url != null) a.addProperty("large_url", assets.large_url);
            if (assets.small_image != null) a.addProperty("small_image", assets.small_image);
            if (assets.small_text != null) a.addProperty("small_text", assets.small_text);
            if (assets.small_url != null) a.addProperty("small_url", assets.small_url);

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
        if (joinSecret != null || spectateSecret != null) {
            JsonObject s = new JsonObject();
            if (joinSecret != null) s.addProperty("join", joinSecret);
            if (spectateSecret != null) s.addProperty("spectate", spectateSecret);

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

    private static String checkUrl(String url) {
        if (url != null && !url.startsWith("https://") && !url.startsWith("http://")) throw new IllegalArgumentException("Url needs to be a http(s) link");
        return url;
    }

    public static class Assets {
        public String large_image, large_text, large_url;
        public String small_image, small_text, small_url;
    }

    public static class Timestamps {
        public Long start;
        public Long end;
    }

    private record Party(String id, int size, int max) {}

    private record Button(String label, String url) {}
}
