package dev.chatlink.client.hud;

import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.core.ChatLinkConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** A small corner status line: connection, pause, queue sizes and timed-effect countdowns. */
public final class StatusHud {
	private StatusHud() {
	}

	public static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("chatlink", "status"), (g, delta) -> draw(g));
	}

	private record Line(String text, int color) {
	}

	private static void draw(GuiGraphicsExtractor g) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		Minecraft mc = Minecraft.getInstance();
		if (rt == null || !rt.config.hudEnabled || mc.player == null) return;
		List<Line> lines = new ArrayList<>();
		StringBuilder head = new StringBuilder("ChatLink ");
		int color;
		switch (rt.transport.state()) {
			case CONNECTED -> {
				head.append("● live");
				color = 0xFF55FF55;
			}
			case CONNECTING -> {
				head.append("◌ connecting…");
				color = 0xFFFFFF55;
			}
			case RETRYING -> {
				head.append("○ offline, retry ").append(rt.transport.secondsUntilRetry()).append("s");
				color = 0xFFFF5555;
			}
			default -> {
				head.append("○ off");
				color = 0xFFAAAAAA;
			}
		}
		if (rt.panicPaused()) {
			head.append(" · PAUSED");
			color = 0xFFFFAA00;
		}
		int queued = rt.queue.size();
		if (queued > 0) head.append(" · bits ").append(queued);
		if (rt.waitingCount > 0) head.append(" · waiting ").append(rt.waitingCount);
		lines.add(new Line(head.toString(), color));
		long tick = rt.serverTick;
		for (ChatLinkRuntime.Timer t : rt.timers) {
			long left = Math.max(0, (t.endTick() - tick + 19) / 20);
			lines.add(new Line(t.label() + " " + left + "s", 0xFFFFFFFF));
		}

		Font font = mc.font;
		ChatLinkConfig c = rt.config;
		int w = 0;
		for (Line l : lines) w = Math.max(w, font.width(l.text()));
		int h = lines.size() * (font.lineHeight + 1) + 2;
		boolean right = c.hudCorner == ChatLinkConfig.HudCorner.TOP_RIGHT || c.hudCorner == ChatLinkConfig.HudCorner.BOTTOM_RIGHT;
		boolean bottom = c.hudCorner == ChatLinkConfig.HudCorner.BOTTOM_LEFT || c.hudCorner == ChatLinkConfig.HudCorner.BOTTOM_RIGHT;
		int x = right ? g.guiWidth() - w - 4 - c.hudOffsetX : c.hudOffsetX;
		int y = bottom ? g.guiHeight() - h - c.hudOffsetY : c.hudOffsetY;
		g.fill(x - 2, y - 2, x + w + 2, y + h - 1, 0x80000000);
		int ly = y;
		for (Line l : lines) {
			g.text(font, l.text(), x, ly, l.color(), true);
			ly += font.lineHeight + 1;
		}
	}
}
