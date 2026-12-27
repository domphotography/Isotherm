package dev.isotherm.world;

import dev.isotherm.Balance;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/**
 * The temperature a place has when nothing nearby heats or cools it. Biomes are sampled on a grid of 12 blocks and
 * blended with quadratic weights, so the climate changes smoothly over about 36 blocks at every border.
 */
final class Ambient {
	private static final int CELL = 12;
	private static final int MAX_CACHED = 60_000;
	/** Biomes can change (/fillbiome), so nothing is remembered for long. */
	private static final int CACHE_TICKS = 100;

	// Components of a climate; all of them are blended linearly.
	private static final int DAY = 0;
	private static final int NIGHT = 1;
	private static final int SWING = 2;
	private static final int WET = 3;
	/** 1 in a biome with one constant temperature, and that temperature times this. */
	private static final int CONSTANT = 4;
	private static final int CONSTANT_VALUE = 5;
	private static final int COMPONENTS = 6;

	private final ServerLevel level;
	private final Balance.Ambient b;
	/** The Nether and the End have neither days, weather nor seasons, and no surface. */
	private final boolean constantWorld;
	private final Long2ObjectOpenHashMap<float[]> samples = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<float[]> columns = new Long2ObjectOpenHashMap<>();
	private long cacheUntil;
	private long tick = Long.MIN_VALUE;
	private float night;
	private float weather;
	private float season;

	Ambient(ServerLevel level, Balance balance) {
		this.level = level;
		this.b = balance.ambient;
		this.constantWorld = !level.dimensionType().hasSkyLight() || level.dimension() == Level.END;
	}

	/** @param surface height of the first block open to the sky in this column */
	float at(BlockPos pos, int surface) {
		return this.at(pos, surface, true);
	}

	float at(BlockPos pos, int surface, boolean withSeason) {
		this.updateLevelState();
		float[] v = new float[COMPONENTS];
		float ty = (pos.getY() + 0.5F) / CELL;
		int cy = Mth.floor(ty);
		float uy = ty - cy;
		for (int i = -1; i <= 1; i++) {
			add(v, this.column(pos.getX(), cy + i, pos.getZ()), weight(i, uy));
		}

		if (this.constantWorld) {
			return v[DAY];
		}

		float surfaceTemperature = Mth.lerp(this.night, v[DAY], v[NIGHT]) + (withSeason ? this.season * v[SWING] : 0) - this.weather * v[WET]
				- Math.max(0, pos.getY() - this.b.heightFrom()) * this.b.heightDropPerBlock();
		float depth = surface - pos.getY();
		if (depth <= this.b.caveFrom()) {
			return surfaceTemperature;
		}

		// Ordinary rock leans towards the yearly average above it; caves with a biome of their own have their own climate.
		float rock = this.b.caveTemperature() + ((v[DAY] + v[NIGHT]) / 2 - this.b.caveTemperature()) * this.b.caveBiomeShare()
				+ Math.max(0, this.b.deepWarmingFrom() - pos.getY()) * this.b.deepWarmingPerBlock();
		float cave = v[CONSTANT_VALUE] + (1 - v[CONSTANT]) * rock;
		float f = Math.min(1, (depth - this.b.caveFrom()) / (this.b.caveFull() - this.b.caveFrom()));
		return Mth.lerp(f * f * (3 - 2 * f), surfaceTemperature, cave);
	}

	/** Quadratic B-spline: smooth, and the three weights always add up to 1. */
	private static float weight(int i, float u) {
		return i < 0 ? 0.5F * (1 - u) * (1 - u) : i == 0 ? 0.5F + u * (1 - u) : 0.5F * u * u;
	}

	private static void add(float[] to, float[] from, float weight) {
		for (int i = 0; i < COMPONENTS; i++) {
			to[i] += from[i] * weight;
		}
	}

	/** Climate of one block column, blended horizontally, at one layer of the grid. */
	private float[] column(int x, int cy, int z) {
		long key = BlockPos.asLong(x, cy, z);
		float[] v = this.columns.get(key);
		if (v == null) {
			v = new float[COMPONENTS];
			float tx = (x + 0.5F) / CELL;
			float tz = (z + 0.5F) / CELL;
			int cx = Mth.floor(tx);
			int cz = Mth.floor(tz);
			for (int i = -1; i <= 1; i++) {
				for (int j = -1; j <= 1; j++) {
					add(v, this.sample(cx + i, cy, cz + j), weight(i, tx - cx) * weight(j, tz - cz));
				}
			}

			this.columns.put(key, v);
		}

		return v;
	}

	private float[] sample(int cx, int cy, int cz) {
		long key = BlockPos.asLong(cx, cy, cz);
		float[] v = this.samples.get(key);
		if (v == null) {
			v = this.climate(this.level.getBiome(cx * CELL + CELL / 2, cy * CELL + CELL / 2, cz * CELL + CELL / 2));
			this.samples.put(key, v);
		}

		return v;
	}

	private float[] climate(Holder<Biome> biome) {
		String id = biome.unwrapKey().map(k -> k.identifier().toString()).orElse("");
		Float constant = this.b.constantBiomes().get(id);
		if (constant != null) {
			return new float[]{constant, constant, 0, 0, 1, constant};
		}

		float wet = biome.value().hasPrecipitation() ? 1 : 0;
		float[] own = this.b.biomes().get(id);
		if (own != null) {
			return new float[]{own[0], own[1], own[2], wet, 0, 0};
		}

		float day = this.b.fromBiome(biome.value().getBaseTemperature());
		return new float[]{day, day - this.b.otherNightDrop(), this.b.otherSeasonSwing(), wet, 0, 0};
	}

	private void updateLevelState() {
		long now = this.level.getGameTime();
		if (now == this.tick) {
			return;
		}

		if (now >= this.cacheUntil || now < this.tick || this.columns.size() > MAX_CACHED) {
			this.cacheUntil = now + CACHE_TICKS;
			this.samples.clear();
			this.columns.clear();
		}

		this.tick = now;
		// Warmest in the early afternoon (time 8000), coldest in the small hours (20000).
		this.night = 0.5F - 0.5F * Mth.cos((float) (Math.floorMod(this.level.getDefaultClockTime(), 24000L) - 8000) / 24000F * Mth.TWO_PI);
		this.weather = this.level.getRainLevel(1) * this.b.rainDrop() + this.level.getThunderLevel(1) * (this.b.thunderDrop() - this.b.rainDrop());
		this.season = Seasons.shift(this.level.getServer());
	}
}
