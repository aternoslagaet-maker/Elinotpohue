package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.example.ronin.serverpackcache.ItemSpoof;
import org.example.ronin.serverpackcache.ModConfig;
import org.example.ronin.serverpackcache.SkinChanger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Local skin changer UI: pick a player from the world, choose a PNG skin file
 * and it replaces that player's skin for this client only (UUID-keyed). Shows
 * an isometric preview of the currently assigned skin. Also hosts the local
 * item-component spoof controls (remember a sample item, toggle re-apply).
 */
public class SkinChangerScreen extends Screen {
	private static final int LIST_Y = 126;
	private static final int ROW_HEIGHT = 22;

	private final Screen parent;
	private final List<AbstractClientPlayerEntity> players = new ArrayList<>();
	private int selected = -1;
	private int scrollOffset = 0;
	private PlayerSkinType pickedModel = null;
	private String statusMessage = null;
	private TextFieldWidget pngField;

	public SkinChangerScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Скины (локально)"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		players.clear();

		MinecraftClient mc = MinecraftClient.getInstance();

		if (mc != null && mc.world != null) {
			for (var player : mc.world.getPlayers()) {
				if (player instanceof AbstractClientPlayerEntity clientPlayer) {
					players.add(clientPlayer);
				}
			}
		}

		addDrawableChild(new SodiumButton(20, 34, 150, 20, Text.literal("Заменить скин (PNG)"), button -> pickPng()));
		addDrawableChild(new SodiumButton(176, 34, 110, 20, modelLabel(), button -> {
			if (pickedModel == null) {
				pickedModel = PlayerSkinType.SLIM;
			} else if (pickedModel == PlayerSkinType.SLIM) {
				pickedModel = PlayerSkinType.WIDE;
			} else {
				pickedModel = null;
			}

			button.setMessage(modelLabel());
		}));
		addDrawableChild(new SodiumButton(292, 34, 110, 20, Text.literal("Сбросить"), button -> {
			if (selected >= 0 && selected < players.size()) {
				UUID uuid = players.get(selected).getUuid();
				SkinChanger.clearSkin(uuid);
				statusMessage = "Скин сброшен: " + players.get(selected).getGameProfile().name();
			}
		}));
		addDrawableChild(new SodiumButton(width - 90, 34, 70, 20, Text.literal("Готово"), button -> close()));

		addDrawableChild(pngField = new TextFieldWidget(textRenderer, 20, 58, 140, 18, Text.literal("имя файла png")));
		pngField.setMaxLength(128);

