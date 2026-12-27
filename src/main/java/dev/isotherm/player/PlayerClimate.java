package dev.isotherm.player;

import com.mojang.serialization.Codec;
import dev.isotherm.Balance;
import dev.isotherm.Isotherm;
import dev.isotherm.ModRules;
import dev.isotherm.net.ModNetworking;
import dev.isotherm.net.Payloads;
import dev.isotherm.world.Seasons;
import dev.isotherm.world.WorldHeat;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What the climate does to one player. Lives on the server; the client is told the result. */
public final class PlayerClimate {
	public static final ResourceKey<DamageType> HOT_BLOCK = ResourceKey.create(Registries.DAMAGE_TYPE, Isotherm.id("hot_block"));
	public static final ResourceKey<DamageType> DEHYDRATION = ResourceKey.create(Registries.DAMAGE_TYPE, Isotherm.id("dehydration"));
	public static final int MAX_THIRST = 20;
	private static final int SAMPLE_INTERVAL = 4;
	/** In chunk sections. */
	private static final int GLOW_RANGE = 5;
	private static final int MAX_GLOW_UPDATES = 32;

	/** Not copied on death, so everyone respawns refreshed. */
	private static final AttachmentType<Float> THIRST = AttachmentRegistry.create(
			Isotherm.id("thirst"), b -> b.initializer(() -> (float) MAX_THIRST).persistent(Codec.FLOAT));
	private static final AttachmentType<PlayerClimate> STATE = AttachmentRegistry.create(Isotherm.id("climate"), b -> b.initializer(PlayerClimate::new));

	public int overlayRadius;
	private float airTemperature = 20;
	private float felt = 20;
	private float updraft;
	private float frostCarry;
	private boolean freezing;
	/** What this client has been told about glowing blocks, by section. */
	private final Long2ObjectOpenHashMap<WorldHeat.Glow> glowSent = new Long2ObjectOpenHashMap<>();
	private @Nullable ServerLevel glowLevel;

