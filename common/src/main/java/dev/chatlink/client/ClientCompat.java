package dev.chatlink.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Client API differences between Minecraft 26.x versions: up to 26.2 the open screen and the
 * toast manager live on Minecraft itself (mc.screen, getToastManager()); from 26.3 on Gui
 * (mc.gui.screen(), toastManager()). Looked up once by name.
 */
public final class ClientCompat {
	private static Field screenField;
	private static Method screenGetter;
	private static Method setScreen;
	private static Object setScreenOnGui; // non-null when setScreen lives on Gui
	private static Method toasts;
	private static boolean toastsOnGui;
	private static boolean ready;

	private ClientCompat() {
	}

	private static synchronized void init(Minecraft mc) {
		if (ready) return;
		try {
			screenField = Minecraft.class.getField("screen");
		} catch (NoSuchFieldException e) {
			screenGetter = method(mc.gui.getClass(), "screen");
		}
		setScreen = method(Minecraft.class, "setScreen", Screen.class);
		if (setScreen == null) {
			setScreen = method(mc.gui.getClass(), "setScreen", Screen.class);
			setScreenOnGui = Boolean.TRUE;
		}
		toasts = method(Minecraft.class, "getToastManager");
		if (toasts == null) {
			toasts = method(mc.gui.getClass(), "toastManager");
			toastsOnGui = true;
		}
		ready = true;
	}

	public static Screen screen(Minecraft mc) {
		init(mc);
		try {
			return (Screen) (screenField != null ? screenField.get(mc) : screenGetter.invoke(mc.gui));
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	public static void setScreen(Minecraft mc, Screen screen) {
		init(mc);
		try {
			setScreen.invoke(setScreenOnGui != null ? mc.gui : mc, screen);
		} catch (ReflectiveOperationException ignored) {
		}
	}

	public static ToastManager toasts(Minecraft mc) {
		init(mc);
		try {
			return (ToastManager) toasts.invoke(toastsOnGui ? mc.gui : mc);
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	/**
	 * A UI sound at the given pitch: forUI(Holder, pitch) up to 26.3, forUI(Holder, volume, pitch)
	 * from 26.4.
	 */
	public static net.minecraft.client.resources.sounds.SimpleSoundInstance uiSound(net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound, float pitch) {
		Class<?> c = net.minecraft.client.resources.sounds.SimpleSoundInstance.class;
		try {
			Method m = method(c, "forUI", net.minecraft.core.Holder.class, float.class, float.class);
			if (m != null) return (net.minecraft.client.resources.sounds.SimpleSoundInstance) m.invoke(null, sound, 1.0f, pitch);
			m = method(c, "forUI", net.minecraft.core.Holder.class, float.class);
			return (net.minecraft.client.resources.sounds.SimpleSoundInstance) m.invoke(null, sound, pitch);
		} catch (ReflectiveOperationException | NullPointerException e) {
			return null;
		}
	}

	private static Method method(Class<?> c, String name, Class<?>... args) {
		try {
			return c.getMethod(name, args);
		} catch (NoSuchMethodException e) {
			return null;
		}
	}
}
