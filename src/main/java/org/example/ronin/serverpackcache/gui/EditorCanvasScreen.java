package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.example.ronin.serverpackcache.gui.SodiumButton;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.fabricmc.loader.api.FabricLoader;
import org.example.ronin.serverpackcache.ServerPackCache;
import org.example.ronin.serverpackcache.ServerPackInterceptor;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class EditorCanvasScreen extends Screen {
	private static final int PALETTE_RADIUS = 48;
	private static final int MAX_BRUSH = 16;
	private static final int MAX_SCALE = 64;

	private final Screen parent;
	private final String serverKey;
	private final String texturePath;
	private final ServerPackCache cache = new ServerPackCache();
	private NativeImage canvas;
	private int brushColor = 0xFFFF4040;
	private int brushSize = 1;
	private boolean eraseMode = false;
	private boolean strokeErase = false;
	private boolean painting = false;
	private boolean pickingWheel = false;
	private boolean hasLastPaint = false;
	private double lastPaintX;
	private double lastPaintY;
	private boolean pipetteMode = false;
	private boolean squareBrush = false;
	private boolean panning = false;
	private String statusMessage = null;
	private TextFieldWidget pngField;
	private int paletteCenterX;
	private int paletteCenterY;
	private int canvasX;
	private int canvasY;
	private int scale = 8;

	private NativeImageBackedTextureHolder canvasTexture;
	private NativeImageBackedTexture canvasTextureObject;
	private NativeImageBackedTextureHolder paletteTexture;
	private boolean canvasDirty = true;
	private boolean preview3d = false;

	private record NativeImageBackedTextureHolder(Identifier id) {
	}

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

		paletteCenterX = width - PALETTE_RADIUS - 50;
		paletteCenterY = 60 + PALETTE_RADIUS;

		int columnWidth = Math.max(110, (width - 30) / 4);
		int bottom = height - 28;
		addDrawableChild(new SodiumButton(15, bottom, columnWidth - 12, 20, Text.literal("Сохранить и применить"), button -> saveAndApply()));
		addDrawableChild(new SodiumButton(15 + columnWidth, bottom, columnWidth - 12, 20, Text.literal("Откатить текстуру"), button -> revert()));
		addDrawableChild(new SodiumButton(15 + 2 * columnWidth, bottom, columnWidth - 12, 20, Text.literal("Импорт PNG..."), button -> importPng()));
		addDrawableChild(new SodiumButton(15 + 3 * columnWidth, bottom, columnWidth - 12, 20, Text.literal("Назад"), button -> close()));

		addDrawableChild(new SodiumButton(15, bottom - 24, columnWidth - 12, 20, Text.literal("Скачать PNG"), button -> exportPng()));
		addDrawableChild(new SodiumButton(15 + columnWidth, bottom - 24, columnWidth - 12, 20, preview3dLabel(), button -> {
			preview3d = !preview3d;
			button.setMessage(preview3dLabel());
		}));

		addDrawableChild(pngField = new TextFieldWidget(textRenderer, 15 + 2 * columnWidth, bottom - 24, columnWidth * 2 - 24, 18, Text.literal("имя файла png")));
		pngField.setMaxLength(128);
		pngField.setText(trimToName(texturePath));

		addDrawableChild(new SliderWidget(paletteCenterX - PALETTE_RADIUS, paletteCenterY + PALETTE_RADIUS + 16,
			PALETTE_RADIUS * 2, 18, Text.literal("Кисть: " + brushSize), (brushSize - 1) / (double) (MAX_BRUSH - 1)) {
			@Override
			protected void updateMessage() {
				setMessage(Text.literal("Кисть: " + brushSize));
			}

			@Override
			protected void applyValue() {
				brushSize = 1 + (int) Math.round(value * (MAX_BRUSH - 1));
			}
		});

		addDrawableChild(new SodiumButton(paletteCenterX - PALETTE_RADIUS, paletteCenterY + PALETTE_RADIUS + 40, PALETTE_RADIUS * 2, 20, eraserLabel(), button -> {
			eraseMode = !eraseMode;
			button.setMessage(eraserLabel());
		}));

		addDrawableChild(new SodiumButton(paletteCenterX - PALETTE_RADIUS, paletteCenterY + PALETTE_RADIUS + 64, PALETTE_RADIUS * 2, 20, brushShapeLabel(), button -> {
			squareBrush = !squareBrush;
			button.setMessage(brushShapeLabel());
		}));

		addDrawableChild(new SodiumButton(paletteCenterX - PALETTE_RADIUS, paletteCenterY + PALETTE_RADIUS + 88, PALETTE_RADIUS * 2, 20, pipetteLabel(), button -> {
			pipetteMode = !pipetteMode;
			button.setMessage(pipetteLabel());
		}));

		bindCanvasTexture();
		layoutCanvas();
	}

	private void bindCanvasTexture() {
		if (canvasTexture != null) {
			client.getTextureManager().destroyTexture(canvasTexture.id());
			canvasTexture = null;
		}

		if (canvasTextureObject != null) {
			canvasTextureObject.close();
			canvasTextureObject = null;
		}

		if (canvasTextureObject != null) {
			canvasTextureObject.close();
			canvasTextureObject = null;
		}

		Identifier id = Identifier.of("elinotpohue", "editor/canvas");
		canvasTextureObject = new NativeImageBackedTexture(() -> "elinotpohue/editor", canvas);
		canvasTextureObject.upload();
		client.getTextureManager().registerTexture(id, canvasTextureObject);
		canvasTexture = new NativeImageBackedTextureHolder(id);
		canvasDirty = false;
	}

	private Text eraserLabel() {
		return Text.literal(eraseMode ? "Стирка: ВКЛ" : "Стирка: выкл");
	}

	private Text brushShapeLabel() {
		return Text.literal(squareBrush ? "Форма: квадрат" : "Форма: круг");
	}

	private Text pipetteLabel() {
		return Text.literal(pipetteMode ? "Пипетка: ВКЛ" : "Пипетка: выкл");
	}

	private void layoutCanvas() {
		int availableWidth = paletteCenterX - PALETTE_RADIUS - 40 - 20;
		int availableHeight = height - 130;
		int maxScaleX = Math.max(1, availableWidth / Math.max(1, canvas.getWidth()));
		int maxScaleY = Math.max(1, availableHeight / Math.max(1, canvas.getHeight()));
		scale = Math.max(1, Math.min(MAX_SCALE, Math.min(maxScaleX, maxScaleY)));
		canvasX = 20;
		canvasY = 48;
	}

	private void saveAndApply() {
		try {
			ServerPackInterceptor.removeEditorOverlay(client, serverKey);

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
			ServerPackInterceptor.applyEditorOverlay(client, serverKey);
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

			ServerPackInterceptor.removeEditorOverlay(client, serverKey);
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

			ServerPackInterceptor.applyEditorOverlay(client, serverKey);
			byte[] bytes = cache.readMergedEntry(serverKey, texturePath).orElse(null);
			canvas = bytes != null ? NativeImage.read(new ByteArrayInputStream(bytes)) : new NativeImage(16, 16, true);
			bindCanvasTexture();
			layoutCanvas();
			statusMessage = "Текстура откатилась к базовой версии";
		} catch (Exception e) {
			org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to revert texture", e);
			statusMessage = "Ошибка отката: " + e.getMessage();
		}
	}

	private Text preview3dLabel() {
		return Text.literal(preview3d ? "3D-превью: вкл" : "3D-превью: выкл");
	}

	private Path pngFolder() {
		return FabricLoader.getInstance().getGameDir().resolve("elinotpohue").resolve("png");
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

		if (!base.toLowerCase(java.util.Locale.ROOT).endsWith(".png")) {
			base = base + ".png";
		}

		return pngFolder().resolve(base);
	}

	private void exportPng() {
		try {
			Path target = pngTarget();

			if (target == null) {
				statusMessage = "Впиши имя файла в поле справа от «Скачать PNG»";
				return;
			}

			Files.createDirectories(target.getParent());
			canvas.writeTo(target);
			statusMessage = "Сохранено: " + target;
		} catch (Exception e) {
			statusMessage = "Ошибка сохранения: " + e.toString();
			org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to export PNG", e);
		}
	}

	private String trimToName(String path) {
		int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));

		return slash >= 0 ? path.substring(slash + 1) : path;
	}

	private void importPng() {
		try {
			Path source = pngTarget();

			if (source == null) {
				statusMessage = "Впиши имя файла в поле справа от «Скачать PNG»";
				return;
			}

			if (!Files.isRegularFile(source)) {
				statusMessage = "Файл не найден: " + source;
				return;
			}

			byte[] bytes = Files.readAllBytes(source);

			try {
				NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
				canvas = image;
				bindCanvasTexture();
				layoutCanvas();
				statusMessage = "Импортировано " + image.getWidth() + "x" + image.getHeight();
			} catch (Exception e) {
				statusMessage = "Не удалось прочитать PNG: " + e.toString();
			}
		} catch (Exception e) {
			statusMessage = "Ошибка импорта: " + e.toString();
			org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to import PNG", e);
		}
	}

	private void pickColor(double mouseX, double mouseY) {
		int px = (int) ((mouseX - canvasX) / scale);
		int py = (int) ((mouseY - canvasY) / scale);

		if (px < 0 || py < 0 || px >= canvas.getWidth() || py >= canvas.getHeight()) {
			return;
		}

		int picked = canvas.getColorArgb(px, py);

		if ((picked >>> 24) == 0) {
			picked = 0xFF000000 | (picked & 0x00FFFFFF);
		}

		brushColor = picked;
		eraseMode = false;

		if (pipetteMode) {
			pipetteMode = false;
			statusMessage = "Цвет взят пипеткой";
		}
	}

	private void paintAt(double mouseX, double mouseY) {
		boolean eraseNow = eraseMode || strokeErase;
		int centerX = (int) ((mouseX - canvasX) / scale);
		int centerY = (int) ((mouseY - canvasY) / scale);
		int radius = brushSize / 2;

		for (int py = centerY - radius; py <= centerY + radius; py++) {
			for (int px = centerX - radius; px <= centerX + radius; px++) {
				if (px < 0 || py < 0 || px >= canvas.getWidth() || py >= canvas.getHeight()) {
					continue;
				}

				if (!squareBrush) {
					double dx = px - centerX + (brushSize % 2 == 0 ? 0.5 : 0.0);
					double dy = py - centerY + (brushSize % 2 == 0 ? 0.5 : 0.0);
					double radiusSq = Math.max(0.5, brushSize * brushSize / 4.0);

					if (dx * dx + dy * dy > radiusSq) {
						continue;
					}
				}

				canvas.setColorArgb(px, py, eraseNow ? 0x00000000 : brushColor);
			}
		}

		canvasDirty = true;
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Редактор: " + trim(texturePath, width - 300), width / 2, 12, UiHelper.HEADER_COLOR);
		context.drawTextWithShadow(textRenderer, "ЛКМ — рисовать, ПКМ — стирать, Alt+ЛКМ / пипетка — цвет, колесо — зум, СКМ — двигать", 20, 28, UiHelper.DIM_TEXT_COLOR);
		context.drawTextWithShadow(textRenderer, "Импорт/экспорт PNG: папка .minecraft/elinotpohue/png, имя файла — в поле внизу справа", 20, 38, UiHelper.DIM_TEXT_COLOR);

		int canvasWidth = canvas.getWidth() * scale;
		int canvasHeight = canvas.getHeight() * scale;
		drawCheckerboard(context, canvasX, canvasY, canvasWidth, canvasHeight);
		renderCanvas(context, canvasX, canvasY, scale);
		drawFrame(context, canvasX - 1, canvasY - 1, canvasWidth + 2, canvasHeight + 2, UiHelper.BORDER_COLOR);
		context.drawTextWithShadow(textRenderer, canvas.getWidth() + "x" + canvas.getHeight() + " (x" + scale + ")", canvasX, canvasY + canvasHeight + 4, UiHelper.DIM_TEXT_COLOR);

		renderPalette(context, mouseX, mouseY);

		if (preview3d && canvasTexture != null) {
			render3dPreview(context);
		}

		if (statusMessage != null) {
			context.drawTextWithShadow(textRenderer, statusMessage, 20, height - 44, 0xFF80FF80);
		}
	}

	private void render3dPreview(DrawContext context) {
		int panelH = 220;
		int panelY = height - panelH - 8;
		int panelX = width - 170;

		context.fill(panelX, panelY, panelX + 160, panelY + panelH, 0xAA101018);
		drawFrame(context, panelX, panelY, 160, panelH, UiHelper.BORDER_COLOR);
		context.drawCenteredTextWithShadow(textRenderer, "Превью", panelX + 80, panelY + 4, UiHelper.SODIUM_DIM);

		Identifier texture = canvasTexture.id();
		int w = canvas.getWidth();
		int h = canvas.getHeight();

		if (w == 64 && h == 64) {
			IsoSkinPreview.renderPlayer(context, texture, panelX + 80, panelY + 26, 3.6F);
		} else {
			IsoSkinPreview.renderCube(context, texture, w, h, panelX + 80, panelY + panelH / 2 + 10, 96.0F);
		}
	}

	private void renderPalette(DrawContext context, int mouseX, int mouseY) {
		context.drawCenteredTextWithShadow(textRenderer, "Цвет", paletteCenterX, paletteCenterY - PALETTE_RADIUS - 14, UiHelper.DIM_TEXT_COLOR);

		NativeImageBackedTextureHolder palette = uploadPalette();

		if (palette != null) {
			context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, palette.id(),
				paletteCenterX - PALETTE_RADIUS, paletteCenterY - PALETTE_RADIUS, 0.0f, 0.0f,
				PALETTE_RADIUS * 2, PALETTE_RADIUS * 2, PALETTE_RADIUS * 2, PALETTE_RADIUS * 2);
		}

		drawFrame(context, paletteCenterX - PALETTE_RADIUS - 1, paletteCenterY - PALETTE_RADIUS - 1,
			PALETTE_RADIUS * 2 + 2, PALETTE_RADIUS * 2 + 2, UiHelper.BORDER_COLOR);

		context.drawTextWithShadow(textRenderer, "Сейчас:", paletteCenterX - PALETTE_RADIUS, paletteCenterY + PALETTE_RADIUS + 4, UiHelper.DIM_TEXT_COLOR);
		int swatchX = paletteCenterX + 4;
		context.fill(swatchX, paletteCenterY + PALETTE_RADIUS + 2, swatchX + 20, paletteCenterY + PALETTE_RADIUS + 16, eraseMode ? 0x00000000 : brushColor);
		drawFrame(context, swatchX, paletteCenterY + PALETTE_RADIUS + 2, 20, 14, UiHelper.BORDER_COLOR);
	}

	private NativeImageBackedTextureHolder uploadPalette() {
		if (paletteTexture != null) {
			return paletteTexture;
		}

		int size = PALETTE_RADIUS * 2;
		NativeImage image = new NativeImage(size, size, true);

		for (int py = 0; py < size; py++) {
			for (int px = 0; px < size; px++) {
				double dx = px - PALETTE_RADIUS + 0.5;
				double dy = py - PALETTE_RADIUS + 0.5;
				double distance = Math.sqrt(dx * dx + dy * dy);

				if (distance > PALETTE_RADIUS) {
					continue;
				}

				double hue = (Math.toDegrees(Math.atan2(dy, dx)) + 360.0) % 360.0 / 360.0;
				double saturation = Math.min(1.0, distance / (double) PALETTE_RADIUS);
				image.setColorArgb(px, py, hsvColor(hue, saturation));
			}
		}

		Identifier id = Identifier.of("elinotpohue", "editor/palette");
		NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "elinotpohue/editor", image);
		texture.upload();
		client.getTextureManager().registerTexture(id, texture);
		paletteTexture = new NativeImageBackedTextureHolder(id);
		return paletteTexture;
	}

	private static void drawFrame(DrawContext context, int x, int y, int width, int height, int color) {
		context.fill(x, y, x + width, y + 1, color);
		context.fill(x, y + height - 1, x + width, y + height, color);
		context.fill(x, y, x + 1, y + height, color);
		context.fill(x + width - 1, y, x + width, y + height, color);
	}

	private static int hsvColor(double hue, double saturation) {
		double v = 1.0;
		double c = v * saturation;
		double x = c * (1 - Math.abs((hue * 6) % 2 - 1));
		double m = v - c;
		double r;
		double g;
		double b;

		if (hue < 1.0 / 6.0) {
			r = c; g = x; b = 0;
		} else if (hue < 2.0 / 6.0) {
			r = x; g = c; b = 0;
		} else if (hue < 3.0 / 6.0) {
			r = 0; g = c; b = x;
		} else if (hue < 4.0 / 6.0) {
			r = 0; g = x; b = c;
		} else if (hue < 5.0 / 6.0) {
			r = x; g = 0; b = c;
		} else {
			r = c; g = 0; b = x;
		}

		int ri = (int) Math.round((r + m) * 255);
		int gi = (int) Math.round((g + m) * 255);
		int bi = (int) Math.round((b + m) * 255);
		return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
	}

	private void renderCanvas(DrawContext context, int x, int y, int scale) {
		NativeImageBackedTextureHolder holder = uploadCanvas();

		if (holder != null) {
			context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, holder.id(), x, y, 0.0f, 0.0f,
				canvas.getWidth() * scale, canvas.getHeight() * scale, canvas.getWidth() * scale, canvas.getHeight() * scale);
		}
	}

	private NativeImageBackedTextureHolder uploadCanvas() {
		if (canvasTexture != null && !canvasDirty) {
			return canvasTexture;
		}

		if (canvasTextureObject != null) {
			canvasTextureObject.upload();
		}

		canvasDirty = false;
		return canvasTexture;
	}

	private boolean overCanvas(double mouseX, double mouseY) {
		return UiHelper.inRect(mouseX, mouseY, canvasX, canvasY, canvas.getWidth() * scale, canvas.getHeight() * scale);
	}

	private boolean altDown() {
		try {
			return net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow(),
				org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT)
				|| net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow(),
				org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_ALT);
		} catch (Exception e) {
			return false;
		}
	}

	private void zoomAt(double mouseX, double mouseY, int newScale) {
		newScale = Math.max(1, Math.min(MAX_SCALE, newScale));

		if (newScale == scale) {
			return;
		}

		double worldX = (mouseX - canvasX) / (double) scale;
		double worldY = (mouseY - canvasY) / (double) scale;
		scale = newScale;
		canvasX = (int) Math.round(mouseX - worldX * scale);
		canvasY = (int) Math.round(mouseY - worldY * scale);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		if (updateWheelColor(click.x(), click.y())) {
			pickingWheel = true;
			return true;
		}

		if (overCanvas(click.x(), click.y())) {
			if (pipetteMode || altDown()) {
				pickColor(click.x(), click.y());
				return true;
			}

			if (click.button() == 2) {
				panning = true;
				return true;
			}

			painting = true;
			strokeErase = click.button() == 1;
			hasLastPaint = false;
			paintStroke(click.x(), click.y());
			return true;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.gui.Click click, double offsetX, double offsetY) {
		if (panning) {
			canvasX += (int) Math.round(offsetX);
			canvasY += (int) Math.round(offsetY);
			return true;
		}

		if (pickingWheel) {
			updateWheelColor(click.x(), click.y());
			return true;
		}

		if (painting) {
			paintStroke(click.x(), click.y());
			return true;
		}

		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.gui.Click click) {
		painting = false;
		strokeErase = false;
		panning = false;
		pickingWheel = false;
		hasLastPaint = false;
		return super.mouseReleased(click);
	}

	private boolean updateWheelColor(double mouseX, double mouseY) {
		int dx = (int) mouseX - paletteCenterX;
		int dy = (int) mouseY - paletteCenterY;

		if (dx * dx + dy * dy > PALETTE_RADIUS * PALETTE_RADIUS) {
			return false;
		}

		double distance = Math.sqrt(dx * dx + dy * dy) / (double) PALETTE_RADIUS;
		double hue = (Math.toDegrees(Math.atan2(dy, dx)) + 360.0) % 360.0 / 360.0;
		brushColor = distance < 0.08 ? 0xFFFFFFFF : hsvColor(hue, distance);
		eraseMode = false;
		return true;
	}

	private void paintStroke(double mouseX, double mouseY) {
		if (!hasLastPaint) {
			paintAt(mouseX, mouseY);
			lastPaintX = mouseX;
			lastPaintY = mouseY;
			hasLastPaint = true;
			return;
		}

		double dx = mouseX - lastPaintX;
		double dy = mouseY - lastPaintY;
		double distance = Math.sqrt(dx * dx + dy * dy);
		double step = Math.max(1.0, scale / 2.0);
		int steps = Math.max(1, (int) Math.ceil(distance / step));

		for (int i = 1; i <= steps; i++) {
			double t = i / (double) steps;
			paintAt(lastPaintX + dx * t, lastPaintY + dy * t);
		}

		lastPaintX = mouseX;
		lastPaintY = mouseY;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (verticalAmount != 0.0 && overCanvas(mouseX, mouseY)) {
			zoomAt(mouseX, mouseY, scale + (verticalAmount > 0 ? 1 : -1));
			return true;
		}

		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	private void drawCheckerboard(DrawContext context, int x, int y, int width, int height) {
		int cell = Math.max(8, Math.max(width, height) / 96);
		int x0 = Math.max(x, 0);
		int y0 = Math.max(y, 0);
		int x1 = Math.min(x + width, this.width);
		int y1 = Math.min(y + height, this.height);

		if (x1 <= x0 || y1 <= y0) {
			return;
		}

		int startCx = (x0 - x) / cell;
		int startCy = (y0 - y) / cell;
		int endCx = (x1 - x + cell - 1) / cell;
		int endCy = (y1 - y + cell - 1) / cell;

		for (int cy = startCy; cy < endCy; cy++) {
			for (int cx = startCx; cx < endCx; cx++) {
				int color = (cx + cy) % 2 == 0 ? 0xFF404048 : 0xFF505058;
				int px = x + cx * cell;
				int py = y + cy * cell;
				context.fill(px, py, Math.min(px + cell, x + width), Math.min(py + cell, y + height), color);
			}
		}
	}

	private String trim(String text, int maxWidth) {
		if (textRenderer.getWidth(text) <= maxWidth) {
			return text;
		}

		while (text.length() > 3 && textRenderer.getWidth(text + "...") > maxWidth) {
			text = text.substring(1);
		}

		return "..." + text;
	}

	@Override
	public void close() {
		if (canvasTexture != null) {
			client.getTextureManager().destroyTexture(canvasTexture.id());
			canvasTexture = null;
		}

		if (canvasTextureObject != null) {
			canvasTextureObject.close();
			canvasTextureObject = null;
		}

		if (paletteTexture != null) {
			client.getTextureManager().destroyTexture(paletteTexture.id());
			paletteTexture = null;
		}

		client.setScreen(parent);
	}
}
