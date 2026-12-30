package meteordevelopment.discordipc;

public class IPCUser {
    private static final String CDN = "https://cdn.discordapp.com/";

    public String id;
    public String username;
    public String global_name;
    public String discriminator;
    public String avatar;
    public boolean bot;
    public String flags;
    public int premium_type;

    /** @return the display name or the username if the user doesn't have one */
    public String getDisplayName() {
        return global_name != null ? global_name : username;
    }

    /** @return link to the user's avatar or to the default one if the user doesn't have one */
    public String getAvatarUrl() {
        if (avatar != null) return CDN + "avatars/" + id + "/" + avatar + (avatar.startsWith("a_") ? ".gif" : ".png");

        // Users who still have a discriminator use a different way to select the default avatar
        boolean legacy = discriminator != null && !discriminator.equals("0");
        long index = legacy ? Integer.parseInt(discriminator) % 5 : (Long.parseLong(id) >> 22) % 6;

        return CDN + "embed/avatars/" + index + ".png";
    }
}
