package dev.chatlink.compat;

import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

import java.util.Locale;

/**
 * Small differences between Minecraft versions: entity types are looked up by id (the constants
 * moved from EntityType to EntityTypes in 26.2); the rest are //? version blocks. Class.forName
 * checks are only used for 26.4 classes (absent before, and never obfuscated).
 */
public final class Compat {
	private Compat() {
	}

	/** A vanilla entity type by its path, e.g. "wolf". */
	@SuppressWarnings("unchecked")
	public static <T extends net.minecraft.world.entity.Entity> EntityType<T> entity(String path) {
		return (EntityType<T>) Mc.byId(BuiltInRegistries.ENTITY_TYPE, Mc.id("minecraft", path));
	}

	public static boolean is(EntityType<?> type, String path) {
		return EntityType.getKey(type).getPath().equals(path);
	}

	/**
	 * A command text argument: Minecraft's own StringArgument from 26.4 on (it only accepts its own
	 * argument types there), Brigadier's StringArgumentType before.
	 */
	public static com.mojang.brigadier.arguments.ArgumentType<String> textArgument(boolean greedy) {
		//? if >=26.4 {
		//: return greedy ? net.minecraft.commands.arguments.StringArgument.greedyString() : net.minecraft.commands.arguments.StringArgument.word();
		//?} else {
		return greedy ? com.mojang.brigadier.arguments.StringArgumentType.greedyString() : com.mojang.brigadier.arguments.StringArgumentType.word();
		//?}
	}

	/** 26.4 accepts only its own suggestion providers, so custom tab completion is left out there. */
	public static boolean customSuggestionsAllowed() {
		//? if >=26.4 {
		//: return false;
		//?} else {
		return true;
		//?}
	}

	/** The advancement's display (absent for recipes and hidden roots). */
	public static java.util.Optional<DisplayInfo> advancementDisplay(net.minecraft.advancements.AdvancementHolder a) {
		//? if >=1.20.2 {
		return a.value().display();
		//?} else {
		//: return java.util.Optional.ofNullable(a.getDisplay());
		//?}
	}

	public static String advancementId(net.minecraft.advancements.AdvancementHolder a) {
		//? if >=1.20.2 {
		return a.id().toString();
		//?} else {
		//: return a.getId().toString();
		//?}
	}

	public static Component advancementTitle(DisplayInfo d) {
		//? if >=26.3 {
		return d.title();
		//?} else {
		//: return d.getTitle();
		//?}
	}

	public static String advancementKind(DisplayInfo d) {
		//? if >=26.3 {
		return d.type().name().toLowerCase(Locale.ROOT);
		//?} elif >=1.20.3 {
		//: return d.getType().name().toLowerCase(Locale.ROOT);
		//?} else {
		//: return d.getFrame().name().toLowerCase(Locale.ROOT);
		//?}
	}
}
