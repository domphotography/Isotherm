package dev.hotcoldwhat.world;

import dev.hotcoldwhat.Balance;
import dev.hotcoldwhat.sim.Material;
import dev.hotcoldwhat.sim.MaterialTable;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Works out the thermal properties of block states from the balance file. */
public final class Materials {
	/** @param base what the block is made of, ignoring that it may be a source */
	public record Info(byte index, Material base, float source, boolean coldSource, boolean airlike) {
		public boolean isSource() {
			return !Float.isNaN(this.source);
		}
	}

	private final Balance balance;
	public final MaterialTable table;
	private final Map<BlockState, Info> cache = new IdentityHashMap<>();

	public Materials(Balance balance) {
		this.balance = balance;
		this.table = new MaterialTable(balance.sim);
	}

	/** Server thread only. */
	public Info get(BlockState state) {
		Info info = this.cache.get(state);
		if (info == null) {
			info = this.compute(state);
			this.cache.put(state, info);
		}

		return info;
	}

	private Info compute(BlockState state) {
		if (state.isAir()) {
			return new Info((byte) 0, Material.air(), Float.NaN, false, true);
		}

		String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
		boolean airlike = isAirlike(state);
		Material base = airlike ? Material.air() : this.base(state, id);
		for (Balance.SourceRule rule : this.balance.sources) {
			boolean lit = !rule.lit() || state.getOptionalValue(BlockStateProperties.LIT).orElse(false);
			if (lit && matchesAny(rule.blocks(), state, id)) {
				// The table does not hold cold sources' temperature: it depends on the climate and is set per cell.
				Material source = Material.source("source", rule.temperature(), rule.power());
				return new Info(this.table.intern(source), airlike ? this.base(state, id) : base, rule.temperature(), rule.cold(), false);
			}
		}

		return new Info(this.table.intern(base), base, Float.NaN, false, airlike);
	}

	private Material base(BlockState state, String id) {
		if (state.getFluidState().is(FluidTags.WATER) && (state.getBlock() instanceof LiquidBlock || isAirlikeShape(state))) {
			return Material.solid("water", this.balance.water.conductivity(), this.balance.water.capacity());
		}

		for (Balance.MaterialRule rule : this.balance.materials) {
			if (matchesAny(rule.blocks(), state, id)) {
				return Material.solid("solid", rule.conductivity(), rule.capacity());
			}
		}

		return Material.solid("solid", 0.016F, 2.6F);
	}

	private static boolean matchesAny(List<String> patterns, BlockState state, String id) {
		for (String pattern : patterns) {
			if (pattern.startsWith("#")) {
				if (state.is(TagKey.create(Registries.BLOCK, Identifier.parse(pattern.substring(1))))) {
					return true;
				}
			} else if (Balance.matches(pattern, id)) {
				return true;
			}
		}

		return false;
	}

	/** Air passes through open doors, fences, torches, plants and the like, but not through closed doors or glass panes. */
	private static boolean isAirlike(BlockState state) {
		return state.getFluidState().isEmpty() && isAirlikeShape(state);
	}

	private static boolean isAirlikeShape(BlockState state) {
		if (state.hasProperty(BlockStateProperties.OPEN)) {
			return state.getValue(BlockStateProperties.OPEN);
		}

		if (state.getBlock() instanceof IronBarsBlock) {
			return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("bars");
		}

		VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		double volume = 0;
		for (AABB box : shape.toAabbs()) {
			volume += box.getXsize() * box.getYsize() * box.getZsize();
		}

		return volume < 0.3;
	}
}
