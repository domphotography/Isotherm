package dev.isotherm.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.isotherm.mob.MobClimate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Mobs walk around floors that are too hot, as they do around cactus. If they must, they can still cross. */
@Mixin(WalkNodeEvaluator.class)
abstract class WalkNodeEvaluatorMixin {
	@ModifyReturnValue(method = "getPathTypeOfMob", at = @At("RETURN"))
	private PathType isotherm$hotFloor(PathType type, PathfindingContext context, int x, int y, int z, Mob mob) {
		return type.getMalus() == 0 && MobClimate.isHotFloor(mob, new BlockPos(x, y - 1, z)) ? PathType.DAMAGING_IN_NEIGHBOR : type;
	}

	/** Used when choosing where to go. */
	@ModifyReturnValue(method = "getPathTypeStatic(Lnet/minecraft/world/entity/Mob;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/pathfinder/PathType;", at = @At("RETURN"))
	private static PathType isotherm$hotTarget(PathType type, @Local(argsOnly = true) Mob mob, @Local(argsOnly = true) BlockPos pos) {
		return type.getMalus() == 0 && MobClimate.isHotFloor(mob, pos.below()) ? PathType.DAMAGING_IN_NEIGHBOR : type;
	}
}
