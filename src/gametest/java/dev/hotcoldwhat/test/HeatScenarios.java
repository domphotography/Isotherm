package dev.hotcoldwhat.test;

import static dev.hotcoldwhat.test.Game.Y;
import static dev.hotcoldwhat.test.Game.check;
import static dev.hotcoldwhat.test.Game.f;
import static dev.hotcoldwhat.test.Game.log;

import dev.hotcoldwhat.block.ThermometerBlockEntity;
import dev.hotcoldwhat.client.ClientSettings;
import dev.hotcoldwhat.client.ClimateHud;
import dev.hotcoldwhat.client.TemperatureOverlay;
import net.minecraft.core.BlockPos;

final class HeatScenarios {
	private HeatScenarios() {
	}

	/** Requirement 1: in a closed room with a lit campfire, the ceiling warms before the floor. */
	static void room(Game g) {
		g.command("gamemode creative @p");
		g.command("fill 0 %d 0 10 %d 10 spruce_planks hollow", Y - 1, Y + 5);
		g.command("fill 0 %d 3 0 %d 7 glass", Y + 1, Y + 3);
		g.stand(2, Y, 8.5, -135, 5);
		float before = g.layer(1, 9, Y + 4, 1, 9);
		g.command("setblock 6 %d 5 campfire", Y);
		int ceilingFirst = 0;
		int floorFirst = 0;
		for (int s = 2; s <= 24; s += 2) {
			g.seconds(2);
			float floor = g.layer(1, 9, Y, 1, 3);
			float ceiling = g.layer(1, 9, Y + 4, 1, 3);
			if (s % 8 == 0 || s == 2) {
				log(s + "s after lighting: floor " + f(floor) + ", ceiling " + f(ceiling));
			}

			check(ceiling >= floor, "ceiling " + f(ceiling) + " >= floor " + f(floor) + " at " + s + "s");
			ceilingFirst = ceilingFirst == 0 && ceiling > before + 2 ? s : ceilingFirst;
			floorFirst = floorFirst == 0 && floor > before + 2 ? s : floorFirst;
		}

		log("2 degrees warmer: ceiling after " + ceilingFirst + "s, floor after " + floorFirst + "s (0 = not yet)");
		check(ceilingFirst > 0 && (floorFirst == 0 || ceilingFirst < floorFirst), "the ceiling warms first");
		g.overlay(true, 6);
		g.shot("room");
		log(g.heat(h -> h.stats()));
	}

	/** Requirement 2: a copper chain touching lava burns near the lava and less farther away. */
	static void chain(Game g) {
		g.command("gamemode creative @p");
		g.command("fill -2 %d -1 14 %d 1 stone", Y - 1, Y - 1);
		g.command("fill 1 %d 0 12 %d 0 copper_block", Y - 1, Y - 1);
		g.command("setblock 0 %d 0 lava", Y - 1);
		g.stand(4.5, Y, 4.5, 180, 38);
		g.settle(75);
		StringBuilder line = new StringBuilder("chain temperatures:");
		for (int x = 1; x <= 12; x++) {
			line.append(' ').append(f(g.temp(x, Y - 1, 0)));
		}

		log(line.toString());
		g.overlay(true, 6);
		g.shot("chain");
		g.overlay(false, 4);
		float last = Float.MAX_VALUE;
		float first = 0;
		for (int x : new int[]{1, 3, 5, 12}) {
			g.command("gamemode survival @p");
			g.command("effect give @p instant_health 1 10");
			g.stand(x + 0.5, Y, 0.5, 90, 20);
			g.command("effect give @p instant_health 1 10");
			g.ticks(2);
			float before = g.server(p -> p.getHealth());
			g.seconds(2);
			float lost = before - g.server(p -> p.getHealth());
			g.command("gamemode creative @p");
			log("standing on copper block " + x + " for 2 s costs " + f(lost) + " health");
			check(lost <= last, "no more damage than closer to the lava");
			first = x == 1 ? lost : first;
			last = lost;
		}

		g.command("gamemode survival @p");
		g.command("effect give @p fire_resistance 60");
		g.stand(1.5, Y, 0.5, 90, 20);
		g.command("effect give @p instant_health 1 10");
		g.ticks(2);
		float before = g.server(p -> p.getHealth());
		g.seconds(2);
		check(g.server(p -> p.getHealth()) >= before, "Fire Resistance protects from the hottest copper");
		check(first > 0, "the copper next to the lava burns");
		check(last == 0, "the far end does not");
	}

