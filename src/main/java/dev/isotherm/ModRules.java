package dev.isotherm;

import java.util.List;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** The world rules of the settings menu. As game rules they are saved per world and also work through /gamerule. */
public final class ModRules {
	public static final GameRule<Boolean> THIRST = rule("thirst");
	public static final GameRule<Boolean> TEMPERATURE_DAMAGE = rule("temperature_damage");
	public static final GameRule<Boolean> THERMALS = rule("thermals");
	public static final GameRule<Boolean> SEASONS = rule("seasons");
	/** In in-game days. */
	public static final GameRule<Integer> SEASON_LENGTH = GameRuleBuilder.forInteger(8).range(1, 1000).category(GameRuleCategory.PLAYER)
			.buildAndRegister(Isotherm.id("season_length"));
	/** Ice and snow thaw, sand turns to glass. */
	public static final GameRule<Boolean> MELTING = rule("melting");
	/** In the order used by the network protocol. */
	public static final List<GameRule<Boolean>> ALL = List.of(THIRST, TEMPERATURE_DAMAGE, THERMALS, SEASONS, MELTING);

	private static GameRule<Boolean> rule(String name) {
		return GameRuleBuilder.forBoolean(true).category(GameRuleCategory.PLAYER).buildAndRegister(Isotherm.id(name));
	}

	public static boolean on(ServerLevel level, GameRule<Boolean> rule) {
		return level.getGameRules().get(rule);
	}

	static void init() {
	}
}
