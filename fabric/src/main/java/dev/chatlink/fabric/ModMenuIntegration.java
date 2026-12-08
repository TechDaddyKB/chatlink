package dev.chatlink.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.chatlink.client.ChatLinkClientCore;

/** The settings button in Mod Menu's list. */
public final class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return ChatLinkClientCore::configScreen;
	}
}
