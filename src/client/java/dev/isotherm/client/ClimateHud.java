package dev.isotherm.client;

import dev.isotherm.Isotherm;
import dev.isotherm.block.ModContent;
import dev.isotherm.net.Payloads;
import dev.isotherm.player.ClientStatus;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** The thirst bar and the display of the infrared thermometer. */
public final class ClimateHud {
	private static final Identifier THIRST = Isotherm.id("thirst_bar");
	private static final Identifier EMPTY = Isotherm.id("hud/thirst_empty");
	private static final Identifier HALF = Isotherm.id("hud/thirst_half");
	private static final Identifier FULL = Isotherm.id("hud/thirst_full");
	private static Payloads.@Nullable Infrared reading;
	private static long readingTime;

	private ClimateHud() {
	}

	static void init() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.FOOD_BAR, THIRST, ClimateHud::thirst);
		HudStatusBarHeightRegistry.addRight(THIRST, player -> thirstVisible() ? 10 : 0);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, Isotherm.id("infrared"), ClimateHud::infraredDisplay);
	}

	static void infrared(Payloads.Infrared r) {
		reading = r;
		readingTime = Util.getMillis();
	}

	/** Latest reading of the infrared thermometer, or null if none is in use. */
	public static Payloads.@Nullable Infrared infraredReading() {
		return Util.getMillis() - readingTime < 1000 ? reading : null;
	}

	private static boolean thirstVisible() {
		Minecraft client = Minecraft.getInstance();
		return client.gameMode != null && client.gameMode.canHurtPlayer() && ClientStatus.rule(0);
	}

	private static void thirst(GuiGraphicsExtractor graphics) {
		if (!thirstVisible()) {
			return;
		}

		int right = graphics.guiWidth() / 2 + 91;
		int y = graphics.guiHeight() - HudStatusBarHeightRegistry.getHeight(THIRST);
		for (int i = 0; i < 10; i++) {
			int x = right - i * 8 - 9;
			graphics.blitSprite(GuiPipeline.TEXTURED, EMPTY, x, y, 9, 9);
			if (i * 2 + 1 < ClientStatus.thirst) {
				graphics.blitSprite(GuiPipeline.TEXTURED, FULL, x, y, 9, 9);
			} else if (i * 2 + 1 == ClientStatus.thirst) {
				graphics.blitSprite(GuiPipeline.TEXTURED, HALF, x, y, 9, 9);
			}
		}
	}

	private static void infraredDisplay(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		Payloads.Infrared r = infraredReading();
		if (r == null || client.player == null || client.level == null || !client.player.isHolding(ModContent.INFRARED_THERMOMETER)) {
			return;
		}

		int x = graphics.guiWidth() / 2 + 10;
		int y = graphics.guiHeight() / 2 + 6;
		if (r.hit()) {
			graphics.text(client.font, ClientSettings.format(r.temperature()), x, y, ClientSettings.color(r.temperature()));
			graphics.text(client.font, client.level.getBlockState(r.pos()).getBlock().getName(), x, y + 10, 0xFFB0B0B0);
		} else {
			graphics.text(client.font, Component.translatable("isotherm.infrared.out_of_range"), x, y, 0xFFB0B0B0);
		}
	}
}
