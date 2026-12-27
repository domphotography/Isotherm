package dev.isotherm.mob;

import dev.isotherm.Balance;
import dev.isotherm.world.WorldHeat;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Animals that are too cold wander towards warmth, and those that are too hot towards somewhere cooler. */
class SeekComfortGoal extends Goal {
	private static final int TRIES = 12;
	private final PathfinderMob mob;
	private final float[] comfort;
	private @Nullable Vec3 target;

	SeekComfortGoal(PathfinderMob mob) {
		this.mob = mob;
		this.comfort = Balance.get().mobs.comfortOf(MobClimate.id(mob));
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	/** Degrees outside the range the animal likes. */
	private float discomfort(float temperature) {
		return Math.max(0, Math.max(this.comfort[0] - temperature, temperature - this.comfort[1]));
	}

	@Override
	public boolean canUse() {
		if (this.mob.getRandom().nextInt(reducedTickDelay(Balance.get().mobs.ticksBetweenLooks())) != 0 || !(this.mob.level() instanceof ServerLevel level)
				|| this.mob.isLeashed() || this.mob.isPassenger() || this.mob.isVehicle() || this.mob.isInWater()
				|| this.mob instanceof TamableAnimal pet && pet.isOrderedToSit()) {
			return false;
		}

		WorldHeat heat = WorldHeat.of(level);
		float here = this.discomfort(heat.temperature(this.mob.blockPosition()));
		// Only a clear improvement is worth the walk; otherwise herds would never rest in a cold biome.
		float best = here - Balance.get().mobs.worthMovingFor();
		this.target = null;
		for (int i = 0; i < TRIES && best > 0; i++) {
			Vec3 p = LandRandomPos.getPos(this.mob, 10, 4);
			if (p != null) {
				BlockPos pos = BlockPos.containing(p);
				float there = this.discomfort(heat.temperature(pos));
				if (there < best && MobClimate.burn(level, pos.below(), 0) <= 0) {
					best = there;
					this.target = p;
				}
			}
		}

		return this.target != null;
	}

	@Override
	public void start() {
		this.mob.getNavigation().moveTo(this.target.x, this.target.y, this.target.z, 1);
	}

	@Override
	public boolean canContinueToUse() {
		return !this.mob.getNavigation().isDone();
	}
}
