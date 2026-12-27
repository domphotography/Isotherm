package dev.hotcoldwhat;

import java.util.List;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** The three switches of the settings menu. As game rules they are saved per world and also work through /gamerule. */
public final class ModRules {
	public static final GameRule<Boolean> THIRST = rule("thirst");
	public static final GameRule<Boolean> TEMPERATURE_DAMAGE = rule("temperature_damage");
	public static final GameRule<Boolean> THERMALS = rule("thermals");
	/** In the order used by the network protocol. */
	public static final List<GameRule<Boolean>> ALL = List.of(THIRST, TEMPERATURE_DAMAGE, THERMALS);

	private static GameRule<Boolean> rule(String name) {
		return GameRuleBuilder.forBoolean(true).category(GameRuleCategory.PLAYER).buildAndRegister(HotColdWhat.id(name));
	}

	public static boolean on(ServerLevel level, GameRule<Boolean> rule) {
		return level.getGameRules().get(rule);
	}

	static void init() {
	}
}
