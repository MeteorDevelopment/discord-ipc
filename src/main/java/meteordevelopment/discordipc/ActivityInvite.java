package meteordevelopment.discordipc;

/**
 * An invite received from another user, it has to be accepted inside Discord.
 * Everything apart from the user can be missing, in which case it is null or 0.
 */
public record ActivityInvite(IPCUser user, String applicationName, String partyId, int partySize, int partyMax, String channelId, String messageId) {
}
