package dev.chatlink.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;

/**
 * Client calls that moved between Minecraft versions (switched per version at build time): the
 * open screen and the toasts live on Minecraft up to 26.1.2 and on Gui from 26.2; the toast holder
 * is ToastComponent before 1.21.2; forUI takes a volume from 26.4.
 */
public final class ClientCompat {
	private ClientCompat() {
	}

	public static Screen screen(Minecraft mc) {
		//? if >=26.2 {
		return mc.gui.screen();
		//?} else {
		//: return mc.screen;
		//?}
	}

	public static void setScreen(Minecraft mc, Screen screen) {
		//? if >=26.2 {
		mc.gui.setScreen(screen);
		//?} else {
		//: mc.setScreen(screen);
		//?}
	}

	//? if >=26.2 {
	public static net.minecraft.client.gui.components.toasts.ToastManager toasts(Minecraft mc) {
		return mc.gui.toastManager();
	}
	//?} elif >=1.21.2 {
	//: public static net.minecraft.client.gui.components.toasts.ToastManager toasts(Minecraft mc) {
		//: return mc.getToastManager();
	//: }
	//?} else {
	//: public static net.minecraft.client.gui.components.toasts.ToastComponent toasts(Minecraft mc) {
		//: return mc.getToasts();
	//: }
	//?}

	/** A UI sound at the given pitch. */
	public static SimpleSoundInstance uiSound(Holder<SoundEvent> sound, float pitch) {
		//? if >=26.4 {
		//: return SimpleSoundInstance.forUI(sound, 1.0f, pitch);
		//?} else {
		return SimpleSoundInstance.forUI(sound, pitch);
		//?}
	}
}
