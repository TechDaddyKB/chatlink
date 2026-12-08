package dev.chatlink.client.config;

import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.client.ClientCompat;
import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.server.effect.Effect;
import dev.chatlink.server.effect.EffectRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * ChatLink's own settings screen, built only from vanilla widgets so it works on every loader and
 * every 26.x version without extra mods. A menu of pages; each page is a list of rows (label on the
 * left, control on the right), split into pages when the window is too short. Saved on Done.
 */
public final class ConfigScreen extends Screen {
	private static final int ROW = 24;

	private final Screen parent;
	private final ChatLinkConfig c;
	private final List<Page> pages = new ArrayList<>();
	private Page open;
	private int offset;

	public ConfigScreen(Screen parent) {
		super(Component.literal("ChatLink settings"));
		this.parent = parent;
		this.c = ChatLinkRuntime.get().config;
		buildPages();
	}

	// ------------------------------------------------------------------ pages

	private void buildPages() {
		ChatLinkConfig d = new ChatLinkConfig();
		page("Connection",
			bool("Connect to the bot", "Turn the WebSocket connection on or off.", () -> c.connectionEnabled, v -> c.connectionEnabled = v),
			text("Bot address", "WebSocket address of your bot's server, e.g. " + d.serverUrl, () -> c.serverUrl, v -> c.serverUrl = v.trim()),
			number("Retry every (s)", "Wait between connection attempts.", 5, 600, () -> c.reconnectSeconds, v -> c.reconnectSeconds = v),
			number("Send changed stats every (s)", "Batch interval for stat updates. Big moments are sent at once.", 1, 120, () -> c.statBatchSeconds, v -> c.statBatchSeconds = v),
			bool("Send coordinates", "Include x/y/z in stats. Off keeps your base location off stream.", () -> c.sendPosition, v -> c.sendPosition = v),
			bool("Count non-hardcore worlds", "Add worlds that are not hardcore to lifetime stats.", () -> c.countNonHardcoreWorlds, v -> c.countNonHardcoreWorlds = v));
		page("Danger tiers",
			bool("Helpful", "Gifts, healing, buffs.", () -> c.allowHelpful, v -> c.allowHelpful = v),
			bool("Harmless", "Weather, swap hands, fake creeper hiss...", () -> c.allowHarmless, v -> c.allowHarmless = v),
			bool("Annoying", "Shuffles, junk, bad potions, mouse tricks...", () -> c.allowAnnoying, v -> c.allowAnnoying = v),
			bool("Dangerous", "Lightning, launch, random teleport, fire, stealing...", () -> c.allowDangerous, v -> c.allowDangerous = v),
			bool("Lethal", "TNT at your feet, direct lightning. Runs can end.", () -> c.allowLethal, v -> c.allowLethal = v),
			number("Default effect length (s)", "Used when a timed effect does not say how long.", 1, 3600, () -> c.defaultEffectSeconds, v -> c.defaultEffectSeconds = v),
			number("Longest effect (s)", "Upper limit for any timed effect.", 1, 3600, () -> c.maxEffectSeconds, v -> c.maxEffectSeconds = v));
		List<Row> fx = new ArrayList<>();
		for (Effect e : EffectRegistry.all()) {
			fx.add(bool(e.id(), e.description() + " [" + e.baseTier().key() + "]", () -> c.isEffectEnabled(e.id()), v -> c.effectEnabled.put(e.id(), v)));
		}
		pages.add(new Page("Effects (" + fx.size() + ")", fx));
		page("Mobs",
			bool("Low tier", "Hostile low tier.", () -> c.mobLowEnabled, v -> c.mobLowEnabled = v),
			bool("Medium tier", "Hostile medium tier.", () -> c.mobMediumEnabled, v -> c.mobMediumEnabled = v),
			bool("High tier", "Hostile high tier.", () -> c.mobHighEnabled, v -> c.mobHighEnabled = v),
			bool("Boss tier", "Warden, Wither, Elder Guardian.", () -> c.mobBossEnabled, v -> c.mobBossEnabled = v),
			bool("Passive mobs", "Chickens, cows and friends.", () -> c.passiveMobsEnabled, v -> c.passiveMobsEnabled = v),
			list("Low tier mobs", () -> c.mobsLow, v -> c.mobsLow = v),
			list("Medium tier mobs", () -> c.mobsMedium, v -> c.mobsMedium = v),
			list("High tier mobs", () -> c.mobsHigh, v -> c.mobsHigh = v),
			list("Boss tier mobs", () -> c.mobsBoss, v -> c.mobsBoss = v),
			list("Passive mobs", () -> c.mobsPassive, v -> c.mobsPassive = v),
			number("Most mobs per redeem", "Upper limit for count= (bosses are always 1).", 1, 50, () -> c.maxMobsPerRedeem, v -> c.maxMobsPerRedeem = v),
			number("Spawn distance min", "Blocks from you.", 1, 64, () -> c.spawnMinDistance, v -> c.spawnMinDistance = v),
			number("Spawn distance max", "Blocks from you.", 1, 64, () -> c.spawnMaxDistance, v -> c.spawnMaxDistance = v),
			bool("Hostile mobs target you", "Chat mobs go straight for you.", () -> c.chatMobsTargetPlayer, v -> c.chatMobsTargetPlayer = v));
		page("Gifts",
			list("Junk items", () -> c.giftJunk, v -> c.giftJunk = v),
			list("Useful items", () -> c.giftUseful, v -> c.giftUseful = v),
			list("Rare items", () -> c.giftRare, v -> c.giftRare = v),
			number("Most items per redeem", "Upper limit for count= on gifts.", 1, 2304, () -> c.maxItemsPerRedeem, v -> c.maxItemsPerRedeem = v));
		page("Safety rails",
			bool("Safety rails on", "Hold channel-point effects while unsafe. Bits effects always skip the rails.", () -> c.railsEnabled, v -> c.railsEnabled = v),
			number("Grace after joining (s)", "No harmful effects right after you load in.", 0, 600, () -> c.graceJoinSeconds, v -> c.graceJoinSeconds = v),
			number("Grace after revive/respawn (s)", "Also after a normal respawn in survival.", 0, 600, () -> c.graceReviveSeconds, v -> c.graceReviveSeconds = v),
			number("Grace after dimension change (s)", "", 0, 600, () -> c.graceDimensionSeconds, v -> c.graceDimensionSeconds = v),
			number("Grace after sleeping (s)", "", 0, 600, () -> c.graceSleepSeconds, v -> c.graceSleepSeconds = v),
			number("Low health (half-hearts)", "Dangerous effects and high/boss mobs wait below this.", 0, 40, () -> c.lowHealthThreshold, v -> c.lowHealthThreshold = v),
			number("Gap between harmful effects (s)", "", 0, 600, () -> c.harmfulGapSeconds, v -> c.harmfulGapSeconds = v),
			number("Most live chat mobs", "Spawns wait while this many chat mobs are alive.", 1, 500, () -> c.maxLiveChatMobs, v -> c.maxLiveChatMobs = v));
		page("Queue & revive",
			number("Points: wait up to (s)", "How long a blocked channel-point effect waits before it is refused (refunded).", 0, 600, () -> c.refundWaitSeconds, v -> c.refundWaitSeconds = v),
			bool("Wait while a menu is open", "Treat open inventories and chests like pause.", () -> c.waitWhileInMenus, v -> c.waitWhileInMenus = v),
			number("Bits: seconds between effects", "Queued bits effects run one at a time with this gap.", 0, 600, () -> c.paidSpacingSeconds, v -> c.paidSpacingSeconds = v),
			bool("Bits chaos mode", "Fire every queued bits effect at once.", () -> c.paidChaosMode, v -> c.paidChaosMode = v),
			choice("Hardcore revive mode", "AUTO: respawn normally. CHAT: spectate until chat revives you. IN_PLACE: get back up where you fell.",
				ChatLinkConfig.ReviveMode.values(), () -> c.reviveMode, v -> c.reviveMode = v),
			number("Health after revive (half-hearts)", "", 1, 40, () -> c.reviveHealth, v -> c.reviveHealth = v),
			number("Invulnerable after revive (s)", "", 0, 60, () -> c.reviveInvulnerableSeconds, v -> c.reviveInvulnerableSeconds = v));
		page("Feedback & HUD",
			bool("Chat line", "A line in game chat for each effect.", () -> c.feedbackChatLine, v -> c.feedbackChatLine = v),
			bool("Toast", "A small pop-up for each effect.", () -> c.feedbackToast, v -> c.feedbackToast = v),
			bool("Sound", "A sound for each effect.", () -> c.feedbackSound, v -> c.feedbackSound = v),
			bool("Name tags on chat mobs", "Spawned mobs carry the viewer's name.", () -> c.feedbackNameTags, v -> c.feedbackNameTags = v),
			bool("\"Gift from\" on items", "Gifted items get a lore line with the viewer's name.", () -> c.feedbackGiftLore, v -> c.feedbackGiftLore = v),
			bool("Status line", "Small HUD line with connection, pause and queue.", () -> c.hudEnabled, v -> c.hudEnabled = v),
			choice("Status line corner", "", ChatLinkConfig.HudCorner.values(), () -> c.hudCorner, v -> c.hudCorner = v),
			number("Offset X", "", 0, 1000, () -> c.hudOffsetX, v -> c.hudOffsetX = v),
			number("Offset Y", "", 0, 1000, () -> c.hudOffsetY, v -> c.hudOffsetY = v));
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		int cx = this.width / 2;
		String heading = open == null ? "ChatLink settings" : "ChatLink: " + open.name;
		addRenderableWidget(new StringWidget(cx - 150, 12, 300, 12, Component.literal(heading).withStyle(ChatFormatting.BOLD), this.font));
		if (open == null) {
			int y = 36;
			for (Page p : pages) {
				Page target = p;
				addRenderableWidget(Button.builder(Component.literal(p.name), b -> {
					open = target;
					offset = 0;
					rebuild();
				}).bounds(cx - 100, y, 200, 20).build());
				y += 24;
			}
			addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(cx - 100, this.height - 28, 200, 20).build());
			return;
		}
		int fit = Math.max(1, (this.height - 76) / ROW);
		int y = 36;
		for (int i = offset; i < Math.min(open.rows.size(), offset + fit); i++) {
			open.rows.get(i).add(this, cx, y);
			y += ROW;
		}
		int bottom = this.height - 28;
		if (open.rows.size() > fit) {
			int pageNo = offset / fit + 1, pagesTotal = (open.rows.size() + fit - 1) / fit;
			Button prev = Button.builder(Component.literal("< Prev"), b -> {
				offset = Math.max(0, offset - fit);
				rebuild();
			}).bounds(cx - 155, bottom, 70, 20).build();
			prev.active = offset > 0;
			Button next = Button.builder(Component.literal("Next >"), b -> {
				offset = Math.min(open.rows.size() - 1, offset + fit);
				rebuild();
			}).bounds(cx + 85, bottom, 70, 20).build();
			next.active = offset + fit < open.rows.size();
			addRenderableWidget(prev);
			addRenderableWidget(next);
			addRenderableWidget(new StringWidget(cx - 155, bottom - 14, 310, 12, Component.literal("Page " + pageNo + " of " + pagesTotal).withStyle(ChatFormatting.GRAY), this.font));
		}
		addRenderableWidget(Button.builder(Component.literal("Back"), b -> {
			open = null;
			rebuild();
		}).bounds(cx - 75, bottom, 150, 20).build());
	}

	private void rebuild() {
		clearWidgets();
		init();
	}

	@Override
	public void onClose() {
		ChatLinkRuntime.get().configChanged();
		ClientCompat.setScreen(Minecraft.getInstance(), parent);
	}

	// ------------------------------------------------------------------ rows

	private record Page(String name, List<Row> rows) {
	}

	private interface Row {
		void add(ConfigScreen s, int cx, int y);
	}

	private void page(String name, Row... rows) {
		pages.add(new Page(name, Arrays.asList(rows)));
	}

	private void label(int cx, int y, String name, String desc) {
		StringWidget w = new StringWidget(cx - 155, y + 6, 150, 12, Component.literal(name), this.font);
		if (!desc.isEmpty()) w.setTooltip(Tooltip.create(Component.literal(desc)));
		addRenderableWidget(w);
	}

	private Row bool(String name, String desc, Supplier<Boolean> get, Consumer<Boolean> set) {
		return (s, cx, y) -> {
			s.label(cx, y, name, desc);
			Button b = Button.builder(onOff(get.get()), btn -> {
				set.accept(!get.get());
				btn.setMessage(onOff(get.get()));
			}).bounds(cx + 5, y, 150, 20).build();
			if (!desc.isEmpty()) b.setTooltip(Tooltip.create(Component.literal(desc)));
			s.addRenderableWidget(b);
		};
	}

	private static Component onOff(boolean on) {
		return Component.literal(on ? "ON" : "OFF").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	private <E extends Enum<E>> Row choice(String name, String desc, E[] values, Supplier<E> get, Consumer<E> set) {
		return (s, cx, y) -> {
			s.label(cx, y, name, desc);
			Button b = Button.builder(Component.literal(get.get().name()), btn -> {
				set.accept(values[(get.get().ordinal() + 1) % values.length]);
				btn.setMessage(Component.literal(get.get().name()));
			}).bounds(cx + 5, y, 150, 20).build();
			if (!desc.isEmpty()) b.setTooltip(Tooltip.create(Component.literal(desc)));
			s.addRenderableWidget(b);
		};
	}

	private Row number(String name, String desc, int min, int max, Supplier<Integer> get, Consumer<Integer> set) {
		return (s, cx, y) -> {
			s.label(cx, y, name, desc.isEmpty() ? min + " to " + max : desc + " (" + min + " to " + max + ")");
			EditBox box = new EditBox(s.font, cx + 5, y, 150, 20, Component.literal(name));
			box.setMaxLength(7);
			box.setValue(String.valueOf(get.get()));
			box.setResponder(t -> {
				String digits = t.replaceAll("\\D", "");
				if (digits.isEmpty()) return; // ignore anything that is not a number
				set.accept(Math.max(min, Math.min(max, Integer.parseInt(digits))));
			});
			s.addRenderableWidget(box);
		};
	}

	private Row text(String name, String desc, Supplier<String> get, Consumer<String> set) {
		return (s, cx, y) -> {
			s.label(cx, y, name, desc);
			EditBox box = new EditBox(s.font, cx + 5, y, 150, 20, Component.literal(name));
			box.setMaxLength(256);
			box.setValue(get.get());
			box.setResponder(set);
			s.addRenderableWidget(box);
		};
	}

	/** A list edited as comma-separated text: "zombie, skeleton" or "bread 8, torch 16". */
	private Row list(String name, Supplier<List<String>> get, Consumer<List<String>> set) {
		return (s, cx, y) -> {
			s.label(cx, y, name, "Comma-separated. Mobs like \"zombie\"; items as \"bread 8\".");
			EditBox box = new EditBox(s.font, cx + 5, y, 150, 20, Component.literal(name));
			box.setMaxLength(4000);
			box.setValue(String.join(", ", get.get()));
			box.setResponder(t -> {
				List<String> out = new ArrayList<>();
				for (String part : t.split(",")) if (!part.isBlank()) out.add(part.trim());
				set.accept(out);
			});
			s.addRenderableWidget(box);
		};
	}
}
