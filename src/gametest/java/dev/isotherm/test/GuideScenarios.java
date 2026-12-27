package dev.isotherm.test;

import static dev.isotherm.test.Game.Y;
import static dev.isotherm.test.Game.check;
import static dev.isotherm.test.Game.f;
import static dev.isotherm.test.Game.log;

import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Pictures for GUIDE.md, and proof that its suggestions work. */
final class GuideScenarios {
	private GuideScenarios() {
	}

	/** A hut in the snow warmed by a copper pipe that ends in lava outside, next to the same hut without one. */
	static void pipe(Game g) {
		// Lava sets wooden walls on fire at random, which has nothing to do with this test.
		g.command("gamerule fire_spread_radius_around_player 0");
		g.biome("frozen_peaks");
		g.command("gamemode creative @p");
		for (int x : new int[]{0, 9}) {
			g.command("fill %d %d 0 %d %d 6 spruce_planks hollow", x, Y - 1, x + 6, Y + 3);
			g.command("fill %d %d 6 %d %d 6 glass", x + 1, Y, x + 5, Y + 2);
		}

		g.command("fill 1 %d 2 5 %d 2 copper_block", Y, Y);
		g.command("fill -2 %d 2 0 %d 2 copper_block", Y, Y);
		g.command("fill -4 %d 1 -3 %d 3 stone", Y - 1, Y);
		g.command("setblock -3 %d 2 lava", Y);
		g.command("setblock 4 %d 1 isotherm:digital_thermometer[facing=south]", Y + 1);
		g.command("setblock 13 %d 1 isotherm:digital_thermometer[facing=south]", Y + 1);
		g.command("setblock 3 %d 5 lantern", Y);
		g.command("setblock 12 %d 5 lantern", Y);
		g.stand(3.0, Y + 1, 10.5, 170, 10);
		for (int minute = 1; minute <= 5; minute++) {
			g.settle(60);
			log(minute + " min: hut with pipe " + f(g.layer(1, 5, Y + 1, 1, 5)) + ", without " + f(g.layer(10, 14, Y + 1, 1, 5)) + ", outside "
					+ f(g.temp(7, Y + 1, 10)) + ", copper in the hut " + f(g.temp(1, Y, 2)) + " to " + f(g.temp(5, Y, 2)));
		}

		check(g.server(p -> BlockPos.betweenClosedStream(0, Y, 0, 6, Y + 3, 0).noneMatch(b -> p.level().getBlockState(b).isAir())), "the back wall is whole");
		check(g.layer(1, 5, Y + 1, 1, 5) > 45, "the pipe warms the hut");
		g.shot("heat_pipe");
		g.stand(-1.5, Y, 6.5, 170, 25);
		g.overlay(true, 6);
		g.shot("heat_pipe_overlay");
	}

	static void recipes(Game g) {
		g.command("gamemode survival @p");
		g.command("setblock 0 %d 2 crafting_table", Y);
		g.stand(0.5, Y, 0.5, 0, 25);
		g.context.getInput().pressKey(o -> o.keyUse);
		g.context.waitForScreen(CraftingScreen.class);
		Item n = Items.IRON_NUGGET;
		Item c = Items.COPPER_INGOT;
		Item o = Items.AIR;
		grid(g, "recipe_mercury", o, Items.GLASS_PANE, o, o, Items.CINNABAR, o, o, Items.STICK, o);
		grid(g, "recipe_digital", n, n, n, Items.REDSTONE, Items.GLASS_PANE, Items.QUARTZ, n, n, n);
		Item w = Items.WHEAT;
		Item t = Items.STRING;
		grid(g, "recipe_linen", w, t, o, t, w, o, o, o, o);
		grid(g, "recipe_infrared", c, c, Items.AMETHYST_SHARD, o, Items.REDSTONE, c, o, o, o);
	}

	private static void grid(Game g, String name, Item... items) {
		g.server(p -> {
			for (int i = 0; i < 9; i++) {
				p.containerMenu.getSlot(1 + i).set(new ItemStack(items[i]));
			}

			return null;
		});
		g.ticks(5);
		check(!g.server(p -> p.containerMenu.getSlot(0).getItem().isEmpty()), name + " gives a result");
		g.shot(name);
	}

	/** Seen from behind while gliding over the lava. */
	static void soar(Game g) {
		g.command("gamemode creative @p");
		g.stand(0.5, Y + 20, 0.5, 0, 0);
		g.command("fill -16 %d -16 16 %d 16 lava", Y - 1, Y - 1);
		g.settle(40);
		g.context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		float height = PlayerScenarios.glideOnce(g, "over lava, seen from behind");
		g.context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
		check(height > 15, "still higher than at the start");
	}
}
