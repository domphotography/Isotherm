package dev.isotherm.item;

import dev.isotherm.Isotherm;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;

/** Light clothing for hot places. What it does against heat is in the balance file ("heatRelief" and "boots"). */
public final class LinenArmor {
	public static final ArmorMaterial MATERIAL = new ArmorMaterial(
			6, Map.of(ArmorType.HELMET, 1, ArmorType.CHESTPLATE, 2, ArmorType.LEGGINGS, 1, ArmorType.BOOTS, 1), 15, SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0,
			TagKey.create(Registries.ITEM, Isotherm.id("repairs_linen_armor")), ResourceKey.create(EquipmentAssets.ROOT_ID, Isotherm.id("linen"))
	);

	private LinenArmor() {
	}
}
