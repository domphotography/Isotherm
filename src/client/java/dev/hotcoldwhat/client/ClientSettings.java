package dev.hotcoldwhat.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.hotcoldwhat.HotColdWhat;
import dev.hotcoldwhat.net.Payloads;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;

/** This player's own display settings, kept in config/hotcoldwhat-client.json. */
public final class ClientSettings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static boolean overlay;
	public static int overlayRadius = 4;
	public static boolean fahrenheit;

	private record Stored(boolean overlay, int overlayRadius, boolean fahrenheit) {
	}

	private ClientSettings() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("hotcoldwhat-client.json");
	}

	static void load() {
		if (Files.exists(file())) {
			try {
				Stored s = GSON.fromJson(Files.readString(file()), Stored.class);
				overlay = s.overlay;
				overlayRadius = Math.clamp(s.overlayRadius, 2, Payloads.OverlayRequest.MAX_RADIUS);
				fahrenheit = s.fahrenheit;
			} catch (IOException | RuntimeException e) {
				HotColdWhat.LOGGER.warn("Could not read {}; using the default display settings", file(), e);
			}
		}
	}

	static void save() {
		try {
			Files.writeString(file(), GSON.toJson(new Stored(overlay, overlayRadius, fahrenheit)));
		} catch (IOException e) {
			HotColdWhat.LOGGER.warn("Could not save {}", file(), e);
		}
	}

	public static float inUnit(float celsius) {
		return fahrenheit ? celsius * 1.8F + 32 : celsius;
	}

	public static String unit() {
		return fahrenheit ? "°F" : "°C";
	}

	/** For example 21.5°C, or 1084°C where tenths would be noise. */
	public static String format(float celsius) {
		return number(celsius) + unit();
	}

	public static String number(float celsius) {
		float t = inUnit(celsius);
		return Math.abs(t) >= 99.95F ? Integer.toString(Math.round(t)) : String.format(Locale.ROOT, "%.1f", Math.round(t * 10) / 10F + 0F);
	}

	/** Blue for cold through white and yellow to red for hot. */
	public static int color(float celsius) {
		float[][] stops = {{-20, 0x50, 0x90, 0xFF}, {0, 0x90, 0xDC, 0xFF}, {18, 0xFF, 0xFF, 0xFF}, {35, 0xFF, 0xE8, 0x60}, {60, 0xFF, 0xA0, 0x30}, {150, 0xFF, 0x50, 0x38}};
		if (celsius <= stops[0][0]) {
			return argb(stops[0], stops[0], 0);
		}

		for (int i = 1; i < stops.length; i++) {
			if (celsius <= stops[i][0]) {
				return argb(stops[i - 1], stops[i], (celsius - stops[i - 1][0]) / (stops[i][0] - stops[i - 1][0]));
			}
		}

		return argb(stops[stops.length - 1], stops[stops.length - 1], 0);
	}

	private static int argb(float[] a, float[] b, float f) {
		int color = 0xFF;
		for (int i = 1; i < 4; i++) {
			color = color << 8 | Math.round(a[i] + (b[i] - a[i]) * f);
		}

		return color;
	}
}
