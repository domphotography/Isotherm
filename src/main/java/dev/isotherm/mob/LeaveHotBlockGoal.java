package dev.isotherm.mob;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Anything that feels the floor burn runs to the nearest floor that does not. */
class LeaveHotBlockGoal extends Goal {
	private static final int TRIES = 12;
	private static final double SPEED = 1.4;
	private final PathfinderMob mob;
	private @Nullable Vec3 target;

	LeaveHotBlockGoal(PathfinderMob mob) {
		this.mob = mob;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (!this.mob.onGround() || !(this.mob.level() instanceof ServerLevel level) || MobClimate.burn(level, this.mob.getOnPos(), 0) <= 0) {
			return false;
		}

		this.target = null;
		double nearest = Double.MAX_VALUE;
		for (int i = 0; i < TRIES; i++) {
			Vec3 p = LandRandomPos.getPos(this.mob, 6, 3);
			if (p != null && p.distanceToSqr(this.mob.position()) < nearest && MobClimate.burn(level, BlockPos.containing(p).below(), 0) <= 0) {
				this.target = p;
				nearest = p.distanceToSqr(this.mob.position());
			}
		}

		return this.target != null;
	}

	@Override
	public void start() {
		this.mob.getNavigation().moveTo(this.target.x, this.target.y, this.target.z, SPEED);
	}

	@Override
	public boolean canContinueToUse() {
		return !this.mob.getNavigation().isDone();
	}
}
