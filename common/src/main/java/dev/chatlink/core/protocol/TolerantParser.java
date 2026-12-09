package dev.chatlink.core.protocol;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;

import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads commands from Cuebot. Cuebot fills variables into a text template without escaping them,
 * so a viewer name or message containing quotes can break otherwise valid JSON. Three passes:
 * <ol>
 *   <li>lenient JSON;</li>
 *   <li>key-by-key extraction from broken JSON, where a quoted value ends only at a quote that is
 *       followed by the next {@code "key":} or the closing brace;</li>
 *   <li>the line form {@code cmd key=value key="two words" | free text}.</li>
 * </ol>
 * Returns null when nothing usable is found.
 */
public final class TolerantParser {
	private static final Pattern KEY = Pattern.compile("\"([A-Za-z_][A-Za-z0-9_]*)\"\\s*:\\s*");
	/** Longest command accepted. Real commands are a few hundred characters; anything longer is refused. */
	public static final int MAX_LENGTH = 16_384;

	private TolerantParser() {
	}

	public static Command parse(String raw) {
		if (raw == null || raw.length() > MAX_LENGTH) return null;
		String text = raw.strip();
		if (text.isEmpty()) return null;
		Map<String, String> args = null;
		if (text.startsWith("{")) {
			args = strictish(text);
			if (args == null) args = salvage(text);
		} else {
			args = line(text);
		}
		if (args == null) return null;
		String cmd = args.get("cmd");
		if (cmd == null) cmd = args.get("command");
		if (cmd == null) cmd = args.get("effect_id");
		if (cmd == null || cmd.isBlank()) return null;
		return new Command(cmd.trim().toLowerCase(Locale.ROOT), args, raw);
	}

	@SuppressWarnings("deprecation")
	private static Map<String, String> strictish(String text) {
		try {
			JsonReader reader = new JsonReader(new StringReader(text));
			reader.setLenient(true); // setStrictness needs Gson 2.11, newer than older Minecraft ships
			JsonElement el = JsonParser.parseReader(reader);
			if (!el.isJsonObject()) return null;
			Map<String, String> out = new LinkedHashMap<>();
			for (Map.Entry<String, JsonElement> e : ((JsonObject) el).entrySet()) {
				JsonElement v = e.getValue();
				String s;
				if (v == null || v.isJsonNull()) continue;
				else if (v.isJsonPrimitive()) s = v.getAsString();
				else s = v.toString();
				out.put(e.getKey().toLowerCase(Locale.ROOT), s);
			}
			return out;
		} catch (Exception e) {
			return null;
		}
	}

	/** Pulls {@code "key": value} pairs out of text that is not valid JSON. */
	static Map<String, String> salvage(String text) {
		String body = text.strip();
		if (body.startsWith("{")) body = body.substring(1);
		if (body.endsWith("}")) body = body.substring(0, body.length() - 1);
		Matcher m = KEY.matcher(body);
		// Positions of every key; a value runs until the next real key.
		java.util.List<int[]> keys = new java.util.ArrayList<>();
		java.util.List<String> names = new java.util.ArrayList<>();
		while (m.find()) {
			// Only accept a key at the start or right after a comma (ignoring spaces), so a
			// quoted "x": inside a viewer's message is not taken as a new field.
			int before = m.start() - 1;
			while (before >= 0 && Character.isWhitespace(body.charAt(before))) before--;
			if (before >= 0 && body.charAt(before) != ',') continue;
			if (before >= 0 && !keys.isEmpty() && !endsValue(body, keys.get(keys.size() - 1)[1], before)) continue;
			keys.add(new int[]{m.start(), m.end()});
			names.add(m.group(1));
		}
		if (keys.isEmpty()) return null;
		Map<String, String> out = new LinkedHashMap<>();
		for (int i = 0; i < keys.size(); i++) {
			int start = keys.get(i)[1];
			int end = i + 1 < keys.size() ? keys.get(i + 1)[0] : body.length();
			String v = body.substring(start, end).strip();
			if (v.endsWith(",")) v = v.substring(0, v.length() - 1).strip();
			if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) v = v.substring(1, v.length() - 1);
			else if (v.startsWith("\"")) v = v.substring(1);
			v = v.replace("\\\"", "\"").replace("\\\\", "\\");
			if (v.equals("null")) continue;
			out.put(names.get(i).toLowerCase(Locale.ROOT), v);
		}
		return out;
	}

	/** True if the text between a value start and a comma looks like a complete value. */
	private static boolean endsValue(String body, int valueStart, int comma) {
		String v = body.substring(valueStart, comma).strip();
		if (v.isEmpty()) return false;
		if (v.startsWith("\"")) return v.length() >= 2 && v.endsWith("\"");
		return true;
	}

	static Map<String, String> line(String text) {
		String head = text;
		String tail = null;
		int bar = text.indexOf('|');
		if (bar >= 0) {
			head = text.substring(0, bar);
			tail = text.substring(bar + 1).strip();
		}
		head = head.strip();
		if (head.isEmpty()) return null;
		Map<String, String> out = new LinkedHashMap<>();
		int sp = 0;
		while (sp < head.length() && !Character.isWhitespace(head.charAt(sp))) sp++;
		String cmd = head.substring(0, sp);
		if (cmd.contains("=")) return null;
		out.put("cmd", cmd);
		lineArgs(head.substring(sp), out);
		if (tail != null && !tail.isEmpty()) out.put("msg", tail);
		return out;
	}

	/**
	 * Reads {@code key=value}, {@code key="two words"} and {@code key='two words'} pairs in one pass.
	 * A key is a letter or underscore followed by letters, digits or underscores, directly before an
	 * {@code =}; a quoted value without its closing quote is taken up to the next space, quote
	 * included. (A regular expression did this before, but its matching time grew with the square
	 * of the input length.)
	 */
	static void lineArgs(String s, Map<String, String> out) {
		int n = s.length();
		int i = 0;
		while (i < n) {
			int eq = s.indexOf('=', i);
			if (eq < 0) return;
			int r = eq; // start of the run of key characters right before '='
			while (r > i && isKeyChar(s.charAt(r - 1))) r--;
			int k = r; // a key may not start with a digit
			while (k < eq && !isKeyStart(s.charAt(k))) k++;
			if (k == eq) {
				i = eq + 1;
				continue;
			}
			String key = s.substring(k, eq).toLowerCase(Locale.ROOT);
			int v = eq + 1;
			char q = v < n ? s.charAt(v) : 0;
			int close = (q == '"' || q == '\'') ? s.indexOf(q, v + 1) : -1;
			if (close >= 0) {
				out.put(key, s.substring(v + 1, close));
				i = close + 1;
			} else {
				int end = v;
				while (end < n && !Character.isWhitespace(s.charAt(end))) end++;
				out.put(key, s.substring(v, end));
				i = end;
			}
		}
	}

	private static boolean isKeyStart(char c) {
		return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || c == '_';
	}

	private static boolean isKeyChar(char c) {
		return isKeyStart(c) || (c >= '0' && c <= '9');
	}
}
