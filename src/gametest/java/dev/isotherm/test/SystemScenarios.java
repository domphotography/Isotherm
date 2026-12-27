package dev.isotherm.test;

import static dev.isotherm.test.Game.Y;
import static dev.isotherm.test.Game.check;
import static dev.isotherm.test.Game.f;
import static dev.isotherm.test.Game.log;

import dev.isotherm.Balance;
import dev.isotherm.ModRules;
import dev.isotherm.block.ModContent;
import dev.isotherm.client.ClientSettings;
import dev.isotherm.client.TemperatureOverlay;
import dev.isotherm.net.Payloads;
import dev.isotherm.player.ClientStatus;
import dev.isotherm.world.WorldHeat;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

final class SystemScenarios {
	private SystemScenarios() {
	}

	/** Tick time and frame rate at a large lava lake, compared with the same place without heat simulation. */
	static void lake(Game g) {
		g.command("gamemode creative @p");
		uncapFrames(g);
		g.command("fill -40 %d -40 40 %d 40 lava", Y - 1, Y - 1);
		g.command("setblock 0 %d 0 stone", Y - 1);
		g.stand(0.5, Y, 0.5, 45, 15);
		measure(g, "81 x 81 lava lake");
		g.shot("lava_lake");
	}

	/** The same in the middle of natural Nether terrain. */
	static void nether(Game g) {
		g.command("gamemode creative @p");
		uncapFrames(g);
		g.command("execute in minecraft:the_nether run tp @p 0.5 60 0.5 45 10");
		g.seconds(2);
		g.command("execute as @p at @s run spreadplayers 0 0 1 120 under 100 false @s");
		g.seconds(4);
		measure(g, "Nether");
		log("air here: " + f(g.server(p -> (double) WorldHeat.of(p.level()).temperature(p.blockPosition()))));
		g.shot("nether");
	}

	private static void uncapFrames(Game g) {
		g.context.runOnClient(c -> {
			c.options.enableVsync().set(false);
			c.options.framerateLimit().set(260);
		});
	}

	private static void measure(Game g, String where) {
		double peak = 0;
		for (int i = 0; i < 100; i++) {
			g.ticks(1);
			peak = Math.max(peak, g.server(p -> WorldHeat.of(p.level()).nanosLastTick() / 1e6));
		}

		String warmingUp = g.server(p -> WorldHeat.of(p.level()).stats());
		g.settle(60);
		String later = g.server(p -> WorldHeat.of(p.level()).stats());
		double withTick = tickMillis(g);
		int withFps = fps(g);
		range(g, -1);
		double withoutTick = tickMillis(g);
		int withoutFps = fps(g);
		range(g, Balance.defaults().rangeChunks);
		g.overlay(true, 4);
		int overlay4 = fps(g);
		g.overlay(true, 8);
		int overlay8 = fps(g);
		g.overlay(false, 4);
		log(where + ": first 5 s: " + warmingUp + ", slowest heat tick " + String.format("%.2f", peak) + " ms; a minute later: " + later);
		log(where + ": server tick with heat " + String.format("%.2f", withTick) + " ms, without " + String.format("%.2f", withoutTick) + " ms");
		log(where + ": frames per second with heat " + withFps + ", without " + withoutFps + ", overlay 4 blocks " + overlay4 + ", 8 blocks " + overlay8);
		check(withTick < 25, "a tick takes less than half of the 50 ms available");
	}

	private static double tickMillis(Game g) {
		g.settle(5);
		long start = System.nanoTime();
		g.settleExactly(400);
		return (System.nanoTime() - start) / 1e6 / 400;
	}

	private static int fps(Game g) {
		g.seconds(3);
		return g.context.computeOnClient(c -> c.getFps());
	}

