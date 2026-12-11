package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.example.ronin.serverpackcache.ServerPackCache;
import org.example.ronin.serverpackcache.ServerPackInterceptor;

import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.Map;

public class EditorCanvasScreen extends Screen {
	private static final int[] PALETTE = {
		0xFFFFFFFF, 0xFFC0C0C0, 0xFF808080, 0xFF404040, 0xFF000000,
		0xFFFF4040, 0xFFFF8080, 0xFFFFC0A0, 0xFFFFD700, 0xFFFFFF00,
		0xFF80FF00, 0xFF00FF00, 0xFF00C040, 0xFF00FFFF, 0xFF0080FF,
		0xFF0000FF, 0xFF8000FF, 0xFFFF00FF, 0xFFFF80C0, 0xFF804000,
		0xFF8B4513, 0xFFF4A460, 0xFFF5DEB3, 0xFF704214
	};

	private final Screen parent;
	private final String serverKey;
	private final String texturePath;
	private final ServerPackCache cache = new ServerPackCache();
	private NativeImage canvas;
	private int selectedColor = 0;
	private int canvasX;
	private int canvasY;
	private int scale = 8;
	private boolean painting = false;
	private boolean erase = false;
	private String statusMessage = null;

	public EditorCanvasScreen(Screen parent, String serverKey, String texturePath) {
		super(Text.literal("Elinotpohue — Редактор текстур"));
		this.parent = parent;
		this.serverKey = serverKey;
		this.texturePath = texturePath;
	}

