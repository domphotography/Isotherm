package dev.hotcoldwhat.client;

import dev.hotcoldwhat.net.Payloads;
import dev.hotcoldwhat.player.ClientStatus;
import java.util.List;
import java.util.TreeSet;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public class SettingsScreen extends Screen {
	private static final int WIDTH = 150;
	private static final String[] RULES = {"thirst", "damage", "thermals", "seasons"};
	private static final int SEASONS_RULE = 3;
	private final @Nullable Screen parent;
	private @Nullable StringWidget season;
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);

	public SettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("hotcoldwhat.settings.title"));
		this.parent = parent;
	}

	private static Component text(String key) {
		return Component.translatable("hotcoldwhat.settings." + key);
	}

	private static Tooltip tip(String key) {
		return Tooltip.create(text(key + ".tooltip"));
	}

	@Override
	protected void init() {
		this.layout.addTitleHeader(this.title, this.font);
		GridLayout grid = new GridLayout().columnSpacing(8).rowSpacing(4);
		GridLayout.RowHelper rows = grid.createRowHelper(2);

		rows.addChild(new StringWidget(text("display"), this.font), 2, grid.newCellSettings().paddingTop(4));
		rows.addChild(CycleButton.onOffBuilder(ClientSettings.overlay).withTooltip(v -> tip("overlay")).create(0, 0, WIDTH, 20, text("overlay"), (b, v) -> {
			ClientSettings.overlay = v;
			ClientSettings.save();
		}));
		rows.addChild(CycleButton.<Integer>builder(r -> Component.translatable("hotcoldwhat.settings.radius.value", r), ClientSettings.overlayRadius)
				.withValues(List.of(2, 3, 4, 5, 6, 8)).withTooltip(v -> tip("radius")).create(0, 0, WIDTH, 20, text("radius"), (b, v) -> {
					ClientSettings.overlayRadius = v;
					ClientSettings.save();
				}));
		rows.addChild(CycleButton.booleanBuilder(Component.literal("°F"), Component.literal("°C"), ClientSettings.fahrenheit)
				.create(0, 0, WIDTH, 20, text("unit"), (b, v) -> {
					ClientSettings.fahrenheit = v;
					ClientSettings.save();
				}), 2);

		rows.addChild(new StringWidget(text("world"), this.font), 2, grid.newCellSettings().paddingTop(12));
		boolean connected = this.minecraft.player != null && ClientPlayNetworking.canSend(Payloads.SetRule.TYPE);
		boolean editable = connected && ClientStatus.mayChangeRules;
		for (int i = 0; i < RULES.length; i++) {
			int rule = i;
			CycleButton<Boolean> button = rows.addChild(CycleButton.onOffBuilder(ClientStatus.rule(rule))
					.withTooltip(v -> editable ? tip(RULES[rule]) : tip("locked"))
					.create(0, 0, WIDTH, 20, text(RULES[rule]), (b, v) -> ClientPlayNetworking.send(new Payloads.SetRule(rule, v))));
			button.active = editable;
		}

		CycleButton<Integer> length = rows.addChild(CycleButton.<Integer>builder(d -> Component.translatable("hotcoldwhat.settings.season_length.value", d), ClientStatus.seasonLength)
				.withValues(lengths()).withTooltip(v -> tip(editable ? "season_length" : "locked"))
				.create(0, 0, WIDTH, 20, text("season_length"), (b, v) -> ClientPlayNetworking.send(new Payloads.SetSeasonLength(v))));
		length.active = editable;
		this.season = rows.addChild(new StringWidget(2 * WIDTH + 8, 9, seasonText(), this.font), 2, grid.newCellSettings().paddingTop(4));

		this.layout.addToContents(grid);
		this.layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(200).build());
		this.layout.visitWidgets(this::addRenderableWidget);
		this.repositionElements();
	}

	/** The usual choices, and whatever /gamerule may have set. */
	private static List<Integer> lengths() {
		TreeSet<Integer> days = new TreeSet<>(List.of(1, 2, 3, 4, 6, 8, 10, 12, 16, 20, 24, 30, 45, 60, 90));
		days.add(ClientStatus.seasonLength);
		return List.copyOf(days);
	}

	private static Component seasonText() {
		if (!ClientStatus.rule(SEASONS_RULE)) {
			return text("season.off");
		}

		int season = Math.clamp((int) ClientStatus.year, 0, 3);
		int day = Math.min(ClientStatus.seasonLength, 1 + (int) ((ClientStatus.year - season) * ClientStatus.seasonLength));
		return Component.translatable("hotcoldwhat.settings.season.now", Component.translatable("hotcoldwhat.season." + season), day, ClientStatus.seasonLength);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.season != null) {
			this.season.setMessage(seasonText());
		}
	}

	@Override
	protected void repositionElements() {
		this.layout.arrangeElements();
	}

	/** The world keeps running, so that a change can be watched. */
	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.parent);
	}
}
