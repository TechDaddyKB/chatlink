package dev.chatlink.core.transport;

import dev.chatlink.ChatLink;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * WebSocket client built on the JDK's java.net.http (no extra libraries). Connects to Cuebot's
 * custom WebSocket server and keeps trying again every N seconds, forever, until stopped.
 * Uses no Minecraft classes, so a dedicated-server build can reuse it as is.
 */
public final class WsTransport implements Transport {
	private final Supplier<String> url;
	private final IntSupplier retrySeconds;
	private final Listener listener;
	private final ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "ChatLink-WebSocket");
		t.setDaemon(true);
		return t;
	});
	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).executor(exec).build();

	private volatile State state = State.DISABLED;
	private volatile WebSocket socket;
	private volatile long retryAt;
	private ScheduledFuture<?> retryTask;
	/** Increments on every connect attempt; callbacks from older sockets are ignored. */
	private int generation;
	/** Sends are chained so frames never interleave (the JDK allows one outstanding send). */
	private CompletableFuture<WebSocket> sendChain = CompletableFuture.completedFuture(null);

	public WsTransport(Supplier<String> url, IntSupplier retrySeconds, Listener listener) {
		this.url = url;
		this.retrySeconds = retrySeconds;
		this.listener = listener;
	}

	@Override
	public void start() {
		exec.execute(() -> {
			if (state == State.DISABLED) connect();
		});
	}

	@Override
	public void stop() {
		exec.execute(() -> {
			generation++;
			cancelRetry();
			closeSocket("stopped");
			state = State.DISABLED;
		});
	}

	@Override
	public void reconnectNow() {
		exec.execute(() -> {
			generation++;
			cancelRetry();
			closeSocket("reconnect");
			connect();
		});
	}

	@Override
	public boolean send(String text) {
		WebSocket ws = socket;
		if (ws == null || state != State.CONNECTED) return false;
		synchronized (this) {
			sendChain = sendChain
				.handle((w, err) -> null)
				.thenCompose(ignored -> ws.sendText(text, true))
				.whenComplete((w, err) -> {
					if (err != null) ChatLink.LOG.debug("ChatLink send failed: {}", err.toString());
				});
		}
		return true;
	}

	@Override
	public State state() {
		return state;
	}

	@Override
	public int secondsUntilRetry() {
		if (state != State.RETRYING) return 0;
		return (int) Math.max(0, (retryAt - System.currentTimeMillis() + 999) / 1000);
	}

	// ---------------------------------------------------------------- internals (exec thread)

	private void connect() {
		final int gen = ++generation;
		URI uri;
		try {
			uri = URI.create(url.get().trim());
			String scheme = uri.getScheme();
			if (scheme == null || !(scheme.equals("ws") || scheme.equals("wss"))) throw new IllegalArgumentException("address must start with ws://");
		} catch (Exception e) {
			ChatLink.LOG.warn("ChatLink: bad Cuebot address '{}': {}", url.get(), e.getMessage());
			scheduleRetry(gen);
			return;
		}
		state = State.CONNECTING;
		http.newWebSocketBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.buildAsync(uri, new Receiver(gen))
			.whenCompleteAsync((ws, err) -> {
				if (gen != generation) {
					if (ws != null) ws.abort();
					return;
				}
				if (err != null) {
					ChatLink.LOG.info("ChatLink: could not reach Cuebot at {} ({}); retrying in {} s", uri, rootMessage(err), retrySeconds.getAsInt());
					scheduleRetry(gen);
					return;
				}
				socket = ws;
				state = State.CONNECTED;
				ChatLink.LOG.info("ChatLink: connected to Cuebot at {}", uri);
				safe(listener::onConnected);
			}, exec);
	}

	private void lost(int gen, String reason) {
		exec.execute(() -> {
			if (gen != generation || state == State.DISABLED) return;
			socket = null;
			ChatLink.LOG.info("ChatLink: connection to Cuebot lost ({}); retrying in {} s", reason, retrySeconds.getAsInt());
			safe(() -> listener.onDisconnected(reason));
			scheduleRetry(gen);
		});
	}

	private void scheduleRetry(int gen) {
		cancelRetry();
		state = State.RETRYING;
		int secs = Math.max(1, retrySeconds.getAsInt());
		retryAt = System.currentTimeMillis() + secs * 1000L;
		retryTask = exec.schedule(() -> {
			if (gen == generation && state == State.RETRYING) connect();
		}, secs, TimeUnit.SECONDS);
	}

	private void cancelRetry() {
		if (retryTask != null) retryTask.cancel(false);
		retryTask = null;
	}

	private void closeSocket(String why) {
		WebSocket ws = socket;
		socket = null;
		if (ws != null) {
			try {
				ws.sendClose(WebSocket.NORMAL_CLOSURE, why).orTimeout(2, TimeUnit.SECONDS).exceptionally(e -> {
					ws.abort();
					return null;
				});
			} catch (Exception e) {
				ws.abort();
			}
		}
	}

	private static String rootMessage(Throwable t) {
		while (t.getCause() != null) t = t.getCause();
		return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
	}

	private static void safe(Runnable r) {
		try {
			r.run();
		} catch (Throwable t) {
			ChatLink.LOG.error("ChatLink: listener failed", t);
		}
	}

	private final class Receiver implements WebSocket.Listener {
		private final int gen;
		private final StringBuilder partial = new StringBuilder();

		Receiver(int gen) {
			this.gen = gen;
		}

		@Override
		public void onOpen(WebSocket webSocket) {
			webSocket.request(1);
		}

		@Override
		public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
			partial.append(data);
			if (last) {
				String text = partial.toString();
				partial.setLength(0);
				if (gen == generation) safe(() -> listener.onMessage(text));
			}
			webSocket.request(1);
			return null;
		}

		@Override
		public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
			lost(gen, "closed " + statusCode + (reason == null || reason.isEmpty() ? "" : " " + reason));
			return null;
		}

		@Override
		public void onError(WebSocket webSocket, Throwable error) {
			lost(gen, rootMessage(error));
		}
	}
}
