package dev.hotcoldwhat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.hotcoldwhat.Balance;
import dev.hotcoldwhat.player.ClientStatus;
import dev.hotcoldwhat.player.PlayerClimate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	/** No thawing while the climate itself is freezing. */
	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setTicksFrozen(I)V"))
	private void hotcoldwhat$thaw(LivingEntity self, int ticks, Operation<Void> original) {
		if (!(self instanceof ServerPlayer player && PlayerClimate.of(player).isFreezing())) {
			original.call(self, ticks);
		}
	}

	/** A glider is carried along by rising or sinking air. Players move themselves on their own client. */
	@ModifyReturnValue(method = "updateFallFlyingMovement", at = @At("RETURN"))
	private Vec3 hotcoldwhat$thermal(Vec3 movement) {
		if ((Object) this instanceof Player player && player.level().isClientSide() && player.isLocalPlayer()) {
			float air = ClientStatus.updraft;
			if (air > 0 && movement.y < air || air < 0 && movement.y > air) {
				return movement.add(0, (air - movement.y) * Balance.get().thermals.grip(), 0);
			}
		}

		return movement;
	}

	/** The parched do not heal by themselves, or a full stomach would cancel out dehydration. */
	@ModifyReturnValue(method = "canHealNaturally", at = @At("RETURN"))
	private boolean hotcoldwhat$noHealingWhenParched(boolean can) {
		return can && !((Object) this instanceof ServerPlayer player && PlayerClimate.isParched(player));
	}
}
