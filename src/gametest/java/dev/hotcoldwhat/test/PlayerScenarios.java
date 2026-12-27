package dev.hotcoldwhat.test;

import static dev.hotcoldwhat.test.Game.Y;
import static dev.hotcoldwhat.test.Game.check;
import static dev.hotcoldwhat.test.Game.f;
import static dev.hotcoldwhat.test.Game.log;

import dev.hotcoldwhat.ModRules;
import dev.hotcoldwhat.client.ClientSettings;
import dev.hotcoldwhat.client.HotColdWhatClient;
import dev.hotcoldwhat.client.SettingsScreen;
import dev.hotcoldwhat.player.ClientStatus;
import dev.hotcoldwhat.player.PlayerClimate;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;

final class PlayerScenarios {
	private PlayerScenarios() {
	}

	private static void frozenPeaks(Game g) {
		g.biome("frozen_peaks");
		g.command("fill -8 %d -8 16 %d 16 snow_block", Y - 1, Y - 1);
		g.command("time set midnight");
		g.command("difficulty normal");
	}

	private static float health(Game g) {
		return g.server(ServerPlayer::getHealth);
	}

	private static String state(Game g) {
		return g.server(p -> "air " + f(PlayerClimate.of(p).airTemperature()) + ", feels like " + f(PlayerClimate.of(p).felt()) + ", frost "
				+ Math.round(p.getPercentFrozen() * 100) + "%, health " + f(p.getHealth()));
	}

