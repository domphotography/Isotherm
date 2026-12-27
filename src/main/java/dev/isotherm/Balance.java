package dev.isotherm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.Strictness;
import dev.isotherm.sim.SimParams;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** The numbers from isotherm-balance.json5. The bundled copy is the only place that holds defaults. */
public final class Balance {
	public static final String FILE_NAME = "isotherm-balance.json5";
	private static volatile @Nullable Balance current;

	public record MaterialRule(List<String> blocks, float conductivity, float capacity) {
	}

	public record SourceRule(List<String> blocks, boolean lit, float temperature, float power, boolean cold) {
	}

	/** How rock and metal glow. Temperatures in °C. */
	public record Glow(List<String> blocks, float from, float full) {
	}

	public record MeltingRule(List<String> blocks, String to, float temperature, float seconds, float twiceAsFastPer) {
	}

	public record ThawingRule(List<String> blocks, String to, float above, float seconds, float twiceAsFastPer) {
	}

	public record Redstone(float strength1At, float degreesPerStep, float thermostatMargin) {
		public int strength(float temperature) {
			return Float.isNaN(temperature) ? 0 : (int) Math.clamp(Math.floor((temperature - this.strength1At) / this.degreesPerStep) + 1, 0, 15);
		}
	}

	public record Mobs(
			boolean enabled, int ticksBetweenLooks, float worthMovingFor, float burnFactor, float snowGolemMeltsAt, List<String> unburnt, float[] defaultComfort,
			Map<String, float[]> comfort
	) {
		/** Lowest and highest temperature this kind of animal likes. */
		public float[] comfortOf(String id) {
			for (Map.Entry<String, float[]> e : this.comfort.entrySet()) {
				if (matches(e.getKey(), id)) {
					return e.getValue();
				}
			}

			return this.defaultComfort;
		}
	}

	public final SimParams sim;
	public final int rangeChunks;
	public final int rangeSectionsVertical;
	public final long budgetNanos;
	public final List<MaterialRule> materials = new ArrayList<>();
	public final MaterialRule water;
	public final List<SourceRule> sources = new ArrayList<>();
	public final Ambient ambient;
	public final Glow glow;
	public final List<MeltingRule> melting = new ArrayList<>();
	public final List<ThawingRule> thawing = new ArrayList<>();
	public final Redstone redstone;
	public final Mobs mobs;
	public final Cold cold;
	public final Burn burn;
	public final Thirst thirst;
	public final Thermals thermals;
	public final double infraredRange;

	public record Ambient(
			Map<String, float[]> biomes, Map<String, Float> constantBiomes, float[][] biomeCurve, float otherNightDrop, float otherSeasonSwing, float rainDrop, float thunderDrop, float heightFrom,
			float heightDropPerBlock, float caveFrom, float caveFull, float caveTemperature, float deepWarmingFrom, float deepWarmingPerBlock,
			float caveBiomeShare
	) {
		public float fromBiome(float biomeTemperature) {
			float[][] c = this.biomeCurve;
			if (biomeTemperature <= c[0][0]) {
				return c[0][1];
			}

			for (int i = 1; i < c.length; i++) {
				if (biomeTemperature <= c[i][0]) {
					float f = (biomeTemperature - c[i - 1][0]) / (c[i][0] - c[i - 1][0]);
					return c[i - 1][1] + f * (c[i][1] - c[i - 1][1]);
				}
			}

			return c[c.length - 1][1];
		}
	}

	public record Cold(
			float freezeBelow, float secondsAtMinus10, float fastestSeconds, float wetPenalty, float windPenalty, Map<String, Float> insulation
	) {
		/** Ticks of vanilla freezing (140 = frozen solid) gained per game tick. */
		public float freezeRate(float felt) {
			float deficit = this.freezeBelow - felt;
			if (deficit <= 0) {
				return 0;
			}

			float seconds = Math.max(this.fastestSeconds, this.secondsAtMinus10 * 10 / deficit);
			return 140 / (seconds * 20);
		}
	}

	public record Burn(
			float hurtsFrom, float degreesPerDamage, float maxDamage, int ticksBetween, Map<String, Float> boots, float contactConductivity
	) {
		/** Damage from touching a block; poor conductors pass less of their heat on to the skin. */
		public float damage(float blockTemperature, float conductivity, float protection) {
			float feel = conductivity / (conductivity + this.contactConductivity);
			float skin = 30 + (blockTemperature - 30) * feel;
			float excess = skin - this.hurtsFrom - protection;
			return excess < 0 ? 0 : Math.min(this.maxDamage, 1 + excess / this.degreesPerDamage);
		}
	}

	public record Thirst(
			float minutesPerBar, float sprintFactor, float comfortableUpTo, float degreesPerExtraRate, float maxHeatFactor, Map<String, Float> heatRelief, int noSprintAt, int weakAt,
			int damageEverySeconds, int waterBlockDrink, Map<String, Float> drinks
	) {
		/** Thirst points lost per tick. */
		public float drain(float felt, boolean sprinting) {
			float heat = Math.clamp(1 + (felt - this.comfortableUpTo) / this.degreesPerExtraRate, 1, this.maxHeatFactor);
			return 20 / (this.minutesPerBar * 1200) * heat * (sprinting ? this.sprintFactor : 1);
		}
	}

