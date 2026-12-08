package dev.chatlink.core.protocol;

import java.util.Locale;
import java.util.Map;

/**
 * One instruction from Cuebot. {@code args} holds every field (keys lower-cased), including the
 * well-known ones that also have their own accessors.
 */
public record Command(String cmd, Map<String, String> args, String raw) {
	public String get(String key) {
		String v = args.get(key.toLowerCase(Locale.ROOT));
		return v == null || v.isBlank() ? null : v.trim();
	}

	public String get(String key, String fallback) {
		String v = get(key);
		return v == null ? fallback : v;
	}

	public int getInt(String key, int fallback) {
		String v = get(key);
		if (v == null) return fallback;
		try {
			return (int) Math.round(Double.parseDouble(v));
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	public double getDouble(String key, double fallback) {
		String v = get(key);
		if (v == null) return fallback;
		try {
			return Double.parseDouble(v);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	public String viewer() {
		String v = get("viewer");
		if (v == null) v = get("user");
		if (v == null) v = get("username");
		return v == null ? "chat" : v;
	}

	public String rewardId() {
		return get("rewardId", "");
	}

	public String redemptionId() {
		return get("redemptionId", "");
	}

	public String reqId() {
		return get("reqId", "");
	}

	/** Free text the viewer typed, if any. */
	public String msg() {
		String v = get("msg");
		if (v == null) v = get("message");
		if (v == null) v = get("userInput");
		return v == null ? "" : v;
	}

	/**
	 * Channel points can be refunded, bits cannot. Explicit {@code refundable} wins; otherwise
	 * {@code source=bits} means no, and a redemption id means yes.
	 */
	public boolean refundable() {
		String r = get("refundable");
		if (r != null) return isTrue(r);
		String src = get("source", "").toLowerCase(Locale.ROOT);
		if (src.contains("bit") || src.contains("cheer") || src.contains("tip") || src.contains("sub")) return false;
		if (src.contains("point") || src.contains("reward")) return true;
		return !redemptionId().isEmpty();
	}

	public static boolean isTrue(String v) {
		if (v == null) return false;
		String s = v.trim().toLowerCase(Locale.ROOT);
		return s.equals("1") || s.equals("true") || s.equals("yes") || s.equals("on") || s.equals("y");
	}
}
