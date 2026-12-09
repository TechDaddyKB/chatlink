package dev.chatlink.forge;

import dev.chatlink.ChatLink;
import dev.chatlink.client.ChatLinkClientCore;
import dev.chatlink.client.Keybinds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

/** Forge client: starts the runtime, keys, status line and the settings button in the Mods list. */
final class ChatLinkForgeClient {
	private ChatLinkForgeClient() {
	}

	static void init(FMLJavaModLoadingContext context) {
		//? if >=1.21.6 {
		var mods = context;
		ChatLinkClientCore.init(FMLPaths.CONFIGDIR.get(), context.getContainer().getModInfo().getVersion().toString());
		//?} else {
		//: ModLoadingContext mods = ModLoadingContext.get();
		//: ChatLinkClientCore.init(FMLPaths.CONFIGDIR.get(), mods.getActiveContainer().getModInfo().getVersion().toString());
		//?}
		mods.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
			() -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> ChatLinkClientCore.configScreen(parent)));
		//? if >=1.21.6 {
		// EventBus 7: each event has its own bus. Mod-bus events moved to a static BUS in 1.21.9.
		//? if >=1.21.9 {
		var keys = RegisterKeyMappingsEvent.BUS;
		//?} else {
		//: var keys = RegisterKeyMappingsEvent.getBus(context.getModBusGroup());
		//?}
		keys.addListener(e -> {
			//? if >=1.21.9 {
			KeyMapping.Category.register(Keybinds.CATEGORY.id());
			//?}
			Keybinds.all().forEach(e::register);
		});
		//? if >=1.21.9 {
		net.minecraftforge.client.event.AddGuiOverlayLayersEvent.BUS.addListener(e ->
			e.getLayeredDraw().add(dev.chatlink.compat.Mc.id(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(net.minecraftforge.client.gui.overlay.ForgeLayer.class)));
		//?} elif >=1.21.8 {
		//: net.minecraftforge.client.event.AddGuiOverlayLayersEvent.getBus(context.getModBusGroup()).addListener(e ->
			//: e.getLayeredDraw().add(dev.chatlink.compat.Mc.id(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(net.minecraftforge.client.gui.overlay.ForgeLayer.class)));
		//?} else {
		//: // No HUD layer event on Forge 1.21.6-1.21.7: draw with the chat overlay, which renders every frame.
		//: net.minecraftforge.client.event.CustomizeGuiOverlayEvent.Chat.BUS.addListener((java.util.function.Consumer<net.minecraftforge.client.event.CustomizeGuiOverlayEvent.Chat>) e -> ChatLinkClientCore.drawHud(e.getGuiGraphics()));
		//?}
		TickEvent.ClientTickEvent.Post.BUS.addListener(e -> ChatLinkClientCore.tick(Minecraft.getInstance()));
		GameShuttingDownEvent.BUS.addListener(e -> ChatLinkClientCore.stopping());
		//?} else {
		//: var modBus = context.getModEventBus();
		//: modBus.addListener((RegisterKeyMappingsEvent e) -> Keybinds.all().forEach(e::register));
		//? if >=1.21.1 || =1.20.6 {
		//: modBus.addListener((net.minecraftforge.client.event.AddGuiOverlayLayersEvent e) ->
			//: e.getLayeredDraw().add(dev.chatlink.compat.Mc.id(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(net.minecraft.client.gui.LayeredDraw.Layer.class)));
		//?} elif =1.21 {
		//: // No HUD layer event on Forge 1.21: draw with the chat overlay, which renders every frame.
		//: net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.CustomizeGuiOverlayEvent.Chat e) -> ChatLinkClientCore.drawHud(e.getGuiGraphics()));
		//?} else {
		//: modBus.addListener((net.minecraftforge.client.event.RegisterGuiOverlaysEvent e) ->
			//: e.registerAboveAll("status", ChatLinkClientCore.hudLayer(net.minecraftforge.client.gui.overlay.IGuiOverlay.class)));
		//?}
		//: var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
		//: bus.addListener((TickEvent.ClientTickEvent e) -> {
			//: if (e.phase == TickEvent.Phase.END) ChatLinkClientCore.tick(Minecraft.getInstance());
		//: });
		//: bus.addListener((GameShuttingDownEvent e) -> ChatLinkClientCore.stopping());
		//?}
	}
}
