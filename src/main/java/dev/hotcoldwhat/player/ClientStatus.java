package dev.hotcoldwhat.player;

/** What the server last told this client about its own player. Plain fields so that common mixins can read them. */
public final class ClientStatus {
	public static volatile int thirst = PlayerClimate.MAX_THIRST;
	public static volatile boolean maySprint = true;
	public static volatile float updraft;
	public static volatile float grip;
	public static volatile int rules;
	public static volatile int seasonLength = 8;
	/** 0 to 4; the whole part is the season, starting with spring. */
	public static volatile float year;
	public static volatile boolean mayChangeRules;

	private ClientStatus() {
	}

	public static boolean rule(int index) {
		return (rules & 1 << index) != 0;
	}

	public static void reset() {
		thirst = PlayerClimate.MAX_THIRST;
		maySprint = true;
		updraft = 0;
		rules = 0;
		mayChangeRules = false;
	}
}
