package dev.isotherm.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.isotherm.mob.MobClimate;
import dev.isotherm.player.ClientStatus;
import dev.isotherm.player.PlayerClimate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	/** No thawing while the climate itself is freezing. */
	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setTicksFrozen(I)V"))
	private void isotherm$thaw(LivingEntity self, int ticks, Operation<Void> original) {
		if (!(self instanceof ServerPlayer player && PlayerClimate.of(player).isFreezing())) {
			original.call(self, ticks);
		}
	}

	@Unique
	private int isotherm$hotChecks;

	@Inject(method = "aiStep", at = @At("TAIL"))
	private void isotherm$mobClimate(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.level() instanceof ServerLevel level && !(self instanceof Player)) {
			this.isotherm$hotChecks = MobClimate.tick(self, level, this.isotherm$hotChecks);
		}
	}

	/** A glider is carried along by rising or sinking air. Players move themselves on their own client. */
	@ModifyReturnValue(method = "updateFallFlyingMovement", at = @At("RETURN"))
	private Vec3 isotherm$thermal(Vec3 movement) {
		if ((Object) this instanceof Player player && player.level().isClientSide() && player.isLocalPlayer()) {
			float air = ClientStatus.updraft;
			if (air > 0 && movement.y < air || air < 0 && movement.y > air) {
				return movement.add(0, (air - movement.y) * ClientStatus.grip, 0);
			}
		}

		return movement;
	}

	/** The parched do not heal by themselves, or a full stomach would cancel out dehydration. */
	@ModifyReturnValue(method = "canHealNaturally", at = @At("RETURN"))
	private boolean isotherm$noHealingWhenParched(boolean can) {
		return can && !((Object) this instanceof ServerPlayer player && PlayerClimate.isParched(player));
	}
}
