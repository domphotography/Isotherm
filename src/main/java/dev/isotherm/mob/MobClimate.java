package dev.isotherm.mob;

import dev.isotherm.Balance;
import dev.isotherm.ModRules;
import dev.isotherm.mixin.MobAccessor;
import dev.isotherm.player.PlayerClimate;
import dev.isotherm.world.WorldHeat;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.golem.SnowGolem;

/** What heat does to mobs. Cold never harms them, or the snowy biomes would soon be empty. */
public final class MobClimate {
	private static final int INTERVAL = 10;

	private MobClimate() {
	}

	public static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof PathfinderMob mob && Balance.get().mobs.enabled()) {
				GoalSelector goals = ((MobAccessor) mob).isotherm$goals();
				if (canBeBurnt(mob)) {
					goals.addGoal(1, new LeaveHotBlockGoal(mob));
				}

				if (mob instanceof Animal) {
					goals.addGoal(4, new SeekComfortGoal(mob));
				}
			}
		});
	}

	static String id(Entity entity) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
	}

	private static boolean canBeBurnt(LivingEntity entity) {
		return !entity.fireImmune() && Balance.get().mobs.unburnt().stream().noneMatch(p -> Balance.matches(p, id(entity)));
	}

	/**
	 * Called every tick for every living thing on the server that is not a player.
	 *
	 * @param hotChecks how many checks in a row have found it on a hot floor
	 * @return the new count
	 */
	public static int tick(LivingEntity entity, ServerLevel level, int hotChecks) {
		if ((entity.tickCount + entity.getId()) % INTERVAL != 0 || !Balance.get().mobs.enabled() || !ModRules.on(level, ModRules.TEMPERATURE_DAMAGE)) {
			return hotChecks;
		}

		WorldHeat heat = WorldHeat.of(level);
		boolean hot = false;
		if (entity.onGround()) {
			BlockPos floor = entity.getOnPos();
			// Cheap test first: hardly any mob stands on a heated block.
			if (heat.deviation(floor) > 10 && canBeBurnt(entity)) {
				float damage = burn(level, floor, 0);
				hot = damage > 0;
				// Brushing past does no harm: mobs graze the edges of blocks all the time and never heal.
				if (hot && hotChecks > 0) {
					entity.hurtServer(level, level.damageSources().source(PlayerClimate.HOT_BLOCK), damage * Balance.get().mobs.burnFactor());
				}
			}
		}

		if (entity instanceof SnowGolem && entity.tickCount % (INTERVAL * 2) < INTERVAL
				// At the head: it stands in snow of its own making.
				&& heat.temperature(BlockPos.containing(entity.getEyePosition())) > Balance.get().mobs.snowGolemMeltsAt()) {
			entity.hurtServer(level, level.damageSources().onFire(), 1);
		}

		return hot ? hotChecks + 1 : 0;
	}

	/** Whether a floor would hurt this mob. Called often by the pathfinder, so the cheap test comes first. */
	public static boolean isHotFloor(Mob mob, BlockPos floor) {
		return mob.level() instanceof ServerLevel level && WorldHeat.of(level).deviation(floor) > 10 && Balance.get().mobs.enabled()
				&& ModRules.on(level, ModRules.TEMPERATURE_DAMAGE) && burn(level, floor, 0) > 0 && canBeBurnt(mob);
	}

	static float burn(ServerLevel level, BlockPos floor, float protection) {
		return PlayerClimate.burnDamage(level, floor, protection);
	}
}