	public record Thermals(float updraftPerDegree, float maxUpdraft, float maxDowndraft, float grip, float plumeAtLava, float plumeHeight) {
		/** Vertical speed of the air, in blocks per tick, for air that differs from ambient by this much. */
		public float updraft(float deviation) {
			return Math.clamp(deviation * this.updraftPerDegree, -this.maxDowndraft, this.maxUpdraft);
		}
	}

	private Balance(JsonObject root) {
		JsonObject s = root.getAsJsonObject("simulation");
		this.sim = new SimParams(
				f(s, "airMixing"), f(s, "surfaceSpread"), f(s, "convection"), f(s, "convectionFullAt"), f(s, "airStill"), f(s, "airToSolid"), f(s, "ceilingFactor"),
				f(s, "sourceSideways"), f(s, "sourceContact"), f(s, "sourceCrust"), f(s, "openAirLoss"),
				f(s, "shelteredLoss"), f(s, "solidLoss"), f(s, "settleDelta"), s.get("settleSteps").getAsInt(),
				f(s, "steadyDrift"), s.get("steadySteps").getAsInt(), f(s, "spreadThreshold")
		);
		this.rangeChunks = s.get("rangeChunks").getAsInt();
		this.rangeSectionsVertical = s.get("rangeSectionsVertical").getAsInt();
		this.budgetNanos = (long) (s.get("budgetMillisPerTick").getAsDouble() * 1_000_000);

		JsonObject a = root.getAsJsonObject("ambient");
		JsonArray curveJson = a.getAsJsonArray("biomeCurve");
		float[][] curve = new float[curveJson.size()][];
		for (int i = 0; i < curve.length; i++) {
			JsonArray point = curveJson.get(i).getAsJsonArray();
			curve[i] = new float[]{point.get(0).getAsFloat(), point.get(1).getAsFloat()};
		}

		Map<String, float[]> biomes = new LinkedHashMap<>();
		a.getAsJsonObject("biomes").entrySet().forEach(e -> {
			JsonArray v = e.getValue().getAsJsonArray();
			biomes.put(e.getKey(), new float[]{v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat()});
		});

		this.ambient = new Ambient(
				biomes, map(a, "constantBiomes"), curve, f(a, "otherNightDrop"), f(a, "otherSeasonSwing"), f(a, "rainDrop"), f(a, "thunderDrop"), f(a, "heightFrom"), f(a, "heightDropPerBlock"),
				f(a, "caveFrom"), f(a, "caveFull"), f(a, "caveTemperature"), f(a, "deepWarmingFrom"), f(a, "deepWarmingPerBlock"), f(a, "caveBiomeShare")
		);

		for (JsonElement e : root.getAsJsonArray("materials")) {
			this.materials.add(material(e.getAsJsonObject()));
		}

		this.water = material(root.getAsJsonObject("water"));
		for (JsonElement e : root.getAsJsonArray("sources")) {
			JsonObject o = e.getAsJsonObject();
			this.sources.add(new SourceRule(
					strings(o), o.has("lit") && o.get("lit").getAsBoolean(), f(o, "temperature"), f(o, "power"), o.has("cold") && o.get("cold").getAsBoolean()
			));
		}

		JsonObject g = root.getAsJsonObject("glow");
		this.glow = new Glow(strings(g), f(g, "from"), f(g, "full"));
		for (JsonElement e : root.getAsJsonArray("melting")) {
			JsonObject o = e.getAsJsonObject();
			this.melting.add(new MeltingRule(strings(o), o.get("to").getAsString(), f(o, "temperature"), f(o, "seconds"), f(o, "twiceAsFastPer")));
		}

		for (JsonElement e : root.getAsJsonArray("thawing")) {
			JsonObject o = e.getAsJsonObject();
			this.thawing.add(new ThawingRule(strings(o), o.get("to").getAsString(), f(o, "above"), f(o, "seconds"), f(o, "twiceAsFastPer")));
		}

		JsonObject r = root.getAsJsonObject("redstone");
		this.redstone = new Redstone(f(r, "strength1At"), f(r, "degreesPerStep"), f(r, "thermostatMargin"));
		JsonObject m = root.getAsJsonObject("mobs");
		Map<String, float[]> comfort = new LinkedHashMap<>();
		m.getAsJsonObject("comfort").entrySet().forEach(e -> comfort.put(e.getKey(), pair(e.getValue())));
		this.mobs = new Mobs(
				m.get("enabled").getAsBoolean(), Math.max(2, m.get("ticksBetweenLooks").getAsInt()), f(m, "worthMovingFor"), f(m, "burnFactor"),
				f(m, "snowGolemMeltsAt"),
				m.getAsJsonArray("unburnt").asList().stream().map(JsonElement::getAsString).toList(), pair(m.get("defaultComfort")), comfort
		);

		JsonObject c = root.getAsJsonObject("cold");
		this.cold = new Cold(
				f(c, "freezeBelow"), f(c, "secondsAtMinus10"), f(c, "fastestSeconds"), f(c, "wetPenalty"), f(c, "windPenalty"), map(c, "insulation")
		);
		JsonObject b = root.getAsJsonObject("burn");
		this.burn = new Burn(
				f(b, "hurtsFrom"), f(b, "degreesPerDamage"), f(b, "maxDamage"), b.get("ticksBetween").getAsInt(), map(b, "boots"),
				f(b, "contactConductivity")
		);
		JsonObject t = root.getAsJsonObject("thirst");
		this.thirst = new Thirst(
				f(t, "minutesPerBar"), f(t, "sprintFactor"), f(t, "comfortableUpTo"), f(t, "degreesPerExtraRate"), f(t, "maxHeatFactor"), map(t, "heatRelief"),
				t.get("noSprintAt").getAsInt(), t.get("weakAt").getAsInt(), t.get("damageEverySeconds").getAsInt(), t.get("waterBlockDrink").getAsInt(),
				map(t, "drinks")
		);
		JsonObject h = root.getAsJsonObject("thermals");
		this.thermals = new Thermals(
				f(h, "updraftPerDegree"), f(h, "maxUpdraft"), f(h, "maxDowndraft"), f(h, "grip"), f(h, "plumeAtLava"), f(h, "plumeHeight")
		);
		this.infraredRange = root.get("infraredRange").getAsDouble();
	}

