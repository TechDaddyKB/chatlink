package dev.chatlink.core.transport;

/** The link to Cuebot. Implementations must be safe to call from any thread. */
public interface Transport {
	enum State { DISABLED, CONNECTING, CONNECTED, RETRYING }

	interface Listener {
		/** Connected (first time or again). Called on a transport thread. */
		void onConnected();

		/** One complete text message. Called on a transport thread. */
		void onMessage(String text);

		void onDisconnected(String reason);
	}

	void start();

	void stop();

	/** Drops the current connection (if any) and connects again now, e.g. after the address changed. */
	void reconnectNow();

	/** Queues a message; silently dropped when not connected. Returns false if dropped. */
	boolean send(String text);

	State state();

	/** Seconds until the next connection attempt while retrying, else 0. */
	int secondsUntilRetry();
}
