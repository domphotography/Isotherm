package dev.isotherm.test;

import static dev.isotherm.test.Game.Y;
import static dev.isotherm.test.Game.check;
import static dev.isotherm.test.Game.f;
import static dev.isotherm.test.Game.log;

import dev.isotherm.block.ThermometerBlockEntity;
import dev.isotherm.player.PlayerClimate;
import dev.isotherm.world.Seasons;
import java.util.List;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Redstone, thawing, mobs and clothing. */
final class IdeaScenarios {
	private IdeaScenarios() {
	}

	private static BlockState state(Game g, int x, int y, int z) {
		return g.server(p -> p.level().getBlockState(new BlockPos(x, y, z)));
	}

	private static Block block(Game g, int x, int y, int z) {
		return state(g, x, y, z).getBlock();
	}

	static void redstone(Game g) {
		g.command("gamemode creative @p");
		g.command("fill 0 %d 0 8 %d 8 spruce_planks hollow", Y - 1, Y + 4);
		// Mercury inside, a comparator behind the wall reading it, and dust to show the strength.
		g.command("setblock 3 %d 1 isotherm:mercury_thermometer[facing=south]", Y);
		g.command("setblock 3 %d -1 comparator[facing=south]", Y);
		g.command("fill 3 %d -9 3 %d -2 redstone_wire", Y, Y);
		// Digital with a lamp in the wall above it and one behind the wall.
		g.command("setblock 5 %d 1 isotherm:digital_thermometer[facing=south]", Y + 1);
		g.command("setblock 5 %d 1 redstone_lamp", Y + 2);
		g.command("setblock 5 %d -1 redstone_lamp", Y + 1);
		g.stand(5.5, Y, 3.2, 180, 0);
		g.ticks(20);
		int cool = state(g, 3, Y, -2).getValue(BlockStateProperties.POWER);

		// Set the thermostat by hand: first press takes the present temperature, then up to 25 or so.
		g.context.getInput().lookAt(180, 0.5F);
		g.ticks(3);
		g.context.getInput().pressKey(o -> o.keyUse);
		g.ticks(5);
		Integer first = setPoint(g);
		for (int i = 0; i < 6; i++) {
			g.context.getInput().pressKey(o -> o.keyUse);
			g.ticks(5);
		}

		Integer raised = setPoint(g);
		g.context.getInput().lookAt(180, 5);
		g.ticks(3);
		g.context.getInput().pressKey(o -> o.keyUse);
		g.ticks(5);
		log("set point: first press " + first + ", six more " + raised + ", one on the lower half " + setPoint(g));
		check(first == 18 || first == 19, "the first press takes the present temperature");
		check(raised == first + 6 && setPoint(g) == raised - 1, "the upper half raises, the lower half lowers");
		check(!lamp(g, 5, Y + 2, 1) && !lamp(g, 5, Y + 1, -1), "off while it is cooler");
		g.command("setblock 6 %d 5 campfire", Y);
		int second = 0;
		while (!lamp(g, 5, Y + 2, 1) && second < 300) {
			g.settle(2);
			second += 2;
		}

		log("switched on after " + second + " s at " + f(g.temp(5, Y + 1, 1)));
		check(lamp(g, 5, Y + 2, 1) && lamp(g, 5, Y + 1, -1), "lamps beside it and behind the wall light up");
		g.settle(120);
		int warm = state(g, 3, Y, -2).getValue(BlockStateProperties.POWER);
		log("comparator strength at " + f(g.temp(3, Y, 1)) + ": " + (warm + 0) + " on the first dust, was " + cool);
		check(warm > cool, "the comparator follows the temperature");
		g.shot("thermostat");
		g.command("setblock 6 %d 5 air", Y);
		g.settle(500);
		check(!lamp(g, 5, Y + 2, 1), "off again when it has cooled down");
		g.reopen();
		check(setPoint(g) == first + 5, "the set temperature is saved");
	}

	private static Integer setPoint(Game g) {
		return g.server(p -> ((ThermometerBlockEntity) p.level().getBlockEntity(new BlockPos(5, Y + 1, 1))).setPoint());
	}

	private static boolean lamp(Game g, int x, int y, int z) {
		return state(g, x, y, z).getValue(BlockStateProperties.LIT);
	}