	public static Balance get() {
		Balance b = current;
		if (b == null) {
			current = b = defaults();
		}

		return b;
	}

	public static Balance defaults() {
		return new Balance(bundled());
	}

	private static JsonObject bundled() {
		try (InputStream in = Balance.class.getResourceAsStream("/" + FILE_NAME)) {
			return parse(new InputStreamReader(in, StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read the bundled " + FILE_NAME, e);
		}
	}

	/** Loads the user's file over the defaults, creating it first if missing. On a mistake in it the defaults are used. */
	public static @Nullable Exception reload(Path directory) {
		Path file = directory.resolve(FILE_NAME);
		try {
			if (Files.notExists(file)) {
				Files.createDirectories(directory);
				try (InputStream in = Balance.class.getResourceAsStream("/" + FILE_NAME)) {
					Files.copy(in, file);
				}
			}

			JsonObject merged = bundled();
			try (Reader reader = Files.newBufferedReader(file)) {
				merge(merged, parse(reader));
			}

			current = new Balance(merged);
			return null;
		} catch (Exception e) {
			current = defaults();
			return e;
		}
	}

	/** Objects merge key by key; lists and values replace the default. */
	private static void merge(JsonObject into, JsonObject from) {
		for (Map.Entry<String, JsonElement> e : from.entrySet()) {
			JsonElement old = into.get(e.getKey());
			if (old != null && old.isJsonObject() && e.getValue().isJsonObject()) {
				merge(old.getAsJsonObject(), e.getValue().getAsJsonObject());
			} else {
				into.add(e.getKey(), e.getValue());
			}
		}
	}

	private static JsonObject parse(Reader reader) {
		JsonReader json = new JsonReader(reader);
		json.setStrictness(Strictness.LENIENT);
		return JsonParser.parseReader(json).getAsJsonObject();
	}

	private static float f(JsonObject o, String key) {
		return o.get(key).getAsFloat();
	}

	private static float[] pair(JsonElement e) {
		return new float[]{e.getAsJsonArray().get(0).getAsFloat(), e.getAsJsonArray().get(1).getAsFloat()};
	}

	private static List<String> strings(JsonObject o) {
		return o.getAsJsonArray("blocks").asList().stream().map(JsonElement::getAsString).toList();
	}

	private static MaterialRule material(JsonObject o) {
		return new MaterialRule(o.has("blocks") ? strings(o) : List.of(), f(o, "conductivity"), f(o, "capacity"));
	}

	private static Map<String, Float> map(JsonObject o, String key) {
		Map<String, Float> map = new LinkedHashMap<>();
		o.getAsJsonObject(key).entrySet().forEach(e -> map.put(e.getKey(), e.getValue().getAsFloat()));
		return map;
	}

	/** Matches an id path or full id against a pattern in which "*" stands for any text. */
	public static boolean matches(String pattern, String id) {
		String subject = pattern.indexOf(':') < 0 ? id.substring(id.indexOf(':') + 1) : id;
		String[] parts = pattern.split("\\*", -1);
		if (parts.length == 1) {
			return subject.equals(pattern);
		}

		if (!subject.startsWith(parts[0])) {
			return false;
		}

		int at = parts[0].length();
		for (int i = 1; i < parts.length - 1; i++) {
			int found = subject.indexOf(parts[i], at);
			if (found < 0) {
				return false;
			}

			at = found + parts[i].length();
		}

		String last = parts[parts.length - 1];
		return subject.length() >= at + last.length() && subject.endsWith(last);
	}

	/** The value of the first matching pattern, or the fallback. */
	public static float lookup(Map<String, Float> map, String id, float fallback) {
		for (Map.Entry<String, Float> e : map.entrySet()) {
			if (matches(e.getKey(), id)) {
				return e.getValue();
			}
		}

		return fallback;
	}
}