	/** Range -1 switches the simulation off through the balance file, as a player could. */
	private static void range(Game g, int chunks) {
		try {
			Path file = FabricLoader.getInstance().getConfigDir().resolve(Balance.FILE_NAME);
			Files.writeString(file, "{\"simulation\": {\"rangeChunks\": " + chunks + "}}");
			g.command("reload");
			g.seconds(3);
			Files.delete(file);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Crafting, placing by hand, falling off with the wall, and reloading the balance file. */
	static void items(Game g) {
		ItemStack mercury = craft(g, 1, 3, Items.GLASS_PANE, Items.CINNABAR, Items.STICK);
		check(mercury.is(ModContent.MERCURY_THERMOMETER_ITEM), "mercury thermometer from cinnabar");
		check(craft(g, 1, 3, Items.GLASS_PANE, Items.REDSTONE, Items.STICK).is(ModContent.MERCURY_THERMOMETER_ITEM), "mercury thermometer from redstone");
		Item n = Items.IRON_NUGGET;
		check(craft(g, 3, 3, n, n, n, Items.REDSTONE, Items.GLASS_PANE, Items.QUARTZ, n, n, n).is(ModContent.DIGITAL_THERMOMETER_ITEM), "digital thermometer");
		Item c = Items.COPPER_INGOT;
		check(craft(g, 3, 2, c, c, Items.AMETHYST_SHARD, Items.AIR, Items.REDSTONE, c).is(ModContent.INFRARED_THERMOMETER), "infrared thermometer");

		Item w = Items.WHEAT;
		Item t = Items.STRING;
		ItemStack cloth = craft(g, 2, 2, w, t, t, w);
		check(cloth.is(ModContent.LINEN_CLOTH) && cloth.getCount() == 2, "two linen cloths from wheat and string");
		Item l = ModContent.LINEN_CLOTH;
		Item none = Items.AIR;
		check(craft(g, 3, 2, l, l, l, l, none, l).is(ModContent.LINEN_HAT) && craft(g, 3, 3, l, none, l, l, l, l, l, l, l).is(ModContent.LINEN_SHIRT)
				&& craft(g, 3, 3, l, l, l, l, none, l, l, none, l).is(ModContent.LINEN_TROUSERS) && craft(g, 3, 2, l, none, l, l, none, l).is(ModContent.LINEN_SANDALS), "all four linen pieces");

		g.command("gamemode survival @p");
		g.command("fill -2 %d 3 2 %d 3 stone", Y, Y + 3);
		g.command("give @p isotherm:digital_thermometer");
		g.stand(0.5, Y, 0.5, 0, 0);
		g.context.getInput().pressKey(o -> o.keyUse);
		g.ticks(10);
		BlockPos hung = new BlockPos(0, Y + 1, 2);
		check(g.server(p -> p.level().getBlockState(hung).is(ModContent.DIGITAL_THERMOMETER)), "a thermometer can be hung on a wall");
		g.command("setblock 0 %d 3 air", Y + 1);
		g.ticks(5);
		check(g.server(p -> p.level().getBlockState(hung).isAir()), "it comes off when the wall goes");
		g.ticks(40);
		check(g.server(p -> p.getInventory().contains(new ItemStack(ModContent.DIGITAL_THERMOMETER_ITEM)) || !p.level()
				.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(6)).isEmpty()), "and drops as an item");
	}

	private static ItemStack craft(Game g, int width, int height, Item... grid) {
		return g.server(p -> {
			ServerLevel level = p.level();
			CraftingInput input = CraftingInput.of(width, height, List.of(grid).stream().map(ItemStack::new).toList());
			return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level).map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
		});
	}

	/** Everything the client shows also arrives from a dedicated server, and only operators may change the rules there. */
	static void dedicated(ClientGameTestContext context) {
		context.runOnClient(c -> {
			ClientSettings.overlay = true;
			ClientSettings.overlayRadius = 3;
		});
		try (var server = context.worldBuilder().createServer(); var connection = server.connect()) {
			connection.waitForChunksRender();
			BlockPos fire = context.computeOnClient(c -> c.player.blockPosition().offset(2, 0, 0));
			server.runCommand("setblock %d %d %d campfire".formatted(fire.getX(), fire.getY(), fire.getZ()));
			context.waitTicks(160);
			float above = context.computeOnClient(c -> TemperatureOverlay.at(fire.above()));
			float truth = server.computeOnServer(s -> WorldHeat.of(connection.getServerLevel()).temperature(fire.above()));
			log("dedicated server: air above the campfire is " + f(truth) + ", the client shows " + f(above));
			float ambient = server.computeOnServer(s -> WorldHeat.of(connection.getServerLevel()).ambient(fire.above()));
			check(above > ambient + 5 && Math.abs(above - truth) < 3, "the overlay works on a dedicated server");
			check(context.computeOnClient(c -> ClientStatus.rule(3) && ClientStatus.seasonLength == 8 && ClientStatus.year < 1), "so does the season, spring");
			check(!context.computeOnClient(c -> ClientStatus.mayChangeRules), "an ordinary player may not change the rules");
			context.runOnClient(c -> ClientPlayNetworking.send(new Payloads.SetRule(0, false)));
			context.waitTicks(10);
			check(server.computeOnServer(s -> connection.getServerLevel().getGameRules().get(ModRules.THIRST)), "and the server ignores attempts");
			server.runCommand("op @a");
			context.waitTicks(10);
			check(context.computeOnClient(c -> ClientStatus.mayChangeRules), "an operator may");
			context.runOnClient(c -> ClientPlayNetworking.send(new Payloads.SetRule(0, false)));
			context.waitTicks(10);
			check(!server.computeOnServer(s -> connection.getServerLevel().getGameRules().get(ModRules.THIRST)), "and it works");
		}
	}
}
