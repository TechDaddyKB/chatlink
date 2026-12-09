package dev.chatlink.fabric;

import dev.chatlink.ChatLink;
import dev.chatlink.client.ChatLinkClientCore;
import dev.chatlink.client.Keybinds;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} else {
//: import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
//?}
//? if >=1.21.6 {
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
//?}
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

/** Fabric client: starts the runtime, registers keys and the status line. */
public final class ChatLinkFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		String version = FabricLoader.getInstance().getModContainer(ChatLink.MOD_ID)
			.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("dev");
		ChatLinkClientCore.init(FabricLoader.getInstance().getConfigDir(), version);
		//? if >=26.1 {
		Keybinds.all().forEach(KeyMappingHelper::registerKeyMapping);
		//?} else {
		//: Keybinds.all().forEach(KeyBindingHelper::registerKeyBinding);
		//?}
		//? if >=1.21.6 {
		HudElementRegistry.addLast(dev.chatlink.compat.Mc.id(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(HudElement.class));
		//?} else {
		//: net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((graphics, tick) -> ChatLinkClientCore.drawHud(graphics));
		//?}
		ClientTickEvents.END_CLIENT_TICK.register(ChatLinkClientCore::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> ChatLinkClientCore.stopping());
	}
}