		addDrawableChild(new SodiumButton(166, 58, 175, 20, Text.literal("Запомнить предмет (в руке)"), button -> ItemSpoof.capture(client)));
		addDrawableChild(new SodiumButton(347, 58, 175, 20, Text.literal("Заменить предмет (в руке)"), button -> {
			if (!ItemSpoof.applyToHeld(client)) {
				statusMessage = "Сначала запомни предмет с нужными компонентами.";
			}
		}));
		addDrawableChild(new SodiumButton(528, 58, 130, 20, Text.literal("Сбросить предмет"), button -> {
			ItemSpoof.clear();
			statusMessage = "Спуфф предмета сброшен.";
		}));
		addDrawableChild(new SodiumButton(20, 84, 150, 20, spoofLabel(), button -> {
			ModConfig config = ModConfig.get();
			config.itemSpoof = !config.itemSpoof;
			config.save();
			button.setMessage(spoofLabel());

			if (config.itemSpoof && !ItemSpoof.hasSample()) {
				statusMessage = "Сначала запомни предмет с нужными компонентами.";
			}
		}));
	}

	private Text modelLabel() {
		String name = pickedModel == PlayerSkinType.SLIM ? "slim" : pickedModel == PlayerSkinType.WIDE ? "wide" : "как в игре";

		return Text.literal("Модель: " + name);
	}

	private Text spoofLabel() {
		return Text.literal("Спуфф предмета: " + (ModConfig.get().itemSpoof ? "вкл" : "выкл"));
	}

	private Path pngFolder() {
		return SkinChanger.skinsDir();
	}

	private Path pngTarget() {
		String name = pngField != null ? pngField.getText().trim() : "";

		if (name.isEmpty()) {
			return null;
		}

		name = name.replace('\\', '/');

		int slash = name.lastIndexOf('/');
		String base = slash >= 0 ? name.substring(slash + 1) : name;

		if (base.contains("..") || base.isBlank()) {
			return null;
		}

		if (!base.toLowerCase(Locale.ROOT).endsWith(".png")) {
			base = base + ".png";
		}

		return pngFolder().resolve(base);
	}

	private void pickPng() {
		if (selected < 0 || selected >= players.size()) {
			statusMessage = "Сначала выбери игрока из списка.";
			return;
		}

		Path target = pngTarget();

		if (target == null) {
			statusMessage = "Впиши имя файла в поле слева (папка .minecraft/config/elinotpohue/skins/).";
			return;
		}

		if (!Files.isRegularFile(target)) {
			statusMessage = "Файл не найден: " + target.getFileName();
			return;
		}

		UUID uuid = players.get(selected).getUuid();
		String name = players.get(selected).getGameProfile().name();

		try {
			byte[] bytes = Files.readAllBytes(target);
			SkinChanger.setSkin(uuid, bytes, pickedModel);
			statusMessage = "Скин заменён (локально): " + name;
		} catch (Exception e) {
			statusMessage = "Ошибка PNG: " + e;
		}
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		UiHelper.drawSodiumBackground(context, width, height);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, UiHelper.SODIUM_ACCENT);
		context.drawTextWithShadow(textRenderer,
			"Скин только для тебя (по UUID). PNG кладём в .minecraft/config/elinotpohue/skins/ и пишем имя файла в поле.",
			180, 90, UiHelper.SODIUM_DIM);

		String bound = ItemSpoof.boundItem(client);

		if (bound != null) {
			int boundCount = ItemSpoof.targetCount();
			context.drawTextWithShadow(textRenderer,
				"Привязка скина: " + bound + " (закреплено: " + boundCount
					+ (ModConfig.get().itemSpoof ? ", авто вкл)" : ", авто выкл)"),
				20, 108, UiHelper.SODIUM_TEXT);
		}

		List<AbstractClientPlayerEntity> visible = players;

		if (players.isEmpty()) {
			context.drawTextWithShadow(textRenderer, "На этом сервере нет других игроков.", 20, LIST_Y + 6, UiHelper.SODIUM_DIM);
		}

		int y = LIST_Y;
		int index = 0;

		for (AbstractClientPlayerEntity player : new ArrayList<>(visible)) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			boolean hovered = UiHelper.inRect(mouseX, mouseY, 20, y, width - 260, ROW_HEIGHT - 2);
			boolean isSelected = index == selected;
			context.fill(20, y, width - 240, y + ROW_HEIGHT - 2,
				isSelected ? 0xFF3A5A3A : hovered ? UiHelper.SODIUM_ROW_HOVER : UiHelper.SODIUM_ROW);
			String label = player.getGameProfile().name() + "  (" + player.getUuid() + ")";

			if (SkinChanger.has(player.getUuid())) {
				label += "  ✓ заменён";
			}

			context.drawTextWithShadow(textRenderer, label, 28, y + 5, UiHelper.SODIUM_TEXT);
			y += ROW_HEIGHT;
			index++;
		}

		if (statusMessage != null) {
			context.drawTextWithShadow(textRenderer, statusMessage, 20, height - 24, 0xFF80FF80);
		}

		super.render(context, mouseX, mouseY, delta);
		renderPreview(context);
	}

	private void renderPreview(DrawContext context) {
		if (selected < 0 || selected >= players.size()) {
			return;
		}

		UUID uuid = players.get(selected).getUuid();
		Identifier texture = null;
		int texW = 64;
		int texH = 64;

		if (SkinChanger.has(uuid)) {
			var skin = players.get(selected).getSkin();

			if (skin != null && skin.body() != null) {
				texture = skin.body().texturePath();
			}
		}

		if (texture == null) {
			return;
		}

		context.fill(width - 220, 66, width - 20, Math.min(height - 40, 66 + 210), 0xAA101018);
		IsoSkinPreview.renderPlayer(context, texture, width - 120, 76, 3.6F);
		context.drawTextWithShadow(textRenderer, "Превью", width - 120 - textRenderer.getWidth("Превью") / 2, 66 + 196, UiHelper.SODIUM_DIM);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		double mouseX = click.x();
		double mouseY = click.y();
		int y = LIST_Y;
		int index = 0;

		for (AbstractClientPlayerEntity player : new ArrayList<>(players)) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			if (UiHelper.inRect(mouseX, mouseY, 20, y, width - 260, ROW_HEIGHT - 2)) {
				selected = index;
				return true;
			}

			y += ROW_HEIGHT;
			index++;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int max = Math.max(0, players.size() - 8);
		scrollOffset = Math.max(0, Math.min(max, scrollOffset - (int) Math.signum(vertical)));
		return true;
	}

	@Override
	public void close() {
		if (client != null) {
			client.setScreen(parent);
		}
	}
}