	public static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> level.players().forEach(p -> of(p).tick(p, level)));
		UseItemCallback.EVENT.register((player, level, hand) -> drinkFromWorld(player, level, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS);
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> drinkFromWorld(player, level, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS);
	}

	public static PlayerClimate of(ServerPlayer player) {
		return player.getAttachedOrCreate(STATE);
	}

	/** Temperature of the air around the player. */
	public float airTemperature() {
		return this.airTemperature;
	}

	/** The same after clothing, wind and wetness. */
	public float felt() {
		return this.felt;
	}

	/** True while the climate is cold enough to freeze the player; vanilla thawing is suspended then. */
	public boolean isFreezing() {
		return this.freezing;
	}

	public static float thirst(ServerPlayer player) {
		return player.getAttachedOrCreate(THIRST);
	}

	public static void setThirst(ServerPlayer player, float value) {
		player.setAttached(THIRST, Math.clamp(value, 0, MAX_THIRST));
	}

	/** So dry that it weakens. */
	public static boolean isParched(ServerPlayer player) {
		return ModRules.on(player.level(), ModRules.THIRST) && thirst(player) <= Balance.get().thirst.weakAt();
	}

	private void tick(ServerPlayer player, ServerLevel level) {
		int time = player.tickCount;
		if (time % SAMPLE_INTERVAL == 0) {
			this.sample(player, level);
			this.sendStatus(player);
			ModNetworking.sendInfrared(player);
		}

		if (time % 10 == 5) {
			this.sendGlow(player, level);
		}

		if (this.overlayRadius > 0 && time % 10 == 0) {
			ModNetworking.sendOverlay(player, this.overlayRadius);
		}

		if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
			this.freezing = false;
			return;
		}

		boolean damage = ModRules.on(level, ModRules.TEMPERATURE_DAMAGE);
		this.freeze(player, level, damage);
		if (damage && time % Balance.get().burn.ticksBetween() == 0) {
			this.burn(player, level);
		}

		if (ModRules.on(level, ModRules.THIRST)) {
			this.dry(player, level);
		}
	}

	private void sample(ServerPlayer player, ServerLevel level) {
		Balance balance = Balance.get();
		WorldHeat heat = WorldHeat.of(level);
		BlockPos feet = player.blockPosition();
		BlockPos head = BlockPos.containing(player.getEyePosition());
		this.airTemperature = (heat.temperature(feet) + heat.temperature(head)) / 2;

		float t = this.airTemperature;
		if (player.isInWaterOrRain()) {
			t -= balance.cold.wetPenalty();
		}

		if (t < 15) {
			if (level.canSeeSky(head)) {
				t -= balance.cold.windPenalty();
			}

			// Clothes keep the cold out but never make anyone hot.
			t = Math.max(t, Math.min(15, t + worn(player, balance.cold.insulation())));
		} else if (t > balance.thirst.comfortableUpTo()) {
			t = Math.max(balance.thirst.comfortableUpTo(), t - worn(player, balance.thirst.heatRelief()));
		}

		this.felt = t;

		// Look a little ahead: the client applies this a few ticks from now, and gliders are fast.
		this.updraft = 0;
		if (player.isFallFlying() && ModRules.on(level, ModRules.THERMALS)) {
			BlockPos p = BlockPos.containing(player.position().add(player.getKnownMovement().scale(3)));
			float deviation = (heat.deviation(p) + heat.deviation(p.below()) + heat.deviation(p.below(2))) / 3;
			this.updraft = balance.thermals.updraft(deviation);
		}
	}

	/** Adds up what each worn piece contributes. */
	private static float worn(ServerPlayer player, Map<String, Float> values) {
		float sum = 0;
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack stack = player.getItemBySlot(slot);
			if (!stack.isEmpty()) {
				sum += Balance.lookup(values, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), 0);
			}
		}

		return sum;
	}

	/** Feeds the same frost counter as powder snow, so the frosty screen, slowness and damage are the vanilla ones. */
	private void freeze(ServerPlayer player, ServerLevel level, boolean enabled) {
		float rate = enabled ? Balance.get().cold.freezeRate(this.felt) : 0;
		this.freezing = rate > 0;
		if (!this.freezing) {
			this.frostCarry = 0;
			return;
		}

		int full = player.getTicksRequiredToFreeze();
		this.frostCarry += rate;
		int whole = (int) this.frostCarry;
		this.frostCarry -= whole;
		if (player.getTicksFrozen() < full) {
			player.setTicksFrozen(Math.min(full, player.getTicksFrozen() + whole));
		}

		// Vanilla damages the frozen except in leather, which is only proof against powder snow, not against any climate.
		if (player.isFullyFrozen() && !player.canFreeze() && player.tickCount % 40 == 0) {
			player.hurtServer(level, level.damageSources().freeze(), 1);
		}
	}

	private void burn(ServerPlayer player, ServerLevel level) {
		if (!player.onGround()) {
			return;
		}

		BlockPos pos = player.getOnPos();
		Balance.Burn burn = Balance.get().burn;
		ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
		float protection = boots.isEmpty() ? 0 : Balance.lookup(burn.boots(), BuiltInRegistries.ITEM.getKey(boots.getItem()).toString(), 0);
		float amount = burnDamage(level, pos, protection);
		if (amount > 0) {
			player.hurtServer(level, level.damageSources().source(HOT_BLOCK), amount);
		}
	}

	/** Damage from standing on a block right now; 0 if it is cool enough. */
	public static float burnDamage(ServerLevel level, BlockPos floor, float protection) {
		BlockState state = level.getBlockState(floor);
		// These two have their own vanilla damage.
		if (state.isAir() || state.is(Blocks.MAGMA_BLOCK) || state.getBlock() instanceof CampfireBlock) {
			return 0;
		}

		WorldHeat heat = WorldHeat.of(level);
		return Balance.get().burn.damage(heat.temperature(floor), heat.conductivity(state), protection);
	}

	private void dry(ServerPlayer player, ServerLevel level) {
		Balance.Thirst rules = Balance.get().thirst;
		if (level.getDifficulty() == Difficulty.PEACEFUL) {
			setThirst(player, thirst(player) + 0.02F);
			return;
		}

		float thirst = Math.max(0, thirst(player) - rules.drain(this.felt, player.isSprinting()));
		setThirst(player, thirst);
		if (thirst <= rules.weakAt() && player.tickCount % 20 == 0) {
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 0, true, false, true));
			player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 60, 0, true, false, true));
		}

		if (thirst <= 0 && player.tickCount % (rules.damageEverySeconds() * 20) == 0) {
			if (player.getHealth() > 1 || level.getDifficulty() == Difficulty.HARD) {
				player.hurtServer(level, level.damageSources().source(DEHYDRATION), 1);
			}
		}
	}

	/** Called when a player has finished eating or drinking something. */
	public static void consumed(ServerPlayer player, ItemStack stack) {
		float amount = Balance.lookup(Balance.get().thirst.drinks(), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), 0);
		if (amount > 0) {
			setThirst(player, thirst(player) + amount);
		}
	}

	/** Sneaking and using an empty hand on water drinks from it. */
	private static boolean drinkFromWorld(Player player, Level level, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || player.isSpectator()) {
			return false;
		}

		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
		if (hit.getType() != HitResult.Type.BLOCK) {
			return false;
		}

		BlockState state = level.getBlockState(hit.getBlockPos());
		if (!state.is(Blocks.WATER_CAULDRON) && !state.getFluidState().is(FluidTags.WATER)) {
			return false;
		}

		if (player instanceof ServerPlayer server) {
			if (!ModRules.on(server.level(), ModRules.THIRST) || thirst(server) >= MAX_THIRST) {
				return false;
			}

			setThirst(server, thirst(server) + Balance.get().thirst.waterBlockDrink());
			level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.5F, 1);
		}

		return true;
	}

	private void sendGlow(ServerPlayer player, ServerLevel level) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Glow.TYPE)) {
			return;
		}

		if (this.glowLevel != level) {
			// The client forgets everything when it changes levels.
			this.glowSent.clear();
			this.glowLevel = level;
		}

		Long2ObjectMap<WorldHeat.Glow> glow = WorldHeat.of(level).glow();
		SectionPos here = SectionPos.of(player);
		this.glowSent.keySet().removeIf((long section) -> {
			boolean gone = !glow.containsKey(section) || !inGlowRange(here, section);
			if (gone) {
				ServerPlayNetworking.send(player, new Payloads.Glow(section, new short[0], new byte[0]));
			}

			return gone;
		});
		int budget = MAX_GLOW_UPDATES;
		for (Long2ObjectMap.Entry<WorldHeat.Glow> e : glow.long2ObjectEntrySet()) {
			if (this.glowSent.get(e.getLongKey()) != e.getValue() && inGlowRange(here, e.getLongKey())) {
				this.glowSent.put(e.getLongKey(), e.getValue());
				ServerPlayNetworking.send(player, new Payloads.Glow(e.getLongKey(), e.getValue().blocks(), e.getValue().brightness()));
				if (--budget == 0) {
					return;
				}
			}
		}
	}

	private static boolean inGlowRange(SectionPos here, long section) {
		return Math.abs(SectionPos.x(section) - here.x()) <= GLOW_RANGE && Math.abs(SectionPos.y(section) - here.y()) <= GLOW_RANGE
				&& Math.abs(SectionPos.z(section) - here.z()) <= GLOW_RANGE;
	}

	public void sendStatus(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Status.TYPE)) {
			return;
		}

		boolean maySprint = !ModRules.on(player.level(), ModRules.THIRST) || Math.ceil(thirst(player)) > Balance.get().thirst.noSprintAt();
		int rules = 0;
		for (int i = 0; i < ModRules.ALL.size(); i++) {
			if (ModRules.on(player.level(), ModRules.ALL.get(i))) {
				rules |= 1 << i;
			}
		}

		ServerPlayNetworking.send(player, new Payloads.Status((int) Math.ceil(thirst(player)), maySprint, this.updraft,
				Balance.get().thermals.grip(), rules, Seasons.length(player.level().getServer()),
				Seasons.year(player.level().getServer()), ModNetworking.mayChangeRules(player)));
	}
}