	static void thaw(Game g) {
		g.command("gamemode creative @p");
		// 1. Natural snow in a cold biome: stays, even in midsummer. A campfire clears a patch.
		g.biome("snowy_plains");
		g.command("time set 8000");
		g.command("gamerule isotherm:seasons true");
		g.server(p -> {
			Seasons.setYear(p.level().getServer(), 1.5);
			return null;
		});
		g.command("fill -12 %d -12 12 %d 12 snow[layers=2]", Y, Y);
		g.command("fill 6 %d -12 9 %d -9 ice", Y - 1, Y - 1);
		g.command("fill 6 %d -12 9 %d -9 air", Y, Y);
		g.command("setblock 0 %d 0 campfire", Y);
		g.stand(0.5, Y, 7.5, 180, 35);
		log("snowy plains in midsummer: " + f(g.temp(10, Y + 1, 10)));
		g.settle(5);
		g.shot("thaw_before");
		int partly = 0;
		for (int s = 5; s <= 200; s += 5) {
			g.settle(5);
			BlockState beside = state(g, 1, Y, 0);
			partly = partly == 0 && beside.is(Blocks.SNOW) && beside.getValue(BlockStateProperties.LAYERS) == 1 ? s : partly;
			if (beside.isAir()) {
				log("snow beside the campfire: one layer gone after " + partly + " s, all of it after " + s + " s");
				break;
			}
		}

		g.settle(200);
		long left = g.server(p -> BlockPos.betweenClosedStream(-12, Y, -12, 12, Y, 12).filter(b -> p.level().getBlockState(b).is(Blocks.SNOW)).count());
		log("snow blocks left of " + (625 - 16 - 1) + ": " + left);
		g.shot("thaw_after");
		check(block(g, 1, Y, 0) == Blocks.AIR, "the snow beside the campfire has thawed");
		check(block(g, 8, Y, 8) == Blocks.SNOW && block(g, -8, Y, -8) == Blocks.SNOW && left > 500, "natural snow survives the summer");
		check(block(g, 8, Y - 1, -11) == Blocks.ICE, "so does ice");
		g.command("gamerule isotherm:seasons false");

		// 2. In a warm biome they thaw by themselves; packed ice needs real heat.
		g.command("setblock 0 %d 0 air", Y);
		g.biome("plains");
		g.command("fill -12 %d -12 12 %d 12 air", Y, Y);
		g.command("setblock -6 %d 0 ice", Y - 1);
		g.command("setblock -3 %d 0 snow_block", Y);
		g.command("setblock 3 %d 0 packed_ice", Y);
		g.command("setblock 6 %d 0 packed_ice", Y);
		g.command("setblock 7 %d 0 lava", Y - 1);
		g.command("setblock 6 %d 0 copper_block", Y - 1);
		g.command("gamerule isotherm:melting false");
		g.settle(150);
		check(block(g, -6, Y - 1, 0) == Blocks.ICE && block(g, -3, Y, 0) == Blocks.SNOW_BLOCK, "nothing thaws with melting switched off");
		g.command("gamerule isotherm:melting true");
		g.settle(150);
		check(block(g, -6, Y - 1, 0) == Blocks.WATER, "ice turns into water on the plains");
		check(block(g, -3, Y, 0) == Blocks.AIR, "a snow block thaws");
		check(block(g, 3, Y, 0) == Blocks.PACKED_ICE, "packed ice does not");
		check(block(g, 6, Y, 0) != Blocks.PACKED_ICE, "unless it stands on hot copper");

		// 3. It does not come straight back beside a fire in the snow.
		g.biome("snowy_plains");
		g.command("fill -12 %d -12 12 %d 12 air", Y, Y);
		g.command("setblock 0 %d 0 campfire", Y);
		g.settle(60);
		boolean warm = g.server(p -> dev.isotherm.world.WorldHeat.of(p.level()).keptWarm(new BlockPos(1, Y, 0)));
		boolean cold = g.server(p -> dev.isotherm.world.WorldHeat.of(p.level()).keptWarm(new BlockPos(10, Y, 10)));
		g.command("weather rain");
		g.settle(10);
		g.command("gamerule max_snow_accumulation_height 1");
		g.server(p -> {
			for (int i = 0; i < 50; i++) {
				p.level().tickPrecipitation(new BlockPos(1, Y, 0));
				p.level().tickPrecipitation(new BlockPos(10, Y, 10));
			}

			return null;
		});
		log("kept warm beside the fire: " + warm + ", far away: " + cold + "; after snowfall: " + block(g, 1, Y, 0) + ", " + block(g, 10, Y, 10));
		check(warm && !cold && block(g, 1, Y, 0) == Blocks.AIR && block(g, 10, Y, 10) == Blocks.SNOW, "snow falls on cold ground but not on warm");
	}

