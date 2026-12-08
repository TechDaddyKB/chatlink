package dev.chatlink.client.config;

import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.server.effect.Effect;
import dev.chatlink.server.effect.EffectRegistry;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.ListOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerFieldControllerBuilder;
import dev.isxander.yacl3.api.controller.StringControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The Mod Menu settings screen (YACL). Every change is saved to config/chatlink/chatlink.json. */
final class ConfigScreen {
	private static final ChatLinkConfig DEFAULTS = new ChatLinkConfig();

	private ConfigScreen() {
	}

	static Screen create(Screen parent) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		ChatLinkConfig c = rt.config;
		return YetAnotherConfigLib.createBuilder()
			.title(Component.literal("ChatLink"))
			.category(ConfigCategory.createBuilder().name(Component.literal("Connection"))
				.option(bool("Connect to Cuebot", "Turn the WebSocket connection on or off.", DEFAULTS.connectionEnabled, () -> c.connectionEnabled, v -> c.connectionEnabled = v))
				.option(text("Cuebot address", "WebSocket address of the Cuebot custom server, e.g. ws://127.0.0.1:9000/", DEFAULTS.serverUrl, () -> c.serverUrl, v -> c.serverUrl = v.trim()))
				.option(integer("Retry every (seconds)", "Wait between connection attempts.", DEFAULTS.reconnectSeconds, 5, 600, () -> c.reconnectSeconds, v -> c.reconnectSeconds = v))
				.option(integer("Send changed stats every (seconds)", "Batch interval for stat updates. Big moments are sent at once.", DEFAULTS.statBatchSeconds, 1, 120, () -> c.statBatchSeconds, v -> c.statBatchSeconds = v))
				.option(bool("Send coordinates", "Include x/y/z in stats. Turn off to keep your base location off stream.", DEFAULTS.sendPosition, () -> c.sendPosition, v -> c.sendPosition = v))
				.option(bool("Count non-hardcore worlds", "Add worlds that are not hardcore to lifetime stats (off keeps test worlds out).", DEFAULTS.countNonHardcoreWorlds, () -> c.countNonHardcoreWorlds, v -> c.countNonHardcoreWorlds = v))
				.build())
			.category(ConfigCategory.createBuilder().name(Component.literal("Chat effects"))
				.group(OptionGroup.createBuilder().name(Component.literal("Danger tiers chat may use"))
					.option(bool("Helpful", "Gifts, healing, buffs.", DEFAULTS.allowHelpful, () -> c.allowHelpful, v -> c.allowHelpful = v))
					.option(bool("Harmless", "Weather, swap hands, fake creeper hiss…", DEFAULTS.allowHarmless, () -> c.allowHarmless, v -> c.allowHarmless = v))
					.option(bool("Annoying", "Shuffles, junk, bad potions, mouse tricks…", DEFAULTS.allowAnnoying, () -> c.allowAnnoying, v -> c.allowAnnoying = v))
					.option(bool("Dangerous", "Lightning, launch, random teleport, fire, stealing…", DEFAULTS.allowDangerous, () -> c.allowDangerous, v -> c.allowDangerous = v))
					.option(bool("Lethal", "TNT at your feet, direct lightning. Runs can end.", DEFAULTS.allowLethal, () -> c.allowLethal, v -> c.allowLethal = v))
					.build())
				.group(effectToggles(c))
				.option(integer("Default effect length (s)", "Used when a timed effect does not say how long.", DEFAULTS.defaultEffectSeconds, 1, 3600, () -> c.defaultEffectSeconds, v -> c.defaultEffectSeconds = v))
				.option(integer("Longest effect (s)", "Upper limit for any timed effect.", DEFAULTS.maxEffectSeconds, 1, 3600, () -> c.maxEffectSeconds, v -> c.maxEffectSeconds = v))
				.build())
			.category(ConfigCategory.createBuilder().name(Component.literal("Mobs"))
				.option(bool("Low tier", "Hostile low tier on/off.", DEFAULTS.mobLowEnabled, () -> c.mobLowEnabled, v -> c.mobLowEnabled = v))
				.option(bool("Medium tier", "Hostile medium tier on/off.", DEFAULTS.mobMediumEnabled, () -> c.mobMediumEnabled, v -> c.mobMediumEnabled = v))
				.option(bool("High tier", "Hostile high tier on/off.", DEFAULTS.mobHighEnabled, () -> c.mobHighEnabled, v -> c.mobHighEnabled = v))
				.option(bool("Boss tier", "Warden, Wither… on/off.", DEFAULTS.mobBossEnabled, () -> c.mobBossEnabled, v -> c.mobBossEnabled = v))
				.option(bool("Passive mobs", "Chickens, cows and friends.", DEFAULTS.passiveMobsEnabled, () -> c.passiveMobsEnabled, v -> c.passiveMobsEnabled = v))
				.option(integer("Most mobs per redeem", "Upper limit for count= (bosses are always 1).", DEFAULTS.maxMobsPerRedeem, 1, 50, () -> c.maxMobsPerRedeem, v -> c.maxMobsPerRedeem = v))
				.option(integer("Spawn distance min", "Blocks from you.", DEFAULTS.spawnMinDistance, 1, 64, () -> c.spawnMinDistance, v -> c.spawnMinDistance = v))
				.option(integer("Spawn distance max", "Blocks from you.", DEFAULTS.spawnMaxDistance, 1, 64, () -> c.spawnMaxDistance, v -> c.spawnMaxDistance = v))
				.option(bool("Hostile mobs target you", "Chat mobs go straight for you.", DEFAULTS.chatMobsTargetPlayer, () -> c.chatMobsTargetPlayer, v -> c.chatMobsTargetPlayer = v))
				.group(list("Low tier mobs", DEFAULTS.mobsLow, () -> c.mobsLow, v -> c.mobsLow = v))
				.group(list("Medium tier mobs", DEFAULTS.mobsMedium, () -> c.mobsMedium, v -> c.mobsMedium = v))
				.group(list("High tier mobs", DEFAULTS.mobsHigh, () -> c.mobsHigh, v -> c.mobsHigh = v))
				.group(list("Boss tier mobs", DEFAULTS.mobsBoss, () -> c.mobsBoss, v -> c.mobsBoss = v))
				.group(list("Passive mobs", DEFAULTS.mobsPassive, () -> c.mobsPassive, v -> c.mobsPassive = v))
				.build())
			.category(ConfigCategory.createBuilder().name(Component.literal("Gifts"))
				.option(integer("Most items per redeem", "Upper limit for count= on gifts.", DEFAULTS.maxItemsPerRedeem, 1, 2304, () -> c.maxItemsPerRedeem, v -> c.maxItemsPerRedeem = v))
				.group(list("Junk (\"item count\")", DEFAULTS.giftJunk, () -> c.giftJunk, v -> c.giftJunk = v))
				.group(list("Useful (\"item count\")", DEFAULTS.giftUseful, () -> c.giftUseful, v -> c.giftUseful = v))
				.group(list("Rare (\"item count\")", DEFAULTS.giftRare, () -> c.giftRare, v -> c.giftRare = v))
				.build())
			.category(ConfigCategory.createBuilder().name(Component.literal("Safety rails"))
				.option(bool("Safety rails on", "Hold channel-point effects while unsafe. Bits effects always skip the rails.", DEFAULTS.railsEnabled, () -> c.railsEnabled, v -> c.railsEnabled = v))
				.option(integer("Grace after joining (s)", "No harmful effects right after you load in.", DEFAULTS.graceJoinSeconds, 0, 600, () -> c.graceJoinSeconds, v -> c.graceJoinSeconds = v))
				.option(integer("Grace after revive or respawn (s)", "Also used after a normal respawn in regular survival.", DEFAULTS.graceReviveSeconds, 0, 600, () -> c.graceReviveSeconds, v -> c.graceReviveSeconds = v))
				.option(integer("Grace after dimension change (s)", "", DEFAULTS.graceDimensionSeconds, 0, 600, () -> c.graceDimensionSeconds, v -> c.graceDimensionSeconds = v))
				.option(integer("Grace after sleeping (s)", "", DEFAULTS.graceSleepSeconds, 0, 600, () -> c.graceSleepSeconds, v -> c.graceSleepSeconds = v))
				.option(integer("Low health (half-hearts)", "Dangerous effects and high/boss mobs wait while health is below this.", DEFAULTS.lowHealthThreshold, 0, 40, () -> c.lowHealthThreshold, v -> c.lowHealthThreshold = v))
				.option(integer("Gap between harmful effects (s)", "", DEFAULTS.harmfulGapSeconds, 0, 600, () -> c.harmfulGapSeconds, v -> c.harmfulGapSeconds = v))
				.option(integer("Most live chat mobs", "Spawns wait while this many chat mobs are alive.", DEFAULTS.maxLiveChatMobs, 1, 500, () -> c.maxLiveChatMobs, v -> c.maxLiveChatMobs = v))
				.build())
			.category(ConfigCategory.createBuilder().name(Component.literal("Queue"))
				.option(integer("Channel points: wait up to (s)", "How long a blocked channel-point effect waits before it is refused (and refunded).", DEFAULTS.refundWaitSeconds, 0, 600, () -> c.refundWaitSeconds, v -> c.refundWaitSeconds = v))
				.option(bool("Wait while a menu is open", "Treat open inventories and chests like pause.", DEFAULTS.waitWhileInMenus, () -> c.waitWhileInMenus, v -> c.waitWhileInMenus = v))
				.option(integer("Bits: seconds between effects", "Queued bits effects run one at a time with this gap.", DEFAULTS.paidSpacingSeconds, 0, 600, () -> c.paidSpacingSeconds, v -> c.paidSpacingSeconds = v))
				.option(bool("Bits chaos mode", "Fire every queued bits effect at once.", DEFAULTS.paidChaosMode, () -> c.paidChaosMode, v -> c.paidChaosMode = v))
				.build())
			.category(ConfigCategory.createBuilder().name(Component.literal("Revive"))
				.option(Option.<ChatLinkConfig.ReviveMode>createBuilder().name(Component.literal("Hardcore revive mode"))
					.description(OptionDescription.of(Component.literal("AUTO: respawn normally (items drop). CHAT: stay a spectator until chat or you revive. IN_PLACE: stand back up where you fell.")))
					.binding(DEFAULTS.reviveMode, () -> c.reviveMode, v -> c.reviveMode = v)
					.controller(o -> EnumControllerBuilder.create(o).enumClass(ChatLinkConfig.ReviveMode.class)).build())
				.option(integer("Health after revive (half-hearts)", "", DEFAULTS.reviveHealth, 1, 40, () -> c.reviveHealth, v -> c.reviveHealth = v))
				.option(integer("Invulnerable after revive (s)", "", DEFAULTS.reviveInvulnerableSeconds, 0, 60, () -> c.reviveInvulnerableSeconds, v -> c.reviveInvulnerableSeconds = v))
				.build())
			.category(ConfigCategory.createBuilder().name(Component.literal("Feedback & HUD"))
				.option(bool("Chat line", "A line in game chat for each effect.", DEFAULTS.feedbackChatLine, () -> c.feedbackChatLine, v -> c.feedbackChatLine = v))
				.option(bool("Toast", "A small pop-up for each effect.", DEFAULTS.feedbackToast, () -> c.feedbackToast, v -> c.feedbackToast = v))
				.option(bool("Sound", "A sound for each effect.", DEFAULTS.feedbackSound, () -> c.feedbackSound, v -> c.feedbackSound = v))
				.option(bool("Name tags on chat mobs", "Spawned mobs carry the viewer's name.", DEFAULTS.feedbackNameTags, () -> c.feedbackNameTags, v -> c.feedbackNameTags = v))
				.option(bool("\"Gift from\" on items", "Gifted items get a lore line with the viewer's name (they then stack only with each other).", DEFAULTS.feedbackGiftLore, () -> c.feedbackGiftLore, v -> c.feedbackGiftLore = v))
				.option(bool("Status line", "Small HUD line with connection, pause and queue.", DEFAULTS.hudEnabled, () -> c.hudEnabled, v -> c.hudEnabled = v))
				.option(Option.<ChatLinkConfig.HudCorner>createBuilder().name(Component.literal("Status line corner"))
					.binding(DEFAULTS.hudCorner, () -> c.hudCorner, v -> c.hudCorner = v)
					.controller(o -> EnumControllerBuilder.create(o).enumClass(ChatLinkConfig.HudCorner.class)).build())
				.option(integer("Offset X", "", DEFAULTS.hudOffsetX, 0, 1000, () -> c.hudOffsetX, v -> c.hudOffsetX = v))
				.option(integer("Offset Y", "", DEFAULTS.hudOffsetY, 0, 1000, () -> c.hudOffsetY, v -> c.hudOffsetY = v))
				.build())
			.save(rt::configChanged)
			.build()
			.generateScreen(parent);
	}

	private static OptionGroup effectToggles(ChatLinkConfig c) {
		OptionGroup.Builder g = OptionGroup.createBuilder().name(Component.literal("Individual effects")).collapsed(true);
		for (Effect e : EffectRegistry.all()) {
			g.option(bool(e.id(), e.description() + " [" + e.baseTier().key() + "]", true,
				() -> c.isEffectEnabled(e.id()), v -> c.effectEnabled.put(e.id(), v)));
		}
		return g.build();
	}

	private static Option<Boolean> bool(String name, String desc, boolean def, Supplier<Boolean> get, Consumer<Boolean> set) {
		return Option.<Boolean>createBuilder().name(Component.literal(name))
			.description(OptionDescription.of(Component.literal(desc)))
			.binding(def, get, set)
			.controller(TickBoxControllerBuilder::create).build();
	}

	private static Option<Integer> integer(String name, String desc, int def, int min, int max, Supplier<Integer> get, Consumer<Integer> set) {
		return Option.<Integer>createBuilder().name(Component.literal(name))
			.description(OptionDescription.of(Component.literal(desc)))
			.binding(def, get, set)
			.controller(o -> IntegerFieldControllerBuilder.create(o).range(min, max)).build();
	}

	private static Option<String> text(String name, String desc, String def, Supplier<String> get, Consumer<String> set) {
		return Option.<String>createBuilder().name(Component.literal(name))
			.description(OptionDescription.of(Component.literal(desc)))
			.binding(def, get, set)
			.controller(StringControllerBuilder::create).build();
	}

	private static ListOption<String> list(String name, List<String> def, Supplier<List<String>> get, Consumer<List<String>> set) {
		return ListOption.<String>createBuilder().name(Component.literal(name))
			.description(OptionDescription.of(Component.literal("One entry per line. Mob ids like \"zombie\"; items as \"bread 8\".")))
			.binding(new ArrayList<>(def), () -> new ArrayList<>(get.get()), v -> set.accept(new ArrayList<>(v)))
			.controller(StringControllerBuilder::create)
			.initial("")
			.collapsed(true)
			.build();
	}
}
