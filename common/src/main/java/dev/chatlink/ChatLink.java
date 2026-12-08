package dev.chatlink;

import dev.chatlink.server.ChatLinkServer;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Constants and lookups shared by every loader. */
public final class ChatLink {
	public static final String MOD_ID = "chatlink";
	public static final Logger LOG = LoggerFactory.getLogger("ChatLink");

	private ChatLink() {
	}

	/** The ChatLink state of this server, or null (another server, or none open). */
	public static ChatLinkServer active(MinecraftServer server) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		if (rt == null || server == null) return null;
		ChatLinkServer s = rt.active();
		return s != null && s.server == server ? s : null;
	}
}
