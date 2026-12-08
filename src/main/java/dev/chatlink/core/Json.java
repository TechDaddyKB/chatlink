package dev.chatlink.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Shared Gson instances and atomic file helpers. */
public final class Json {
	/** Compact output for the wire: one line, stable key order (LinkedHashMap). */
	public static final Gson WIRE = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();
	/** Pretty output for files people may open. */
	public static final Gson FILE = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

	private Json() {
	}

	public static <T> T read(Path file, Class<T> type) {
		try {
			if (!Files.isRegularFile(file)) return null;
			return FILE.fromJson(Files.readString(file, StandardCharsets.UTF_8), type);
		} catch (Exception e) {
			dev.chatlink.ChatLink.LOG.warn("Could not read {}: {}", file, e.toString());
			return null;
		}
	}

	/** Writes to a temp file then moves it over the target, so a crash never leaves half a file. */
	public static void write(Path file, Object value) {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, FILE.toJson(value), StandardCharsets.UTF_8);
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			dev.chatlink.ChatLink.LOG.error("Could not write {}", file, e);
		}
	}
}
