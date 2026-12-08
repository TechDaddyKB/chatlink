package dev.chatlink.compat;

import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The few places where Minecraft 26.x versions differ, handled without per-version source:
 * entity types are looked up by id (the constants moved from EntityType to EntityTypes in 26.2),
 * and DisplayInfo accessors are found by name (getTitle() up to 26.2, title() from 26.3).
 */
public final class Compat {
	private static final ConcurrentHashMap<String, Method> METHODS = new ConcurrentHashMap<>();

	private Compat() {
	}

	/** A vanilla entity type by its path, e.g. "wolf". */
	@SuppressWarnings("unchecked")
	public static <T extends net.minecraft.world.entity.Entity> EntityType<T> entity(String path) {
		return (EntityType<T>) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(path));
	}

	public static boolean is(EntityType<?> type, String path) {
		return EntityType.getKey(type).getPath().equals(path);
	}

	public static Component advancementTitle(DisplayInfo d) {
		return (Component) call(d, "title", "getTitle");
	}

	public static String advancementKind(DisplayInfo d) {
		Object t = call(d, "type", "getType");
		return t == null ? "" : ((Enum<?>) t).name().toLowerCase(Locale.ROOT);
	}

	private static Object call(Object target, String... names) {
		String key = target.getClass().getName() + "#" + String.join("/", names);
		Method m = METHODS.computeIfAbsent(key, k -> {
			for (String n : names) {
				try {
					return target.getClass().getMethod(n);
				} catch (NoSuchMethodException ignored) {
				}
			}
			throw new IllegalStateException("None of " + String.join(", ", names) + " on " + target.getClass());
		});
		try {
			return m.invoke(target);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
