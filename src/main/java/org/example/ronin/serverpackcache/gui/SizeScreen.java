package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.example.ronin.serverpackcache.gui.SodiumButton;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.example.ronin.serverpackcache.ItemSignatures;
import org.example.ronin.serverpackcache.ModConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class SizeScreen extends Screen {
	private static final double[] STEPS = {0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 3.0};
	private static final double DRAG_SENSITIVITY = 0.004;

	private final Screen parent;

	private TextFieldWidget itemField;
	private SodiumButton heldItemButton;
	private SodiumButton droppedItemButton;
	private SodiumButton pickButton;
	private SodiumButton dragButton;
	private String pickedFingerprint;
	private String pickedLabel;
	private boolean dragEnabled;
	private boolean dragging;

	public SizeScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Размеры предметов"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int row = 50;
		int y = row;

		y = addCycler(y, "В руке — все предметы", () -> (float) ModConfig.get().heldScaleItems,
			value -> ModConfig.get().heldScaleItems = value);
		y = addCycler(y, "В руке — оружие", () -> (float) ModConfig.get().heldScaleWeapons,
			value -> ModConfig.get().heldScaleWeapons = value);
		y = addCycler(y, "В руке — блоки", () -> (float) ModConfig.get().heldScaleBlocks,
			value -> ModConfig.get().heldScaleBlocks = value);
		y = addCycler(y, "В руке — множитель F5/фрикам", () -> (float) ModConfig.get().heldThirdPersonScale,
			value -> ModConfig.get().heldThirdPersonScale = value);
		y = addCycler(y, "В руке — у других игроков", () -> (float) ModConfig.get().heldOtherScale,
			value -> ModConfig.get().heldOtherScale = value);
		y = addCycler(y, "На земле — блоки", () -> (float) ModConfig.get().droppedScaleBlocks,
			value -> ModConfig.get().droppedScaleBlocks = value);
		y = addCycler(y, "На земле — оружие/инструменты", () -> (float) ModConfig.get().droppedScaleWeapons,
			value -> ModConfig.get().droppedScaleWeapons = value);
		y = addCycler(y, "На земле — прочее", () -> (float) ModConfig.get().droppedScaleItems,
			value -> ModConfig.get().droppedScaleItems = value);

		y += 6;
		pickButton = addDrawableChild(new SodiumButton(20, y, 150, 18, pickLabel(), button -> pickItem(false)));
		addDrawableChild(new SodiumButton(174, y, 150, 18, Text.literal(pickedLabel != null ? pickedLabel : "Взять из ЛЕВОЙ руки"), button -> pickItem(true)));
		addDrawableChild(new SodiumButton(328, y, 60, 18, Text.literal("Сброс"), button -> clearPick()));
		y += 22;

		addDrawableChild(itemField = new TextFieldWidget(textRenderer, 20, y, 170, 18, Text.literal("id предмета")));
		itemField.setMaxLength(128);
		heldItemButton = addDrawableChild(new SodiumButton(196, y, 118, 18, itemLabel(false), button -> cycleItemScale(false)));
		droppedItemButton = addDrawableChild(new SodiumButton(320, y, 118, 18, itemLabel(true), button -> cycleItemScale(true)));
		y += 26;

		dragButton = addDrawableChild(new SodiumButton(20, y, 150, 18, dragLabel(), button -> {
			dragEnabled = !dragEnabled;
			dragButton.setMessage(dragLabel());
		}));
		addDrawableChild(new SodiumButton(174, y, 150, 18, Text.literal("Сбросить смещение"), button -> resetOffset()));
		y += 26;

		addDrawableChild(new SodiumButton(width / 2 - 40, y + 16, 80, 20, Text.literal("Готово"), button -> close()));
	}

	private Text dragLabel() {
		return Text.literal(dragEnabled ? "Перетаскивание: ВКЛ" : "Перетаскивание: выкл");
	}

	private void resetOffset() {
		String key = activeKey();

		if (key != null) {
			ModConfig.get().heldItemOffsets.remove(key);
			ModConfig.get().save();
		}
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		boolean handled = super.mouseClicked(click, doubled);

		if (!handled && dragEnabled && activeKey() != null) {
			dragging = true;
			return true;
		}

		return handled;
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (dragging && dragEnabled) {
			adjustOffset(deltaX, deltaY);
			return true;
		}

		return super.mouseDragged(click, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (dragging) {
			dragging = false;
			ModConfig.get().save();
		}

		return super.mouseReleased(click);
	}

	private void adjustOffset(double deltaX, double deltaY) {
		String key = activeKey();

		if (key == null) {
			return;
		}

		Map<String, List<Double>> offsets = ModConfig.get().heldItemOffsets;
		List<Double> offset = offsets.get(key);

		if (offset == null || offset.size() < 2) {
			offset = new ArrayList<>(List.of(0.0, 0.0, 0.0));
		}

		double mirrored = key.startsWith("L|") ? -1.0 : 1.0;
		double x = offset.get(0) + mirrored * deltaX * DRAG_SENSITIVITY;
		double y = offset.get(1) - deltaY * DRAG_SENSITIVITY;
		double z = offset.size() > 2 ? offset.get(2) : 0.0;
		x = Math.max(-1.0, Math.min(1.0, x));
		y = Math.max(-1.0, Math.min(1.0, y));

		offset.set(0, x);
		offset.set(1, y);
		offsets.put(key, offset);
	}

	private String offsetLabel() {
		String key = activeKey();

		if (key == null) {
			return "смещение: —";
		}

		List<Double> offset = ModConfig.get().heldItemOffsets.get(key);

		if (offset == null || offset.size() < 2) {
			return "смещение: —";
		}

		return String.format("смещение: x %.2f, y %.2f", offset.get(0), offset.get(1));
	}

	private Text pickLabel() {
		return Text.literal(pickedLabel != null ? "Выбран: " + pickedLabel : "Взять из ПРАВОЙ руки");
	}

	private void pickItem(boolean offHand) {
		MinecraftClient mc = MinecraftClient.getInstance();

		if (mc.player == null) {
			return;
		}

		ItemStack stack = offHand ? mc.player.getStackInHand(net.minecraft.util.Hand.OFF_HAND) : mc.player.getMainHandStack();

		if (stack == null || stack.isEmpty()) {
			return;
		}

		pickedFingerprint = (offHand ? "L|" : "R|") + ItemSignatures.shortFingerprint(stack);
		pickedLabel = (offHand ? "левая: " : "правая: ") + ItemSignatures.shortLabel(stack);
		itemField.setText("");
		pickButton.setMessage(pickLabel());
		heldItemButton.setMessage(itemLabel(false));
		droppedItemButton.setMessage(itemLabel(true));
	}

	private void clearPick() {
		pickedFingerprint = null;
		pickedLabel = null;
		pickButton.setMessage(pickLabel());
		heldItemButton.setMessage(itemLabel(false));
		droppedItemButton.setMessage(itemLabel(true));
	}

	private String activeKey() {
		return pickedFingerprint != null ? pickedFingerprint : normalizedItemId();
	}

	private String normalizedItemId() {
		String raw = itemField.getText().trim().toLowerCase(java.util.Locale.ROOT);

		if (raw.isEmpty()) {
			return null;
		}

		return raw.contains(":") ? raw : "minecraft:" + raw;
	}

	private Text itemLabel(boolean dropped) {
		String prefix = dropped ? "На земле: " : "В руке: ";
		Map<String, Double> scales = dropped ? ModConfig.get().droppedItemScales : ModConfig.get().heldItemScales;

		if (pickedFingerprint != null) {
			Double value = scales.get(pickedFingerprint);
			return Text.literal(prefix + pickedLabel + (value != null ? String.format(" x %.2f", value) : " —"));
		}

		String id = normalizedItemId();

		if (id == null) {
			return Text.literal(prefix + "—");
		}

		Double value = scales.get(id);
		return Text.literal(prefix + (value != null ? String.format("x %.2f", value) : "—"));
	}

	private void cycleItemScale(boolean dropped) {
		String key = activeKey();

		if (key == null) {
			itemField.setFocused(true);
			return;
		}

		ModConfig config = ModConfig.get();
		Map<String, Double> scales = dropped ? config.droppedItemScales : config.heldItemScales;
		Double current = scales.get(key);

		if (current == null) {
			scales.put(key, STEPS[0]);
		} else {
			int index = -1;

			for (int i = 0; i < STEPS.length; i++) {
				if (STEPS[i] == current) {
					index = i;
					break;
				}
			}

			if (index >= 0 && index < STEPS.length - 1) {
				scales.put(key, STEPS[index + 1]);
			} else {
				scales.remove(key);
			}
		}

		config.save();

		if (dropped) {
			droppedItemButton.setMessage(itemLabel(true));
		} else {
			heldItemButton.setMessage(itemLabel(false));
		}
	}

	private interface Getter {
		float get();
	}

	private interface Setter {
		void set(double value);
	}

	private int addCycler(int y, String label, Getter getter, Setter setter) {
		int labelWidth = Math.min(190, width / 2 - 60);
		addDrawableChild(new SodiumButton(20, y, labelWidth, 20, Text.literal(label), button -> {
		}));

		var valueButton = new SodiumButton(20 + labelWidth + 8, y, 80, 20, valueLabel(getter.get()), button -> {
			ModConfig config = ModConfig.get();
			double current = nearestStep(getter.get());
			double next = STEPS[(java.util.Arrays.binarySearch(STEPS, current) + 1 + STEPS.length) % STEPS.length];
			setter.set(next);
			config.save();
			button.setMessage(valueLabel((float) next));
		});

		addDrawableChild(valueButton);
		return y + 26;
	}

	private Text valueLabel(float value) {
		return Text.literal(String.format("x %.2f", value));
	}

	private double nearestStep(float value) {
		double best = STEPS[0];

		for (double step : STEPS) {
			if (Math.abs(step - value) < Math.abs(best - value)) {
				best = step;
			}
		}

		return best;
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Elinotpohue — Размеры предметов", width / 2, 15, UiHelper.HEADER_COLOR);
		context.drawTextWithShadow(textRenderer, "Возьми предмет в руку и жми «Взять предмет» — размер запомнится по предмету (учитывая NBT/имя).", 20, 30, UiHelper.DIM_TEXT_COLOR);
		context.drawTextWithShadow(textRenderer, "Или впиши id (например diamond_sword). — = без отдельного размера (используется групповой).", 20, 40, UiHelper.DIM_TEXT_COLOR);
		context.drawTextWithShadow(textRenderer, "Перетаскивание: выбери предмет и тяни мышью по экрану — предмет в руке сдвинется (только вид от 1-го лица).", 20, height - 24, UiHelper.DIM_TEXT_COLOR);
		context.drawTextWithShadow(textRenderer, offsetLabel(), 20, height - 14, UiHelper.DIM_TEXT_COLOR);
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
