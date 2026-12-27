package dev.hotcoldwhat.test;

import static dev.hotcoldwhat.test.Game.Y;
import static dev.hotcoldwhat.test.Game.check;
import static dev.hotcoldwhat.test.Game.f;
import static dev.hotcoldwhat.test.Game.log;

import dev.hotcoldwhat.Balance;
import dev.hotcoldwhat.world.Seasons;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;

final class ClimateScenarios {
	private static final BlockPos HERE = new BlockPos(0, Y + 1, 0);

	private ClimateScenarios() {
	}

	private static float ambient(Game g, BlockPos pos) {
		return g.heat(h -> h.ambient(pos));
	}

	/** Every biome the game knows is given to the test area in turn, by day and by night. */
	static void biomes(Game g) {
		List<String> all = g.server(p -> p.level().registryAccess().lookupOrThrow(Registries.BIOME).listElementIds()
				.map(k -> k.identifier().toString()).sorted().toList());
		Balance.Ambient table = Balance.get().ambient;
		Map<String, Float> day = new HashMap<>();
		Map<String, Float> night = new HashMap<>();
		for (String time : new String[]{"8000", "20000"}) {
			g.command("time set " + time);
			for (String biome : all) {
				g.biome(biome);
				(time.equals("8000") ? day : night).put(biome, ambient(g, HERE));
			}
		}

		TreeSet<Float> distinct = new TreeSet<>();
		List<String> wrong = new ArrayList<>();
		for (String biome : all) {
			distinct.add(Math.round(day.get(biome) * 10) / 10F);
			float[] own = table.biomes().get(biome);
			Float constant = table.constantBiomes().get(biome);
			float expectedDay = own != null ? own[0] : constant != null ? constant : Float.NaN;
			float expectedNight = own != null ? own[1] : constant != null ? constant : Float.NaN;
			if (!(Math.abs(day.get(biome) - expectedDay) < 0.1) || !(Math.abs(night.get(biome) - expectedNight) < 0.1)) {
				wrong.add(biome + " " + day.get(biome) + "/" + night.get(biome) + " instead of " + expectedDay + "/" + expectedNight);
			}
		}

		log(all.size() + " biomes, " + distinct.size() + " different temperatures, from " + distinct.first() + " to " + distinct.last() + "; wrong: " + wrong);
		check(wrong.isEmpty(), "every biome has its own day and night temperature");
		check(distinct.size() == all.size(), "no two are the same");

		// The real Nether and End, which have no day or night.
		for (String dimension : new String[]{"the_nether", "the_end"}) {
			g.command("execute in minecraft:" + dimension + " run tp @p 0.5 90 0.5");
			g.seconds(3);
			String[] found = new String[2];
			float[] t = new float[2];
			for (int i = 0; i < 2; i++) {
				g.command("time set " + (i == 0 ? "8000" : "20000"));
				g.ticks(5);
				int n = i;
				g.server(p -> {
					BlockPos pos = new BlockPos(0, 90, 0);
					found[n] = p.level().getBiome(pos).unwrapKey().orElseThrow().identifier().getPath();
					t[n] = dev.hotcoldwhat.world.WorldHeat.of(p.level()).ambient(pos);
					return null;
				});
			}

			log(dimension + ": " + found[0] + " " + f(t[0]) + " by day, " + f(t[1]) + " by night");
			check(t[0] == t[1], "no day and night there");
		}
	}

	static void borders(Game g) {
		g.command("time set 8000");
		g.biome("plains");
		for (int x = 0; x < 48; x += 16) {
			g.command("fillbiome %d %d -24 %d %d 23 desert", x, Y - 4, x + 15, Y + 27);
		}

		g.settleExactly(100);
		StringBuilder line = new StringBuilder("from plains into desert:");
		float last = Float.NaN;
		float steepest = 0;
		boolean falls = false;
		for (int x = -24; x <= 24; x++) {
			float t = ambient(g, new BlockPos(x, Y + 1, 0));
			if (x % 4 == 0) {
				line.append(' ').append(f(t));
			}

			falls |= t < last - 0.01F;
			steepest = Float.isNaN(last) ? 0 : Math.max(steepest, t - last);
			last = t;
		}

		log(line + "; steepest step between two blocks " + f(steepest));
		check(!falls && last > 39.9F, "it rises steadily to the desert's own value");
		check(steepest < 2, "no jump at the border");
	}

	static void seasons(Game g) {
		g.command("time set 8000");
		String[] biomes = {"plains", "desert", "jungle", "snowy_taiga"};
		Map<String, float[]> seen = new HashMap<>();
		for (String biome : biomes) {
			g.biome(biome);
			g.command("gamerule hotcoldwhat:seasons false");
			g.ticks(2);
			float[] t = new float[5];
			t[4] = ambient(g, HERE);
			g.command("gamerule hotcoldwhat:seasons true");
			for (int season = 0; season < 4; season++) {
				double middle = season + 0.5;
				g.server(p -> {
					Seasons.setYear(p.level().getServer(), middle);
					return null;
				});
				g.ticks(2);
				t[season] = ambient(g, HERE);
			}

			seen.put(biome, t);
			log(biome + ": mid-spring " + f(t[0]) + ", mid-summer " + f(t[1]) + ", mid-autumn " + f(t[2]) + ", mid-winter " + f(t[3]) + ", seasons off " + f(t[4]));
			check(t[1] > t[0] && t[3] < t[2] && Math.abs(t[4] - t[0]) < 0.2, "summer is warm, winter cold, and off means neither");
		}

		check(seen.get("desert")[1] - seen.get("desert")[3] < (seen.get("plains")[1] - seen.get("plains")[3]) / 2, "smaller swing in the desert");
		check(seen.get("jungle")[1] - seen.get("jungle")[3] < (seen.get("plains")[1] - seen.get("plains")[3]) / 2, "smaller swing in the jungle");

		// A year of 32 days, one day at a time.
		g.biome("plains");
		g.server(p -> {
			Seasons.setYear(p.level().getServer(), 0);
			return null;
		});
		g.settleExactly(100);
		float last = ambient(g, HERE);
		float largest = 0;
		StringBuilder line = new StringBuilder("plains every 4 days:");
		for (int day = 1; day <= 32; day++) {
			g.command("time add 24000");
			g.ticks(2);
			float now = ambient(g, HERE);
			largest = Math.max(largest, Math.abs(now - last));
			last = now;
			if (day % 4 == 0) {
				line.append(' ').append(f(now));
			}

			if (day == 8) {
				float year = year(g);
				check(Math.abs(year - 1) < 0.02, "summer begins after 8 days");
			}
		}

		log(line + "; largest change from one day to the next " + f(largest));
		check(largest < 2.5, "the shift is gradual");

		g.server(p -> {
			Seasons.setYear(p.level().getServer(), 1.5);
			return null;
		});
		g.command("gamerule hotcoldwhat:season_length 2");
		g.ticks(5);
		check(Math.abs(year(g) - 1.5) < 0.02, "changing the length does not make the season jump");
		g.command("time add 24000");
		g.ticks(5);
		check(Math.abs(year(g) - 2) < 0.02, "with 2 days per season, one day is half a season");
		g.command("gamerule hotcoldwhat:seasons false");
		g.command("time add 24000");
		g.ticks(5);
		check(Math.abs(year(g) - 2) < 0.02, "the calendar stands still while seasons are off");
		g.reopen();
		check(Math.abs(year(g) - 2) < 0.02, "the calendar is saved");
	}

	private static float year(Game g) {
		return g.server(p -> Seasons.year(p.level().getServer()));
	}
}
