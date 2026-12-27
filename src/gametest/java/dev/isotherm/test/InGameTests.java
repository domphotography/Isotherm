package dev.isotherm.test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Runs the scenario named by -Pscenario, or all of them, in the real game. */
public class InGameTests implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Map<String, Consumer<Game>> scenarios = new LinkedHashMap<>();
		scenarios.put("room", HeatScenarios::room);
		scenarios.put("chain", HeatScenarios::chain);
		scenarios.put("thermometers", HeatScenarios::thermometers);
		scenarios.put("saving", HeatScenarios::saving);
		scenarios.put("freeze", PlayerScenarios::freeze);
		scenarios.put("shelter", PlayerScenarios::shelter);
		scenarios.put("glide", PlayerScenarios::glide);
		scenarios.put("sink", PlayerScenarios::sink);
		scenarios.put("thirst", PlayerScenarios::thirst);
		scenarios.put("menu", PlayerScenarios::menu);
		scenarios.put("biomes", ClimateScenarios::biomes);
		scenarios.put("borders", ClimateScenarios::borders);
		scenarios.put("seasons", ClimateScenarios::seasons);
		scenarios.put("glow", GlowScenarios::glow);
		scenarios.put("glass", GlowScenarios::glass);
		scenarios.put("redstone", IdeaScenarios::redstone);
		scenarios.put("thaw", IdeaScenarios::thaw);
		scenarios.put("mobs", IdeaScenarios::mobs);
		scenarios.put("linen", IdeaScenarios::linen);
		scenarios.put("items", SystemScenarios::items);
		scenarios.put("lake", SystemScenarios::lake);
		scenarios.put("nether", SystemScenarios::nether);
		scenarios.put("pipe", GuideScenarios::pipe);
		scenarios.put("recipes", GuideScenarios::recipes);
		scenarios.put("soar", GuideScenarios::soar);
		scenarios.put("dedicated", null);
		String wanted = System.getProperty("isotherm.scenario", "all");
		if (!wanted.equals("all") && !scenarios.containsKey(wanted)) {
			throw new IllegalArgumentException("Unknown scenario " + wanted + "; there are " + scenarios.keySet());
		}

		scenarios.forEach((name, scenario) -> {
			if (wanted.equals("all") || wanted.equals(name)) {
				Game.log("=== " + name);
				if (name.equals("dedicated")) {
					SystemScenarios.dedicated(context);
					Game.log("=== " + name + " passed");
					return;
				}

				try (Game game = new Game(context)) {
					scenario.accept(game);
				}

				Game.log("=== " + name + " passed");
			}
		});
	}
}
