package dev.chatlink.client;

import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.core.ClientBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Single-player implementation: the integrated server calls straight into the client. */
final class ClientBridgeImpl implements ClientBridge {
	//? if >=1.20.3 {
	private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(4000L);
	//?} else {
	//: private static final SystemToast.SystemToastIds TOAST = SystemToast.SystemToastIds.PERIODIC_NOTIFICATION;
	//?}

	private final AtomicLong menuMillis = new AtomicLong();
	/** Active tricks: id -> end time (ms). Client thread only. */
	private final Map<String, Long> tricks = new HashMap<>();
	private Boolean savedInvert;
	private Double savedSensitivity;
	private int lockedSlot = -1;
	private long lastTick = System.currentTimeMillis();

	@Override
	public void announce(String title, String body, boolean harmful) {
		var cfg = ChatLinkRuntime.get().config;
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (cfg.feedbackToast) SystemToast.addOrUpdate(ClientCompat.toasts(mc), TOAST, Component.literal(title), Component.literal(body));
			if (cfg.feedbackSound) {
				var sound = ClientCompat.uiSound(harmful ? SoundEvents.NOTE_BLOCK_BASS : SoundEvents.NOTE_BLOCK_PLING, harmful ? 0.7f : 1.4f);
				if (sound != null) mc.getSoundManager().play(sound);
			}
		});
	}

	@Override
	public boolean trick(String id, int seconds) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return false;
		mc.execute(() -> start(id, seconds));
		return true;
	}

	@Override
	public void respawn() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.player != null && mc.player.isDeadOrDying()) {
				mc.player.respawn();
				ClientCompat.setScreen(mc, null);
			}
		});
	}

	@Override
	public boolean openSettings() {
		Minecraft mc = Minecraft.getInstance();
		// Opened on the next frame so the chat screen that ran the command has closed first.
		mc.execute(() -> mc.execute(() -> ClientCompat.setScreen(mc, new dev.chatlink.client.config.ConfigScreen(ClientCompat.screen(mc)))));
		return true;
	}

	@Override
	public boolean gamePaused() {
		return Minecraft.getInstance().isPaused();
	}

	@Override
	public boolean inMenu() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level != null && ClientCompat.screen(mc) != null;
	}

	@Override
	public long takeMenuMillis() {
		return menuMillis.getAndSet(0);
	}

	// ---------------------------------------------------------------- client thread

	void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (mc.level != null && ClientCompat.screen(mc) != null) menuMillis.addAndGet(now - lastTick);
		lastTick = now;

		if (tricks.isEmpty()) return;
		if (mc.player == null) {
			tricks.keySet().stream().toList().forEach(this::end);
			return;
		}
		for (String id : tricks.keySet().stream().toList()) {
			if (now >= tricks.get(id)) end(id);
		}
		if (tricks.containsKey("spin")) mc.player.setYRot(mc.player.getYRot() + 18f);
		if (tricks.containsKey("hotbar_lock") && lockedSlot >= 0 && dev.chatlink.compat.Mc.selectedSlot(mc.player.getInventory()) != lockedSlot) {
			dev.chatlink.compat.Mc.setSelectedSlot(mc.player.getInventory(), lockedSlot);
		}
	}

	private void start(String id, int seconds) {
		Minecraft mc = Minecraft.getInstance();
		boolean already = tricks.containsKey(id);
		tricks.put(id, Math.max(tricks.getOrDefault(id, 0L), System.currentTimeMillis() + seconds * 1000L));
		if (already) return;
		switch (id) {
			case "invert_mouse" -> {
				savedInvert = mc.options.invertMouseY().get();
				mc.options.invertMouseY().set(!savedInvert);
			}
			case "slow_mouse" -> {
				savedSensitivity = mc.options.sensitivity().get();
				mc.options.sensitivity().set(Math.min(savedSensitivity, 0.05));
			}
			case "hotbar_lock" -> lockedSlot = mc.player == null ? 0 : dev.chatlink.compat.Mc.selectedSlot(mc.player.getInventory());
			default -> {
			}
		}
	}

	private void end(String id) {
		Minecraft mc = Minecraft.getInstance();
		tricks.remove(id);
		switch (id) {
			case "invert_mouse" -> {
				if (savedInvert != null) mc.options.invertMouseY().set(savedInvert);
				savedInvert = null;
			}
			case "slow_mouse" -> {
				if (savedSensitivity != null) mc.options.sensitivity().set(savedSensitivity);
				savedSensitivity = null;
			}
			case "hotbar_lock" -> lockedSlot = -1;
			default -> {
			}
		}
	}

	/** Puts the player's own settings back (game closing). */
	void endAll() {
		tricks.keySet().stream().toList().forEach(this::end);
	}
}