	@Override
	protected void init() {
		byte[] bytes = serverKey != null ? cache.readMergedEntry(serverKey, texturePath).orElse(null) : null;

		if (bytes == null) {
			statusMessage = "Текстура не найдена в кэше";
			canvas = new NativeImage(16, 16, true);
		} else {
			try {
				canvas = NativeImage.read(new ByteArrayInputStream(bytes));
			} catch (Exception e) {
				statusMessage = "Не удалось прочитать PNG";
				canvas = new NativeImage(16, 16, true);
			}
		}

		scale = Math.max(2, Math.min(16, (height - 140) / Math.max(1, Math.max(canvas.getWidth(), canvas.getHeight()))));
		canvasX = 20;
		canvasY = 50;

		addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить и применить"), button -> saveAndApply()).dimensions(20, height - 30, 160, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Откатить текстуру"), button -> revert()).dimensions(190, height - 30, 140, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Импорт PNG..."), button -> importPng()).dimensions(340, height - 30, 120, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), button -> close()).dimensions(width - 100, height - 30, 80, 20).build());
	}

	private void saveAndApply() {
		try {
			byte[] pngBytes = canvasPng();
			Map<String, byte[]> entries = new LinkedHashMap<>();

			if (cache.findEditorOverlay(serverKey).isPresent()) {
				try (var zip = new java.util.zip.ZipFile(cache.editorOverlayPath(serverKey).toFile())) {
					var it = zip.entries();

					while (it.hasMoreElements()) {
						var entry = it.nextElement();

						if (!entry.isDirectory() && !entry.getName().equals(texturePath)) {
							entries.put(entry.getName(), zip.getInputStream(entry).readAllBytes());
						}
					}
				}
			}

			entries.put(texturePath, pngBytes);
			entries.put("pack.mcmeta", packMcmeta());
			cache.writeEditorOverlay(serverKey, entries);
			ServerPackInterceptor.applyCached(client, serverKey, java.util.UUID.nameUUIDFromBytes(serverKey.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
			statusMessage = "Сохранено в редакторный оверлей и применено";
		} catch (Exception e) {
			org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to save texture", e);
			statusMessage = "Ошибка сохранения: " + e.getMessage();
		}
	}

	private byte[] packMcmeta() {
		byte[] existing = cache.readMergedEntry(serverKey, "pack.mcmeta").orElse(null);

		if (existing != null) {
			return existing;
		}

		int packFormat = net.minecraft.SharedConstants.getGameVersion().packVersion(net.minecraft.resource.ResourceType.CLIENT_RESOURCES).major();
		return ("{\"pack\":{\"pack_format\":" + packFormat + ",\"description\":\"Elinotpohue editor overlay\"}}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
	}

	private byte[] canvasPng() throws java.io.IOException {
		java.nio.file.Path temp = java.nio.file.Files.createTempFile("elinotpohue-canvas-", ".png");

		try {
			canvas.writeTo(temp);
			return java.nio.file.Files.readAllBytes(temp);
		} finally {
			java.nio.file.Files.deleteIfExists(temp);
		}
	}

	private void revert() {
		try {
			if (cache.findEditorOverlay(serverKey).isEmpty()) {
				statusMessage = "Нет правок для отката";
				return;
			}

			Map<String, byte[]> entries = new LinkedHashMap<>();

			try (var zip = new java.util.zip.ZipFile(cache.editorOverlayPath(serverKey).toFile())) {
				var it = zip.entries();

				while (it.hasMoreElements()) {
					var entry = it.nextElement();

					if (!entry.isDirectory() && !entry.getName().equals(texturePath)) {
						entries.put(entry.getName(), zip.getInputStream(entry).readAllBytes());
					}
				}
			}

			if (entries.isEmpty()) {
				java.nio.file.Files.deleteIfExists(cache.editorOverlayPath(serverKey));
			} else {
				cache.writeEditorOverlay(serverKey, entries);
			}

			ServerPackInterceptor.applyCached(client, serverKey, java.util.UUID.nameUUIDFromBytes(serverKey.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
			byte[] bytes = cache.readMergedEntry(serverKey, texturePath).orElse(null);
			canvas = bytes != null ? NativeImage.read(new ByteArrayInputStream(bytes)) : new NativeImage(16, 16, true);
			statusMessage = "Текстура откатилась к базовой версии";
		} catch (Exception e) {
			org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to revert texture", e);
			statusMessage = "Ошибка отката: " + e.getMessage();
		}
	}

	private void importPng() {
		SwingUtilities.invokeLater(() -> {
			try {
				JFileChooser chooser = new JFileChooser();
				chooser.setFileFilter(new FileNameExtensionFilter("PNG изображения", "png"));

				if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) {
					return;
				}

				byte[] bytes = java.nio.file.Files.readAllBytes(chooser.getSelectedFile().toPath());
				client.execute(() -> {
					try {
						NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
						canvas = image;
						scale = Math.max(2, Math.min(16, (height - 140) / Math.max(1, Math.max(canvas.getWidth(), canvas.getHeight()))));
						statusMessage = "Импортировано " + image.getWidth() + "x" + image.getHeight();
					} catch (Exception e) {
						statusMessage = "Не удалось прочитать PNG";
					}
				});
			} catch (Exception e) {
				client.execute(() -> statusMessage = "Ошибка импорта: " + e.getMessage());
			}
		});
	}

	private void paintAt(double mouseX, double mouseY) {
		int px = (int) ((mouseX - canvasX) / scale);
		int py = (int) ((mouseY - canvasY) / scale);

		if (px < 0 || py < 0 || px >= canvas.getWidth() || py >= canvas.getHeight()) {
			return;
		}

		canvas.setColorArgb(px, py, erase ? 0x00000000 : PALETTE[selectedColor]);
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Редактор: " + texturePath, width / 2, 15, UiHelper.HEADER_COLOR);
		context.drawCenteredTextWithShadow(textRenderer, "ЛКМ — рисовать, ПКМ — стирать", width / 2, 28, UiHelper.DIM_TEXT_COLOR);

		drawCheckerboard(context, canvasX, canvasY, canvas.getWidth() * scale, canvas.getHeight() * scale);
		renderCanvas(context, canvasX, canvasY, scale);

		int paletteX = canvasX + canvas.getWidth() * scale + 30;
		int paletteY = canvasY;

		for (int i = 0; i < PALETTE.length; i++) {
			int column = i % 4;
			int row = i / 4;
			int x = paletteX + column * 26;
			int y = paletteY + row * 26;
			context.fill(x, y, x + 22, y + 22, PALETTE[i]);
			drawBorder(context, x, y, 22, 22, i == selectedColor ? 0xFFFFFFFF : UiHelper.BORDER_COLOR);
		}

		int eraserY = paletteY + (PALETTE.length + 3) / 4 * 26;
		context.fill(paletteX, eraserY, paletteX + 22, eraserY + 22, 0x00000000);
		drawBorder(context, paletteX, eraserY, 22, 22, selectedColor == -1 ? 0xFFFFFFFF : UiHelper.BORDER_COLOR);
		context.drawTextWithShadow(textRenderer, "стир.", paletteX + 26, eraserY + 7, UiHelper.DIM_TEXT_COLOR);

		if (statusMessage != null) {
			context.drawTextWithShadow(textRenderer, statusMessage, canvasX, height - 48, 0xFF80FF80);
		}
	}

	private void drawBorder(DrawContext context, int x, int y, int width, int height, int color) {
		context.fill(x, y, x + width, y + 1, color);
		context.fill(x, y + height - 1, x + width, y + height, color);
		context.fill(x, y, x + 1, y + height, color);
		context.fill(x + width - 1, y, x + width, y + height, color);
	}

	private void renderCanvas(DrawContext context, int x, int y, int scale) {
		NativeImageBackedTextureHolder holder = uploadCanvas();

		if (holder != null) {
			context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, holder.id(), x, y, 0.0f, 0.0f,
				canvas.getWidth() * scale, canvas.getHeight() * scale, canvas.getWidth() * scale, canvas.getHeight() * scale);
		}
	}

	private NativeImageBackedTextureHolder canvasTexture;

	private record NativeImageBackedTextureHolder(Identifier id) {
	}

	private NativeImageBackedTextureHolder uploadCanvas() {
		if (canvasTexture != null && !canvasDirty) {
			return canvasTexture;
		}

		if (canvasTexture != null) {
			client.getTextureManager().destroyTexture(canvasTexture.id());
		}

		Identifier id = Identifier.of("elinotpohue", "editor/canvas");
		NativeImage copy = copyCanvas();
		NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "elinotpohue/editor", copy);
		texture.upload();
		client.getTextureManager().registerTexture(id, texture);
		canvasTexture = new NativeImageBackedTextureHolder(id);
		canvasDirty = false;
		return canvasTexture;
	}

	private NativeImage copyCanvas() {
		try {
			java.nio.file.Path temp = java.nio.file.Files.createTempFile("elinotpohue-canvas-", ".png");

			try {
				canvas.writeTo(temp);
				return NativeImage.read(new ByteArrayInputStream(java.nio.file.Files.readAllBytes(temp)));
			} finally {
				java.nio.file.Files.deleteIfExists(temp);
			}
		} catch (Exception e) {
			return new NativeImage(16, 16, true);
		}
	}

	private boolean canvasDirty = true;

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		int button = click.button();
		int paletteX = canvasX + canvas.getWidth() * scale + 30;
		int paletteY = canvasY;

		for (int i = 0; i < PALETTE.length; i++) {
			int column = i % 4;
			int row = i / 4;
			int x = paletteX + column * 26;
			int y = paletteY + row * 26;

			if (UiHelper.inRect(click.x(), click.y(), x, y, 22, 22)) {
				selectedColor = i;
				erase = false;
				return true;
			}
		}

		int eraserY = paletteY + (PALETTE.length + 3) / 4 * 26;

		if (UiHelper.inRect(click.x(), click.y(), paletteX, eraserY, 22, 22)) {
			selectedColor = -1;
			erase = true;
			return true;
		}

		if (UiHelper.inRect(click.x(), click.y(), canvasX, canvasY, canvas.getWidth() * scale, canvas.getHeight() * scale)) {
			painting = true;
			erase = button == 1;
			paintAt(click.x(), click.y());
			canvasDirty = true;
			return true;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.gui.Click click, double offsetX, double offsetY) {
		if (painting) {
			paintAt(click.x(), click.y());
			canvasDirty = true;
			return true;
		}

		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.gui.Click click) {
		painting = false;
		return super.mouseReleased(click);
	}


	private void drawCheckerboard(DrawContext context, int x, int y, int width, int height) {
		for (int cy = 0; cy * 8 < height; cy++) {
			for (int cx = 0; cx * 8 < width; cx++) {
				int color = (cx + cy) % 2 == 0 ? 0xFF404048 : 0xFF505058;
				context.fill(x + cx * 8, y + cy * 8, Math.min(x + cx * 8 + 8, x + width), Math.min(y + cy * 8 + 8, y + height), color);
			}
		}
	}

	@Override
	public void close() {
		if (canvasTexture != null) {
			client.getTextureManager().destroyTexture(canvasTexture.id());
			canvasTexture = null;
		}

		if (canvas != null) {
			canvas.close();
		}

		client.setScreen(parent);
	}
}
