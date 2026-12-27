package dev.hotcoldwhat.world;

import dev.hotcoldwhat.Balance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;

/** The temperature a place has when nothing nearby heats or cools it. */
final class Ambient {
	private final ServerLevel level;
	private final Balance.Ambient b;
	private final Float constant;
	private long tick = Long.MIN_VALUE;
	private float night;
	private float weather;

	Ambient(ServerLevel level, Balance balance) {
		this.level = level;
		this.b = balance.ambient;
		this.constant = this.b.dimensions().get(level.dimension().identifier().toString());
	}

	/** @param surface height of the first block open to the sky in this column */
	float at(BlockPos pos, int surface) {
		if (this.constant != null) {
			return this.constant;
		}

		this.updateLevelState();
		Holder<Biome> biome = this.level.getBiome(pos);
		boolean wet = biome.value().hasPrecipitation();
		float surfaceTemperature = this.b.fromBiome(biome.value().getBaseTemperature())
				- this.night * (wet ? this.b.nightDrop() : this.b.nightDropDry())
				- (wet ? this.weather : 0)
				- Math.max(0, pos.getY() - this.b.heightFrom()) * this.b.heightDropPerBlock();

		float depth = surface - pos.getY();
		if (depth <= this.b.caveFrom()) {
			return surfaceTemperature;
		}

		Float own = biome.unwrapKey().map(k -> this.b.caveBiomes().get(k.identifier().toString())).orElse(null);
		float cave = own != null ? own
				: this.b.caveTemperature() + Math.max(0, this.b.deepWarmingFrom() - pos.getY()) * this.b.deepWarmingPerBlock();
		float f = Math.min(1, (depth - this.b.caveFrom()) / (this.b.caveFull() - this.b.caveFrom()));
		return Mth.lerp(f * f * (3 - 2 * f), surfaceTemperature, cave);
	}

	private void updateLevelState() {
		long now = this.level.getGameTime();
		if (now != this.tick) {
			this.tick = now;
			// Warmest in the early afternoon (time 8000), coldest in the small hours (20000).
			this.night = 0.5F - 0.5F * Mth.cos((float) (Math.floorMod(this.level.getDefaultClockTime(), 24000L) - 8000) / 24000F * Mth.TWO_PI);
			this.weather = this.level.getRainLevel(1) * this.b.rainDrop() + this.level.getThunderLevel(1) * (this.b.thunderDrop() - this.b.rainDrop());
		}
	}
}