	private static List<LivingEntity> all(net.minecraft.server.level.ServerPlayer p, String tag) {
		return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(-40, Y - 3, -40, 40, Y + 20, 40), e -> e.entityTags().contains(tag));
	}

	private static double mean(Game g, String tag, ToDoubleFunction<LivingEntity> value) {
		return g.server(p -> all(p, tag).stream().mapToDouble(value).average().orElse(Double.NaN));
	}

	/** 1 where a chicken feels fine, else 0. */
	private static double likes(net.minecraft.world.level.Level level, BlockPos pos) {
		float t = dev.isotherm.world.WorldHeat.of((net.minecraft.server.level.ServerLevel) level).temperature(pos);
		float[] range = dev.isotherm.Balance.get().mobs.defaultComfort();
		return t >= range[0] && t <= range[1] ? 1 : 0;
	}

	static void mobs(Game g) {
		g.command("gamemode creative @p");
		g.command("difficulty normal");
		g.stand(0.5, Y, 14.5, 180, 25);
		// 1. Chickens in a cold pen with one warm end. The same pen without fire for comparison.
		g.biome("snowy_plains");
		for (int z : new int[]{-8, 4}) {
			g.command("fill -10 %d %d 10 %d %d glass", Y, z, Y + 2, z + 6);
			g.command("fill -9 %d %d 9 %d %d air", Y, z + 1, Y + 2, z + 5);
			g.command("fill -10 %d %d 10 %d %d glass", Y + 3, z, Y + 3, z + 6);
			String tag = z < 0 ? "warm" : "plain";
			for (int i = 0; i < 8; i++) {
				g.command("summon chicken %d %d %d {Tags:[\"%s\"],Age:0}", 2 + i % 4, Y, z + 2 + i / 4, tag);
			}
		}

		// Behind the stone end wall of one pen there is a little lava.
		g.command("fill -12 %d -8 -10 %d -2 stone", Y, Y + 2);
		g.command("fill -11 %d -6 -11 %d -4 lava", Y, Y);
		g.settle(240);
		double warm = 0;
		double plain = 0;
		double comfortable = 0;
		for (int i = 0; i < 40; i++) {
			g.settle(4);
			warm += mean(g, "warm", e -> e.getX()) / 40;
			plain += mean(g, "plain", e -> e.getX()) / 40;
			comfortable += mean(g, "warm", e -> likes(e.level(), e.blockPosition())) / 40;
		}

		double floor = g.server(p -> BlockPos.betweenClosedStream(-9, Y, -7, 9, Y, -3).mapToDouble(b -> likes(p.level(), b)).average().orElse(0));
		log("chickens spend " + Math.round(comfortable * 100) + "% of the time where they like it, which is " + Math.round(floor * 100) + "% of the pen");
		log("mean x of chickens: pen with warmth at x = -10: " + f(warm) + ", pen without: " + f(plain) + "; alive " + g.server(p -> all(p, "warm").size())
				+ "; warm pen from x = -9: " + f(g.temp(-9, Y, -5)) + ", "
				+ f(g.temp(-7, Y, -5)) + ", " + f(g.temp(-4, Y, -5)) + ", " + f(g.temp(0, Y, -5)) + ", " + f(g.temp(8, Y, -5)) + ", other pen " + f(g.temp(0, Y, 7)));
		// They keep wandering; take the picture at a moment when most are where they like it.
		for (int i = 0; i < 60 && mean(g, "warm", e -> likes(e.level(), e.blockPosition())) < 0.8; i++) {
			g.settle(3);
		}

		g.stand(-1.5, Y + 5, 2.5, 145, 48);
		g.shot("mobs_warm");
		check(g.server(p -> all(p, "warm").size()) == 8 && g.server(p -> all(p, "plain").size()) == 8, "neither the cold nor the hot wall harmed any");
		check(comfortable > floor * 1.8, "cold chickens gather in the warm part");
		g.command("kill @e[type=chicken]");
		g.command("fill -12 %d -8 10 %d 10 air", Y, Y + 3);
		g.command("fill -10 %d -8 10 %d 10 grass_block", Y - 1, Y - 1);

		// 2. A hot floor hurts a pig, which runs off; a villager is spared.
		g.biome("plains");
		g.command("fill -2 %d -2 2 %d 2 copper_block", Y - 1, Y - 1);
		g.command("fill -2 %d -2 2 %d 2 lava", Y - 2, Y - 2);
		g.settle(20);
		log("hot floor: " + f(g.temp(0, Y - 1, 0)));
		g.command("summon pig 0 %d 0 {Tags:[\"pig\"]}", Y);
		g.command("summon pig -1 %d -1 {Tags:[\"stuck\"],attributes:[{id:\"minecraft:movement_speed\",base:0.0}]}", Y);
		g.command("summon villager 1 %d 1 {Tags:[\"villager\"],attributes:[{id:\"minecraft:movement_speed\",base:0.0}]}", Y);
		g.command("summon zombie 40 %d 40 {Tags:[\"far\"],NoAI:1b}", Y);
		g.settle(6);
		double pigHealth = mean(g, "pig", LivingEntity::getHealth);
		double away = mean(g, "pig", e -> Math.max(Math.abs(e.getX() - 0.5), Math.abs(e.getZ() - 0.5)));
		log("after 6 s: pig health " + f(pigHealth) + " of 10, " + f(away) + " blocks from the middle; villager health " + f(mean(g, "villager", LivingEntity::getHealth)));
		double stuck = mean(g, "stuck", LivingEntity::getHealth);
		check(!(stuck > 5), "a pig that cannot leave is hurt: " + stuck);
		check(away > 2.5 && pigHealth > 5, "one that can runs off the hot floor");
		check(mean(g, "villager", e -> e.onGround() && Math.abs(e.getX()) < 2.5 ? 1 : 0) == 1, "the villager stands on the hot floor");
		check(mean(g, "villager", LivingEntity::getHealth) == 20, "villagers are spared");

		// 3. A snow golem is fine on the plains but melts in the heat.
		g.command("summon snow_golem 8 %d 8 {Tags:[\"cool\"],NoAI:1b}", Y);
		g.command("fill -12 %d 4 -6 %d 10 white_wool hollow", Y - 1, Y + 4);
		g.command("setblock -11 %d 5 campfire", Y);
		g.command("setblock -7 %d 9 campfire", Y);
		g.settle(150);
		g.command("summon snow_golem -9 %d 7 {Tags:[\"hot\"],NoAI:1b}", Y);
		g.settle(20);
		log("snow golems: at " + f(g.temp(8, Y + 1, 8)) + " health " + f(mean(g, "cool", LivingEntity::getHealth)) + ", at " + f(g.temp(-9, Y + 1, 7)) + " left "
				+ g.server(p -> all(p, "hot").stream().filter(LivingEntity::isAlive).count()));
		check(mean(g, "cool", LivingEntity::getHealth) == 4, "a snow golem on the plains is fine");
		check(g.server(p -> all(p, "hot").stream().noneMatch(LivingEntity::isAlive)), "one in the heat melts");
	}

	static void linen(Game g) {
		g.command("difficulty normal");
		g.biome("desert");
		g.command("time set 8000");
		g.command("gamemode survival @p");
		g.stand(0.5, Y, 0.5, 0, 0);
		float bare = drain(g);
		String felt = g.server(p -> f(PlayerClimate.of(p).felt()));
		String[] slots = {"head", "chest", "legs", "feet"};
		String[] pieces = {"hat", "shirt", "trousers", "sandals"};
		for (int i = 0; i < 4; i++) {
			g.command("item replace entity @p armor.%s with isotherm:linen_%s", slots[i], pieces[i]);
		}

		float linen = drain(g);
		log("desert at " + g.server(p -> f(PlayerClimate.of(p).airTemperature())) + ": bare feels like " + felt + " and costs " + bare
				+ " thirst in 30 s; in linen it feels like " + g.server(p -> f(PlayerClimate.of(p).felt())) + " and costs " + linen);
		check(linen < bare * 0.5, "linen halves the thirst in the desert at least");
		g.context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		g.ticks(5);
		g.shot("linen");
		g.context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));

		// Sandals on hot copper, against bare feet.
		g.command("fill 1 %d 10 12 %d 10 copper_block", Y - 1, Y - 1);
		g.command("setblock 0 %d 10 lava", Y - 1);
		g.settle(75);
		float[] lost = new float[2];
		for (int i = 0; i < 2; i++) {
			if (i == 1) {
				g.command("item replace entity @p armor.feet with air");
			}

			g.command("effect give @p instant_health 1 10");
			g.stand(10.5, Y, 10.5, 90, 20);
			g.command("effect give @p instant_health 1 10");
			g.ticks(2);
			float before = g.server(p -> p.getHealth());
			g.seconds(2);
			lost[i] = before - g.server(p -> p.getHealth());
			g.stand(4.5, Y, 4.5, 0, 0);
		}

		log("2 s on copper at " + f(g.temp(10, Y - 1, 10)) + ": sandals " + f(lost[0]) + ", barefoot " + f(lost[1]) + " health");
		check(lost[0] == 0 && lost[1] > 0, "sandals protect from moderately hot blocks");
	}

	private static float drain(Game g) {
		g.server(p -> {
			PlayerClimate.setThirst(p, 20);
			return null;
		});
		g.ticks(6);
		float start = g.server(PlayerClimate::thirst);
		g.settle(30);
		return start - g.server(PlayerClimate::thirst);
	}
}