	/** Requirement 5: all three thermometers agree with the overlay, in both warm and cold air and on a block. */
	static void thermometers(Game g) {
		g.command("gamemode creative @p");
		g.command("fill 0 %d 0 6 %d 6 spruce_planks hollow", Y - 1, Y + 4);
		g.command("setblock 5 %d 4 campfire", Y);
		g.command("setblock 2 %d 1 hotcoldwhat:mercury_thermometer[facing=south]", Y + 1);
		g.command("setblock 3 %d 1 hotcoldwhat:digital_thermometer[facing=south]", Y + 1);
		g.command("setblock 4 %d 0 copper_block", Y + 1);
		g.command("give @p hotcoldwhat:infrared_thermometer");
		g.stand(3.5, Y, 4.0, 180, 0);
		g.overlay(true, 4);
		compare(g, "before warming");
		g.settle(60);
		compare(g, "warm room");
		g.overlay(false, 4);
		g.stand(3.3, Y, 3.2, 180, 6);
		g.ticks(10);
		g.shot("thermometers");
		g.context.runOnClient(c -> ClientSettings.fahrenheit = true);
		g.ticks(5);
		g.shot("thermometers_fahrenheit");
		g.context.runOnClient(c -> ClientSettings.fahrenheit = false);
		g.biome("frozen_peaks");
		g.command("setblock 5 %d 4 air", Y);
		g.overlay(true, 4);
		g.settle(60);
		compare(g, "cold room");
		g.overlay(false, 4);
		g.command("setblock 3 %d 5 lantern", Y);
		g.stand(3.3, Y, 3.2, 180, 6);
		g.shot("thermometers_cold");

		// Infrared looks through air at whatever is behind it, including fluids.
		g.command("fill -4 %d 20 4 %d 24 lava", Y - 1, Y - 1);
		g.command("fill -4 %d 26 4 %d 30 water", Y - 1, Y - 1);
		g.stand(0.5, Y, 17.5, 0, 25);
		g.ticks(10);
		log("infrared on lava: " + infrared(g));
		check(infrared(g) > 1000, "infrared reads lava");
		g.shot("infrared_lava");
	}

	private static float infrared(Game g) {
		return g.context.computeOnClient(c -> {
			var r = ClimateHud.infraredReading();
			return r != null && r.hit() ? r.temperature() : Float.NaN;
		});
	}

	private static void compare(Game g, String when) {
		BlockPos mercury = new BlockPos(2, Y + 1, 1);
		BlockPos digital = new BlockPos(3, Y + 1, 1);
		BlockPos copper = new BlockPos(4, Y + 1, 0);
		g.context.getInput().lookAt(copper);
		g.ticks(30);
		float[] v = g.context.computeOnClient(c -> new float[]{
				((ThermometerBlockEntity) c.level.getBlockEntity(mercury)).shown(1), TemperatureOverlay.at(mercury),
				((ThermometerBlockEntity) c.level.getBlockEntity(digital)).temperature(), TemperatureOverlay.at(digital),
				ClimateHud.infraredReading().temperature(), TemperatureOverlay.at(copper)});
		boolean aimed = g.context.computeOnClient(c -> ClimateHud.infraredReading().pos().equals(copper));
		log(when + ": mercury " + f(v[0]) + " / overlay " + f(v[1]) + ", digital " + f(v[2]) + " / " + f(v[3]) + ", infrared " + f(v[4]) + " / " + f(v[5]));
		check(aimed, "the infrared thermometer is aimed at the copper");
		check(Math.abs(v[0] - v[1]) < 0.6 && Math.abs(v[2] - v[3]) < 0.4 && Math.abs(v[4] - v[5]) < 0.4, "all agree, " + when);
	}

	/** Temperatures that differ from ambient survive leaving the world, and far ones freeze in time. */
	static void saving(Game g) {
		g.command("gamemode creative @p");
		g.command("setworldspawn 0 %d 0", Y);
		g.command("fill 0 %d 0 6 %d 6 copper_block", Y - 1, Y - 1);
		g.command("setblock 3 %d 3 lava", Y - 1);
		g.stand(3.5, Y + 1, 9.5, 180, 30);
		g.settle(60);
		float ambient = g.heat(h -> h.ambient(new BlockPos(1, Y - 1, 3)));
		// Without the lava, whatever heat is there after reloading must come from the save.
		g.command("setblock 3 %d 3 copper_block", Y - 1);
		g.settle(20);
		float before = g.temp(1, Y - 1, 3);
		g.reopen();
		float after = g.temp(1, Y - 1, 3);
		log("copper before leaving " + f(before) + ", after coming back " + f(after) + ", ambient " + f(ambient));
		check(before > ambient + 30, "the copper was hot");
		check(Math.abs(after - before) < 8, "it still is after reloading");
	}
}
