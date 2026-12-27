package dev.hotcoldwhat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hotcoldwhat.Balance;
import dev.hotcoldwhat.player.ClientStatus;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PlayerMixin {
	/** The parched cannot sprint. The client decides about sprinting, as it does for hunger. */
	@ModifyReturnValue(method = "hasEnoughFoodToDoExhaustiveManoeuvres", at = @At("RETURN"))
	private boolean hotcoldwhat$enoughWater(boolean enough) {
		Player self = (Player) (Object) this;
		if (enough && self.level().isClientSide() && self.isLocalPlayer() && !self.getAbilities().mayfly && ClientStatus.rule(0)) {
			return ClientStatus.thirst > Balance.get().thirst.noSprintAt();
		}

		return enough;
	}
}
