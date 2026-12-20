package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.example.ronin.serverpackcache.ModConfig;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * In-mod keybind editor: pick a binding, press any key/mouse button to
 * rebind it, Escape clears the binding to "not set". Overrides are stored in
 * the mod config and re-applied on every launch, so the vanilla controls
 * menu is never needed.
 */
public class KeysScreen extends Screen {
	private static final int LIST_Y = 56;
	private static final int ROW_HEIGHT = 22;

	private final Screen parent;
	private int capturing = -1;
	private int scrollOffset = 0;

	public KeysScreen(Screen parent) {
		super(Text.literal("Elinotpohue — Клавиши"));
		this.parent = parent;
	}

	@Override
	protected void init() {
	}

	private java.util.List<KeyBinding> bindings() {
		return new java.util.ArrayList<>(org.example.ronin.client.ElinotpohueClient.modKeys().values());
	}

	private String bindingId(KeyBinding binding) {
		for (var entry : org.example.ronin.client.ElinotpohueClient.modKeys().entrySet()) {
			if (entry.getValue() == binding) {
				return entry.getKey();
			}
		}

		return binding.getBoundKeyTranslationKey();
	}

	private void saveBind(String id, InputUtil.Key key) {
		ModConfig.get().keyBinds.put(id, key.getTranslationKey());
		ModConfig.get().save();
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		UiHelper.drawSodiumBackground(context, width, height);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, UiHelper.SODIUM_ACCENT);
		context.drawTextWithShadow(textRenderer,
			capturing >= 0 ? "§eНажми клавишу (или кнопку мыши)… Esc — убрать бинд." : "Клик по строке — переназначить клавишу прямо в моде.",
			20, 38, UiHelper.SODIUM_DIM);

		int y = LIST_Y;
		int index = 0;

		for (KeyBinding binding : bindings()) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			boolean hovered = UiHelper.inRect(mouseX, mouseY, 20, y, width - 40, ROW_HEIGHT - 2);
			context.fill(20, y, width - 20, y + ROW_HEIGHT - 2, hovered ? UiHelper.SODIUM_ROW_HOVER : UiHelper.SODIUM_ROW);

			String label = bindingId(binding);
			if (label.startsWith("key.elinotpohue.")) {
				label = label.substring("key.elinotpohue.".length());
			}

			context.drawTextWithShadow(textRenderer, label, 28, y + 5, UiHelper.SODIUM_TEXT);

			boolean isCaptured = index == capturing;
			Text keyName = isCaptured ? Text.literal("> ??? <")
				: binding.isUnbound() ? Text.literal("—")
				: binding.getBoundKeyLocalizedText();
			int keyColor = isCaptured ? 0xFFFFFF55 : binding.isUnbound() ? 0xFF707078 : UiHelper.SODIUM_ACCENT;
			context.drawTextWithShadow(textRenderer, keyName, width - 40 - textRenderer.getWidth(keyName), y + 5, keyColor);
			y += ROW_HEIGHT;
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		if (capturing >= 0) {
			KeyBinding binding = bindings().get(capturing);
			InputUtil.Key key = InputUtil.Type.MOUSE.createFromCode(click.buttonInfo().button());
			binding.setBoundKey(key);
			KeyBinding.updateKeysByCode();
			saveBind(bindingId(binding), key);
			capturing = -1;
			return true;
		}

		int y = LIST_Y;
		int index = 0;

		for (KeyBinding binding : bindings()) {
			if (index < scrollOffset) {
				index++;
				continue;
			}

			if (y > height - 40) {
				break;
			}

			if (UiHelper.inRect(click.x(), click.y(), 20, y, width - 40, ROW_HEIGHT - 2)) {
				capturing = index;
				return true;
			}

			y += ROW_HEIGHT;
			index++;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
		if (capturing >= 0) {
			KeyBinding binding = bindings().get(capturing);

			if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
				binding.setBoundKey(InputUtil.UNKNOWN_KEY);
				KeyBinding.updateKeysByCode();
				ModConfig.get().keyBinds.remove(bindingId(binding));
				ModConfig.get().save();
			} else {
				InputUtil.Key key = InputUtil.fromKeyCode(input);
				binding.setBoundKey(key);
				KeyBinding.updateKeysByCode();
				saveBind(bindingId(binding), key);
			}

			capturing = -1;
			return true;
		}

		return super.keyPressed(input);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int max = Math.max(0, bindings().size() - 10);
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
