package dev.chatlink.core.protocol;

import dev.chatlink.core.Json;

import java.util.LinkedHashMap;
import java.util.Map;

/** Builds one flat outbound message. Every message carries {@code type} and {@code v}. */
public final class Msg {
	public static final int PROTOCOL_VERSION = 1;
	private final Map<String, Object> fields = new LinkedHashMap<>();

	private Msg(String type) {
		fields.put("type", type);
		fields.put("v", PROTOCOL_VERSION);
	}

	public static Msg of(String type) {
		return new Msg(type);
	}

	public Msg put(String key, Object value) {
		fields.put(key, value == null ? "" : value);
		return this;
	}

	public Msg putAll(Map<String, ?> values) {
		values.forEach(this::put);
		return this;
	}

	public String json() {
		return Json.WIRE.toJson(fields);
	}

	@Override
	public String toString() {
		return json();
	}
}
