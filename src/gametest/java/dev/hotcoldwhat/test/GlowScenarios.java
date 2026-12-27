package dev.hotcoldwhat.test;

import static dev.hotcoldwhat.test.Game.Y;
import static dev.hotcoldwhat.test.Game.check;
import static dev.hotcoldwhat.test.Game.f;
import static dev.hotcoldwhat.test.Game.log;

import dev.hotcoldwhat.client.GlowRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

final class GlowScenarios {
	private GlowScenarios() {
	}

	private static int glowAt(Game g, int x, int y, int z) {
		return g.context.computeOnClient(c -> GlowRenderer.brightness(new BlockPos(x, y, z)));
	}

	private static String chain(Game g) {
		StringBuilder line = new StringBuilder();
		for (int x = 1; x <= 8; x++) {
			line.append(' ').append(f(g.temp(x, Y, 0))).append('/').append(glowAt(g, x, Y, 0));
		}

		return line.toString();
	}

	static void glow(Game g) {
		g.command("gamemode creative @p");
		g.command("time set midnight");
		g.command("fill -2 %d -2 10 %d 2 deepslate_tiles", Y - 1, Y - 1);
		g.command("fill 1 %d 0 8 %d 0 copper_block", Y, Y);
		g.command("fill -1 %d -1 0 %d 1 obsidian", Y, Y + 1);
		g.command("setblock 0 %d 0 lava", Y);
		g.command("setblock 0 %d 0 iron_block", Y + 1);
		g.command("setblock 1 %d 0 stone_stairs", Y + 1);
		g.stand(3.5, Y, 6.5, 180, 14);
		g.ticks(15);
		check(glowAt(g, 1, Y, 0) == 0 || g.temp(1, Y, 0) > 165, "cold copper does not glow");
		g.settle(8);
		g.ticks(15);
		log("after 8 s, temperature/glow:" + chain(g));
		g.settle(120);
		g.ticks(15);
		log("after 2 min, temperature/glow:" + chain(g));
		int first = glowAt(g, 1, Y, 0);
		check(first > glowAt(g, 2, Y, 0) && glowAt(g, 2, Y, 0) > glowAt(g, 3, Y, 0), "the glow weakens along the chain");
		check(glowAt(g, 8, Y, 0) == 0, "the far end does not glow");
		check(g.context.computeOnClient(c -> GlowRenderer.facesDrawn()) > 8, "glowing faces are drawn");
		g.shot("glow_chain");

		// Lava that has just turned to obsidian starts out bright and fades.
		g.command("fill 0 %d 0 0 %d 0 obsidian", Y, Y);
		g.command("fill 4 %d 2 6 %d 2 lava", Y, Y);
		g.settle(1);
		g.command("fill 4 %d 2 6 %d 2 obsidian", Y, Y);
		int[] seen = new int[6];
		for (int i = 0; i < seen.length; i++) {
			g.ticks(15);
			seen[i] = glowAt(g, 5, Y, 2);
			log("fresh obsidian " + i * 8 + " s: " + f(g.temp(5, Y, 2)) + " degrees, glow " + seen[i]);
			if (i == 0) {
				g.shot("glow_fresh_obsidian");
			} else if (i == 2) {
				g.shot("glow_fading");
			}

			g.settle(7);
		}

		check(seen[0] > 40 && seen[5] < seen[1] && seen[1] < seen[0], "it fades as it cools");
		g.settle(400);
		g.ticks(15);
		check(glowAt(g, 5, Y, 2) == 0 && glowAt(g, 1, Y, 0) == 0, "and goes out");
	}

	private static Block block(Game g, int x, int y, int z) {
		return g.server(p -> p.level().getBlockState(new BlockPos(x, y, z)).getBlock());
	}

	private static float melting(Game g, int x, int y, int z) {
		return g.heat(h -> h.meltingProgress(new BlockPos(x, y, z)));
	}

	static void glass(Game g) {
		g.command("gamemode creative @p");
		g.command("fill -10 %d -6 20 %d 6 sandstone", Y - 3, Y - 2);
		g.command("fill -10 %d -6 20 %d 6 sand", Y - 1, Y - 1);
		// A: sand around a pool of lava. B: sand at the end of a copper bar in lava. C: sand under a campfire.
		g.command("fill -6 %d -1 -4 %d 1 lava", Y - 1, Y - 1);
		g.command("fill 3 %d 0 6 %d 0 copper_block", Y - 1, Y - 1);
		g.command("setblock 2 %d 0 lava", Y - 1);
		g.command("setblock 15 %d 0 campfire", Y);
		g.stand(0.5, Y + 1, 6.5, 180, 40);
		int beside = 0;
		int copper = 0;
		for (int s = 5; s <= 300; s += 5) {
			g.settle(5);
			beside = beside == 0 && block(g, -5, Y - 1, 2) == Blocks.GLASS ? s : beside;
			copper = copper == 0 && block(g, 3, Y - 1, 1) == Blocks.GLASS ? s : copper;
			if (s == 5 || s == 30 || s % 60 == 0) {
				log(s + "s: beside lava " + f(g.temp(-5, Y - 1, 2)) + " (" + f(melting(g, -5, Y - 1, 2)) + " s), beside copper " + f(g.temp(3, Y - 1, 1)) + " ("
						+ f(melting(g, 3, Y - 1, 1)) + " s), one farther from lava " + f(g.temp(-5, Y - 1, 3)) + ", under campfire " + f(g.temp(15, Y - 1, 0)));
			}

			if (s == 5) {
				g.ticks(10);
				g.shot("sand_before");
			}
		}

		log("sand turned to glass: beside lava after " + beside + " s, beside hot copper after " + copper + " s");
		g.shot("sand_after");
		check(beside >= 30, "sand beside lava becomes glass, but not at once");
		check(copper > beside, "sand heated through copper does so too, later");
		check(block(g, -5, Y - 1, 5) == Blocks.SAND && block(g, 10, Y - 1, 4) == Blocks.SAND, "sand farther away stays sand");
	}
}
