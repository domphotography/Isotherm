package dev.hotcoldwhat.mixin;

import dev.hotcoldwhat.player.PlayerClimate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class ItemStackMixin {
	/** Runs before the stack shrinks, while it still says what was drunk. */
	@Inject(method = "finishUsingItem", at = @At("HEAD"))
	private void hotcoldwhat$consumed(Level level, LivingEntity entity, CallbackInfoReturnable<ItemStack> cir) {
		if (entity instanceof ServerPlayer player) {
			PlayerClimate.consumed(player, (ItemStack) (Object) this);
		}
	}
}
