package dev.hotcoldwhat.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hotcoldwhat.HotColdWhat;
import dev.hotcoldwhat.block.ModContent;
import dev.hotcoldwhat.net.Payloads;
import dev.hotcoldwhat.player.ClientStatus;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.WritableRegistry;
import net.minecraft.network.chat.Component;

public class HotColdWhatClient implements ClientModInitializer {
	private static final KeyMapping.Category KEYS = KeyMapping.Category.register(HotColdWhat.id("keys"));
	public static final KeyMapping SETTINGS_KEY = new KeyMapping("key.hotcoldwhat.settings", InputConstants.KEY_H, KEYS);
	public static final KeyMapping OVERLAY_KEY = new KeyMapping("key.hotcoldwhat.overlay", InputConstants.KEY_J, KEYS);

	@Override
	@SuppressWarnings("unchecked")
	public void onInitializeClient() {
		ClientSettings.load();
		KeyMappingHelper.registerKeyMapping(SETTINGS_KEY, KeyMappingContext.IN_GAME);
		KeyMappingHelper.registerKeyMapping(OVERLAY_KEY, KeyMappingContext.IN_GAME);
		BlockEntityRenderers.register(
				(WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, ModContent.THERMOMETER, ThermometerRenderer::new);
		ClimateHud.init();

		ClientPlayNetworking.registerGlobalReceiver(Payloads.Status.TYPE, (status, context) -> {
			ClientStatus.thirst = status.thirst();
			ClientStatus.maySprint = status.maySprint();
			ClientStatus.grip = status.grip();
			ClientStatus.updraft = status.updraft();
			ClientStatus.rules = status.rules();
			ClientStatus.seasonLength = status.seasonLength();
			ClientStatus.year = status.year();
			ClientStatus.mayChangeRules = status.mayChangeRules();
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Infrared.TYPE, (reading, context) -> ClimateHud.infrared(reading));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Overlay.TYPE, (overlay, context) -> TemperatureOverlay.received(overlay));
		GlowRenderer.init();
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
			ClientStatus.reset();
			TemperatureOverlay.reset();
			GlowRenderer.reset();
		});

		ClientTickEvents.END_CLIENT_TICK.register(HotColdWhatClient::tick);
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
				Screens.getWidgets(screen).add(Button.builder(Component.translatable("hotcoldwhat.settings.open"), b -> client.gui.setScreen(new SettingsScreen(screen)))
						.bounds(width - 124, height - 24, 120, 20).build());
			}
		});
	}

	private static void tick(Minecraft client) {
		while (SETTINGS_KEY.consumeClick()) {
			client.gui.setScreen(new SettingsScreen(null));
		}

		while (OVERLAY_KEY.consumeClick()) {
			ClientSettings.overlay = !ClientSettings.overlay;
			ClientSettings.save();
		}

		TemperatureOverlay.tick(client);
	}
}
