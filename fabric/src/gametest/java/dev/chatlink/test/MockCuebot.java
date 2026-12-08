package dev.chatlink.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.Predicate;

/** Minimal WebSocket server (RFC 6455 text frames) standing in for Cuebot during the game test. */
final class MockCuebot implements AutoCloseable {
	private final ServerSocket server;
	private final List<JsonObject> inbox = new ArrayList<>();
	private volatile Socket client;
	private volatile boolean closed;

	MockCuebot() throws IOException {
		server = new ServerSocket(0, 4, InetAddress.getLoopbackAddress());
		Thread t = new Thread(this::acceptLoop, "MockCuebot");
		t.setDaemon(true);
		t.start();
	}

	String url() {
		return "ws://127.0.0.1:" + server.getLocalPort() + "/";
	}

	boolean connected() {
		Socket c = client;
		return c != null && !c.isClosed();
	}

	private void acceptLoop() {
		while (!closed) {
			try {
				Socket s = server.accept();
				handshake(s);
				client = s;
				log("** mod connected");
				readLoop(s);
			} catch (IOException e) {
				if (!closed) log("** connection ended: " + e.getMessage());
			}
		}
	}

	private static void handshake(Socket s) throws IOException {
		InputStream in = s.getInputStream();
		StringBuilder req = new StringBuilder();
		while (!req.toString().endsWith("\r\n\r\n")) {
			int b = in.read();
			if (b < 0) throw new IOException("eof in handshake");
			req.append((char) b);
		}
		String key = null;
		for (String line : req.toString().split("\r\n")) {
			if (line.toLowerCase().startsWith("sec-websocket-key:")) key = line.substring(line.indexOf(':') + 1).trim();
		}
		try {
			byte[] sha = MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.ISO_8859_1));
			String resp = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "
				+ Base64.getEncoder().encodeToString(sha) + "\r\n\r\n";
			s.getOutputStream().write(resp.getBytes(StandardCharsets.ISO_8859_1));
			s.getOutputStream().flush();
		} catch (Exception e) {
			throw new IOException(e);
		}
	}

	private void readLoop(Socket s) throws IOException {
		DataInputStream in = new DataInputStream(s.getInputStream());
		StringBuilder partial = new StringBuilder();
		while (true) {
			int b1 = in.read();
			if (b1 < 0) throw new IOException("closed");
			int b2 = in.read();
			int op = b1 & 0x0F;
			long n = b2 & 0x7F;
			if (n == 126) n = in.readUnsignedShort();
			else if (n == 127) n = in.readLong();
			byte[] mask = new byte[4];
			if ((b2 & 0x80) != 0) in.readFully(mask);
			byte[] payload = new byte[(int) n];
			in.readFully(payload);
			for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i % 4];
			if (op == 0x8) {
				s.close();
				throw new IOException("client closed");
			}
			if (op == 0x1 || op == 0x0) {
				partial.append(new String(payload, StandardCharsets.UTF_8));
				if ((b1 & 0x80) != 0) {
					String text = partial.toString();
					partial.setLength(0);
					JsonObject o = JsonParser.parseString(text).getAsJsonObject();
					synchronized (inbox) {
						inbox.add(o);
						inbox.notifyAll();
					}
					log("<- " + (text.length() > 300 ? text.substring(0, 300) + "…" : text));
				}
			}
		}
	}

	synchronized void send(String text) {
		try {
			Socket c = client;
			if (c == null) throw new IllegalStateException("no client");
			byte[] data = text.getBytes(StandardCharsets.UTF_8);
			OutputStream out = c.getOutputStream();
			out.write(0x81);
			if (data.length < 126) out.write(data.length);
			else {
				out.write(126);
				out.write((data.length >> 8) & 0xFF);
				out.write(data.length & 0xFF);
			}
			out.write(data);
			out.flush();
			log("-> " + text);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	/** Drops the connection (the mod should reconnect). */
	void kick() throws IOException {
		Socket c = client;
		client = null;
		if (c != null) c.close();
	}

	int mark() {
		synchronized (inbox) {
			return inbox.size();
		}
	}

	/** First message after {@code from} matching the predicate, waiting up to {@code ms}. */
	JsonObject await(int from, Predicate<JsonObject> p, long ms, String what) {
		long end = System.currentTimeMillis() + ms;
		synchronized (inbox) {
			while (true) {
				for (int i = from; i < inbox.size(); i++) if (p.test(inbox.get(i))) return inbox.get(i);
				long left = end - System.currentTimeMillis();
				if (left <= 0) throw new AssertionError("Timed out waiting for " + what);
				try {
					inbox.wait(left);
				} catch (InterruptedException e) {
					throw new AssertionError(e);
				}
			}
		}
	}

	List<JsonObject> since(int from) {
		synchronized (inbox) {
			return new ArrayList<>(inbox.subList(from, inbox.size()));
		}
	}

	static Predicate<JsonObject> is(String type, String... kv) {
		return o -> {
			if (!o.has("type") || !o.get("type").getAsString().equals(type)) return false;
			for (int i = 0; i + 1 < kv.length; i += 2) {
				if (!o.has(kv[i]) || !o.get(kv[i]).getAsString().equals(kv[i + 1])) return false;
			}
			return true;
		};
	}

	static void log(String s) {
		System.out.println("[MockCuebot] " + s);
	}

	@Override
	public void close() throws IOException {
		closed = true;
		server.close();
		Socket c = client;
		if (c != null) c.close();
	}
}
