package dev.hotcoldwhat.player;

/** What the server last told this client about its own player. Plain fields so that common mixins can read them. */
public final class ClientStatus {
	public static volatile int thirst = PlayerClimate.MAX_THIRST;
	public static volatile float updraft;
	public static volatile int rules;
	public static volatile boolean mayChangeRules;

	private ClientStatus() {
	}

	public static boolean rule(int index) {
		return (rules & 1 << index) != 0;
	}

	public static void reset() {
		thirst = PlayerClimate.MAX_THIRST;
		updraft = 0;
		rules = 0;
		mayChangeRules = false;
	}
}
