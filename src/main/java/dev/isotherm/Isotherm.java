package dev.isotherm;

import dev.isotherm.block.ModContent;
import dev.isotherm.mob.MobClimate;
import dev.isotherm.net.ModNetworking;
import dev.isotherm.player.PlayerClimate;
import dev.isotherm.world.Seasons;
import dev.isotherm.world.WorldHeat;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Isotherm implements ModInitializer {
	public static final String MOD_ID = "isotherm";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModRules.init();
		ModContent.init();
		ModNetworking.init();
		WorldHeat.init();
		Seasons.init();
		PlayerClimate.init();
		MobClimate.init();
		ServerLifecycleEvents.SERVER_STARTING.register(Isotherm::loadBalance);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
			loadBalance(server);
			WorldHeat.reloadAll(server);
		});
	}

	private static void loadBalance(MinecraftServer server) {
		Exception problem = Balance.reload(FabricLoader.getInstance().getConfigDir());
		if (problem != null) {
			LOGGER.error("Could not read config/{}; using the default balance until it is fixed", Balance.FILE_NAME, problem);
		}
	}
}