	/** Requirement 3, first half: without protection the cold kills. */
	static void freeze(Game g) {
		frozenPeaks(g);
		g.stand(0.5, Y, 0.5, 0, 10);
		g.command("gamemode survival @p");
		g.ticks(10);
		log("on arrival: " + state(g));
		check(g.server(p -> PlayerClimate.of(p).felt()) < -15, "it is very cold");
		double speed = g.server(p -> p.getAttributeValue(Attributes.MOVEMENT_SPEED));
		String[] cause = {"none"};
		int second = 0;
		boolean pictured = false;
		while (health(g) > 0 && second < 300) {
			g.settle(5);
			second += 5;
			g.server(p -> p.getLastDamageSource() == null ? cause[0] : (cause[0] = p.getLastDamageSource().getMsgId()));
			if (second % 15 == 0) {
				log(second + "s: " + state(g));
			}

			if (!pictured && g.server(p -> p.isFullyFrozen()) && health(g) < 16) {
				pictured = true;
				double slow = g.server(p -> p.getAttributeValue(Attributes.MOVEMENT_SPEED));
				check(slow < speed, "freezing slows: speed " + speed + " -> " + slow);
				g.shot("freezing");
			}
		}

		check(health(g) <= 0, "frozen to death after " + second + "s");
		g.ticks(10);
		g.shot("frozen_to_death");
		String death = g.server(p -> p.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)) + " death(s), last hurt by " + cause[0]);
		log("cause of death: " + death);
		check(cause[0].equals("freeze"), "died of the cold");
	}

	/** Requirement 3, second half: leather and a hut with a fire keep you alive in the same place. */
	static void shelter(Game g) {
		frozenPeaks(g);
		g.command("gamemode creative @p");
		g.command("fill 0 %d 0 6 %d 6 spruce_planks hollow", Y - 1, Y + 3);
		g.command("setblock 3 %d 1 campfire", Y);
		g.stand(3.5, Y, 4.5, 180, 10);
		g.settle(60);
		g.command("gamemode survival @p");
		g.settle(120);
		log("two minutes in a hut with a campfire: " + state(g));
		check(health(g) == 20 && g.server(p -> p.getTicksFrozen()) == 0, "the hut keeps you warm");
		g.shot("shelter");

		// Outside, clothes buy time but not safety.
		g.stand(12.5, Y, 12.5, 0, 10);
		g.settle(20);
		String bare = state(g);
		int bareFrost = g.server(p -> p.getTicksFrozen());
		g.command("item replace entity @p armor.head with leather_helmet");
		g.command("item replace entity @p armor.chest with leather_chestplate");
		g.command("item replace entity @p armor.legs with leather_leggings");
		g.command("item replace entity @p armor.feet with leather_boots");
		g.server(p -> {
			p.setTicksFrozen(0);
			return null;
		});
		g.settle(20);
		log("20 s outside bare: " + bare + "; in leather: " + state(g));
		check(g.server(p -> p.getTicksFrozen()) < bareFrost / 2, "leather slows freezing a lot");
	}

	static float glideOnce(Game g, String what) {
		g.command("gamemode survival @p");
		g.command("item replace entity @p armor.chest with elytra");
		g.command("fill 0 %d -35 1 %d -34 glass", Y + 14, Y + 14);
		g.stand(0.5, Y + 15, -34.5, 0, 0);
		// Always start with the same height and speed, so that runs can be compared.
		g.command("tp @p 0.5 %d -32 0 0", Y + 18);
		g.ticks(4);
		g.context.runOnClient(c -> {
			c.player.setDeltaMovement(0, 0, 0.8);
			c.player.startFallFlying();
			c.player.connection.send(new ServerboundPlayerCommandPacket(c.player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
		});
		g.ticks(4);
		boolean gliding = g.server(p -> p.isFallFlying());
		StringBuilder line = new StringBuilder(what + ": height above ground by distance");
		float highestGain = 0;
		float previous = Float.MAX_VALUE;
		float updraft = 0;
		boolean pictured = false;
		double y = 0;
		for (int t = 0; t < 160; t++) {
			g.ticks(1);
			double[] p = g.context.computeOnClient(c -> new double[]{c.player.getY() - Y, c.player.getZ(), c.player.onGround() ? 1 : 0});
			if (p[2] > 0 || p[1] > 34) {
				break;
			}

			y = p[0];
			updraft = Math.max(updraft, g.context.computeOnClient(c -> ClientStatus.updraft));
			highestGain = Math.max(highestGain, (float) y - previous);
			previous = (float) y;
			if (t % 10 == 0) {
				line.append(" z").append(Math.round(p[1])).append('=').append(f(y));
			}

			if (!pictured && what.contains("lava") && p[1] > -9) {
				pictured = true;
				g.shot("thermal");
			}
		}

		log(line + "; strongest updraft " + updraft + ", final height " + f(y));
		check(gliding, "gliding");
		return (float) y;
	}

	/** Requirement 4: gliding over lava gains lift. */
	static void glide(Game g) {
		g.command("gamerule fall_damage false");
		float plain = glideOnce(g, "over grass");
		g.command("gamemode creative @p");
		g.stand(0.5, Y + 25, 0.5, 0, 0);
		g.command("fill -12 %d -12 12 %d 12 lava", Y - 1, Y - 1);
		g.settle(40);
		log("air above the lava: " + f(g.temp(0, Y + 1, 0)) + " at 2, " + f(g.temp(0, Y + 9, 0)) + " at 10, " + f(g.temp(0, Y + 24, 0)) + " at 25 blocks");
		float lifted = glideOnce(g, "over lava");
		check(lifted > plain + 5, "lava lifts the glider by " + f(lifted - plain) + " blocks");
		g.command("gamerule hotcoldwhat:thermals false");
		g.ticks(5);
		float off = glideOnce(g, "over lava with thermals off");
		check(Math.abs(off - plain) < 1.5, "no lift with thermals switched off");
	}

	/** Cold air lies low over ice in a warm place and pushes a glider down. */
	static void sink(Game g) {
		g.command("gamerule fall_damage false");
		g.command("time set 8000");
		g.biome("desert");
		float[] depth = new float[2];
		for (int run = 0; run < 2; run++) {
			if (run == 1) {
				g.command("gamemode creative @p");
				g.stand(0.5, Y + 6, 0.5, 0, 0);
				g.command("fill -8 %d -8 8 %d 8 blue_ice", Y - 1, Y - 1);
				g.command("fill -8 %d -8 8 %d 8 blue_ice", Y + 9, Y + 9);
				g.settle(60);
				log("over the ice: " + f(g.temp(0, Y, 0)) + " at 1, " + f(g.temp(0, Y + 3, 0)) + " at 4, " + f(g.temp(0, Y + 7, 0)) + " at 8 blocks, desert "
						+ f(g.heat(h -> h.ambient(new net.minecraft.core.BlockPos(0, Y, 0)))));
			}

			g.command("gamemode survival @p");
			g.command("item replace entity @p armor.chest with elytra");
			// Touch the ground first: starting while still gliding would stop the glide instead.
			g.stand(0.5, Y, -12.5, 0, 0);
			g.ticks(10);
			g.command("tp @p 0.5 %d -10 0 0", Y + 7);
			g.ticks(4);
			g.context.runOnClient(c -> {
				c.player.setDeltaMovement(0, 0, 0.8);
				c.player.startFallFlying();
				c.player.connection.send(new ServerboundPlayerCommandPacket(c.player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
			});
			float strongest = 0;
			boolean gliding = true;
			double y = 0;
			for (int t = 0; t < 40; t++) {
				g.ticks(1);
				double[] p = g.context.computeOnClient(c -> new double[]{c.player.getY() - Y, c.player.getZ(), ClientStatus.updraft, c.player.isFallFlying() ? 1 : 0});
				gliding &= p[3] > 0 || t < 2;
				strongest = Math.min(strongest, (float) p[2]);
				y = p[0];
				if (p[1] > 8) {
					break;
				}
			}

			check(gliding, "gliding all the way");
			check(run == 0 || strongest < -0.1F, "there is a downdraft over the ice");
			depth[run] = (float) y;
			log((run == 0 ? "over sand" : "over ice") + ": height at the far side " + f(y) + ", strongest downdraft " + strongest);
		}

		check(depth[1] < depth[0] - 0.5, "cold air pushes the glider down");
	}

	static void thirst(Game g) {
		g.command("difficulty normal");
		g.command("gamemode survival @p");
		g.stand(0.5, Y, 0.5, 0, 60);
		float start = g.server(PlayerClimate::thirst);
		g.settle(30);
		float mild = start - g.server(PlayerClimate::thirst);
		g.biome("desert");
		g.command("time set 8000");
		g.ticks(10);
		start = g.server(PlayerClimate::thirst);
		g.settle(30);
		float hot = start - g.server(PlayerClimate::thirst);
		log("thirst lost in 30 s: plains " + mild + ", desert " + hot + "; " + state(g));
		check(hot > mild * 1.8, "heat makes thirsty");

		// Drinking: a water bottle by the use key, and a water block with an empty hand.
		g.server(p -> {
			PlayerClimate.setThirst(p, 5);
			return null;
		});
		g.ticks(10);
		g.shot("thirst_bar");
		g.command("item replace entity @p weapon.mainhand with potion[potion_contents=water]");
		g.ticks(5);
		g.context.getInput().holdKeyFor(o -> o.keyUse, 40);
		g.ticks(5);
		float bottle = g.server(PlayerClimate::thirst);
		check(bottle > 12.5, "a water bottle quenches: 5 -> " + f(bottle));
		g.command("clear @p");
		g.command("setblock 0 %d 1 water", Y - 1);
		g.stand(0.5, Y, 0.5, 0, 60);
		g.context.getInput().holdKey(o -> o.keyShift);
		g.ticks(5);
		g.context.getInput().pressKey(o -> o.keyUse);
		g.ticks(5);
		g.context.getInput().releaseKey(o -> o.keyShift);
		float block = g.server(PlayerClimate::thirst);
		check(block > bottle + 1, "drinking from a water block: " + f(bottle) + " -> " + f(block));

		// Sprinting, checked on the client, which decides about it.
		for (int points : new int[]{7, 6}) {
			g.server(p -> {
				PlayerClimate.setThirst(p, points - 0.01F);
				return null;
			});
			g.command("setblock 0 %d 1 stone", Y - 1);
			g.stand(0.5, Y, 0.5, 180, 0);
			g.ticks(8);
			g.context.getInput().holdKey(o -> o.keyUp);
			g.context.getInput().holdKey(o -> o.keySprint);
			g.ticks(8);
			boolean sprints = g.context.computeOnClient(c -> c.player.isSprinting());
			g.context.getInput().releaseKey(o -> o.keySprint);
			g.context.getInput().releaseKey(o -> o.keyUp);
			check(sprints == (points == 7), "with " + points + " thirst points, sprinting: " + sprints);
		}

		g.server(p -> {
			PlayerClimate.setThirst(p, 0);
			return null;
		});
		g.settle(10);
		boolean weak = g.server(p -> p.hasEffect(MobEffects.SLOWNESS));
		log("parched for 10 s: " + state(g));
		check(health(g) < 20 && weak, "dehydration hurts and weakens");
		g.command("gamerule hotcoldwhat:thirst false");
		g.command("effect give @p instant_health 1 10");
		g.settle(10);
		check(health(g) == 20, "nothing happens with thirst switched off");
	}

	static void menu(Game g) {
		g.command("gamemode survival @p");
		g.ticks(10);
		g.context.getInput().pressKey(HotColdWhatClient.SETTINGS_KEY);
		g.context.waitForScreen(SettingsScreen.class);
		g.ticks(5);
		boolean overlayBefore = ClientSettings.overlay;
		g.context.clickScreenButton("hotcoldwhat.settings.overlay");
		check(ClientSettings.overlay != overlayBefore, "the overlay button works");
		g.context.clickScreenButton("hotcoldwhat.settings.overlay");
		g.context.clickScreenButton("hotcoldwhat.settings.unit");
		check(ClientSettings.fahrenheit, "the unit button works");
		g.context.clickScreenButton("hotcoldwhat.settings.unit");
		String[] buttons = {"thirst", "damage", "thermals", "seasons"};
		for (int i = 0; i < buttons.length; i++) {
			int rule = i;
			g.context.clickScreenButton("hotcoldwhat.settings." + buttons[i]);
			g.ticks(5);
			boolean before = i != 3; // the tests start with seasons off
			check(g.server(p -> p.level().getGameRules().get(ModRules.ALL.get(rule))) != before, buttons[i] + " toggled on the server");
			g.context.clickScreenButton("hotcoldwhat.settings." + buttons[i]);
			g.ticks(5);
			check(g.server(p -> p.level().getGameRules().get(ModRules.ALL.get(rule))) == before, buttons[i] + " toggled back");
		}

		g.context.clickScreenButton("hotcoldwhat.settings.season_length");
		g.ticks(5);
		check(g.server(p -> p.level().getGameRules().get(ModRules.SEASON_LENGTH)) == 10, "season length 8 -> 10 days on the server");
		g.command("gamerule hotcoldwhat:season_length 8");
		g.command("gamerule hotcoldwhat:seasons true");
		g.context.clickScreenButton("gui.done");
		g.ticks(10);
		g.context.getInput().pressKey(HotColdWhatClient.SETTINGS_KEY);
		g.context.waitForScreen(SettingsScreen.class);
		g.ticks(5);
		g.shot("settings");
		g.context.clickScreenButton("gui.done");
		g.context.getInput().pressKey(HotColdWhatClient.OVERLAY_KEY);
		g.ticks(2);
		check(ClientSettings.overlay, "the overlay key works");
		g.context.getInput().pressKey(HotColdWhatClient.OVERLAY_KEY);
		g.context.setScreen(() -> new PauseScreen(true));
		g.ticks(5);
		g.shot("pause");
		g.context.clickScreenButton("hotcoldwhat.settings.open");
		g.context.waitForScreen(SettingsScreen.class);
		g.context.setScreen(() -> null);
	}
}
