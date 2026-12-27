package dev.isotherm.block;

import dev.isotherm.Isotherm;
import dev.isotherm.item.LinenArmor;
import java.util.Set;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

public final class ModContent {
	public static final ThermometerBlock MERCURY_THERMOMETER = thermometer("mercury_thermometer");
	public static final ThermometerBlock DIGITAL_THERMOMETER = thermometer("digital_thermometer");
	public static final Item MERCURY_THERMOMETER_ITEM = blockItem("mercury_thermometer", MERCURY_THERMOMETER);
	public static final Item DIGITAL_THERMOMETER_ITEM = blockItem("digital_thermometer", DIGITAL_THERMOMETER);
	public static final Item INFRARED_THERMOMETER = item("infrared_thermometer", Item::new, new Item.Properties().stacksTo(1));
	public static final Item LINEN_CLOTH = item("linen_cloth", Item::new, new Item.Properties());
	public static final Item LINEN_HAT = linen("linen_hat", ArmorType.HELMET);
	public static final Item LINEN_SHIRT = linen("linen_shirt", ArmorType.CHESTPLATE);
	public static final Item LINEN_TROUSERS = linen("linen_trousers", ArmorType.LEGGINGS);
	public static final Item LINEN_SANDALS = linen("linen_sandals", ArmorType.BOOTS);
	public static final BlockEntityType<ThermometerBlockEntity> THERMOMETER = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, Isotherm.id("thermometer"),
			new BlockEntityType<>(ThermometerBlockEntity::new, Set.of(MERCURY_THERMOMETER, DIGITAL_THERMOMETER))
	);

	private ModContent() {
	}

	private static ThermometerBlock thermometer(String name) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Isotherm.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, new ThermometerBlock(
				BlockBehaviour.Properties.of().noCollision().noOcclusion().strength(0.3F).pushReaction(PushReaction.POPPED).setId(key)));
	}

	private static Item linen(String name, ArmorType type) {
		return item(name, Item::new, new Item.Properties().humanoidArmor(LinenArmor.MATERIAL, type));
	}

	private static Item blockItem(String name, Block block) {
		return item(name, p -> new BlockItem(block, p), new Item.Properties().useBlockDescriptionPrefix());
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Isotherm.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> output.accept(LINEN_CLOTH));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> {
			output.accept(LINEN_HAT);
			output.accept(LINEN_SHIRT);
			output.accept(LINEN_TROUSERS);
			output.accept(LINEN_SANDALS);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(MERCURY_THERMOMETER_ITEM);
			output.accept(DIGITAL_THERMOMETER_ITEM);
			output.accept(INFRARED_THERMOMETER);
		});
	}
}
