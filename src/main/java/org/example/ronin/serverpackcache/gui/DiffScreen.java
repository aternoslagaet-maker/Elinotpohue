package org.example.ronin.serverpackcache.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.example.ronin.serverpackcache.DiffManifest;
import org.example.ronin.serverpackcache.ServerPackCache;
import org.example.ronin.serverpackcache.ServerPackInterceptor;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public class DiffScreen extends Screen {
	private static final int LIST_X = 20;
	private static final int LIST_Y = 70;
	private static final int ROW_HEIGHT = 18;
	private static final int PREVIEW_SIZE = 64;
	private static final int PREVIEW_SCALE = 3;

	private static final String[] CATEGORIES = {"Все", "Блоки", "Предметы", "GUI", "Звуки", "Модели", "Шейдеры", "Прочее"};

	private final Screen parent;
	private final String serverKey;
	private final java.util.UUID packId;
	private final ServerPackCache cache = new ServerPackCache();
	private final List<ServerPackCache.DiffEntry> allEntries = new ArrayList<>();
	private final List<Integer> visibleIndices = new ArrayList<>();
	private final Set<String> selectedPaths = new LinkedHashSet<>();
	private final List<Identifier> managedTextures = new ArrayList<>();

	private int categoryIndex = 0;
	private int selectedIndex = -1;
	private int scrollOffset = 0;
	private int listHeight;
	private NativeImageBackedTexture oldTexture;
	private NativeImageBackedTexture newTexture;
	private int oldWidth;
	private int oldHeight;
	private int newWidth;
	private int newHeight;

	public DiffScreen(Screen parent, net.minecraft.client.MinecraftClient client, String serverKey, java.util.UUID packId) {
		super(Text.literal("Обновление серверного пака"));
		this.parent = parent;
		this.serverKey = serverKey;
		this.packId = packId;
	}

	@Override
	protected void init() {
		DiffManifest manifest = cache.loadDiffManifest(serverKey).orElse(null);

		if (manifest == null && Files.isRegularFile(cache.basePath(serverKey))) {
			java.util.Optional<Path> latest = cache.latestVersionPath(serverKey);

			if (latest.isPresent()) {
				try {
					manifest = new DiffManifest(cache.readMeta(serverKey).map(meta -> meta.baseSha1).orElse(null),
						cache.readMeta(serverKey).map(meta -> meta.latestSha1).orElse(null),
						org.example.ronin.serverpackcache.OverlayBuilder.diff(cache.basePath(serverKey), latest.get()).entries());
				} catch (Exception e) {
					org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to compute diff", e);
				}
			}
		}

		allEntries.clear();
		selectedPaths.clear();

		if (manifest != null) {
			allEntries.addAll(manifest.entries());
			List<String> applied = cache.readMeta(serverKey).map(meta -> meta.appliedPaths).orElse(null);

			for (ServerPackCache.DiffEntry entry : allEntries) {
				selectedPaths.add(applied != null && !applied.contains(entry.path()) ? "" : entry.path());
			}

			selectedPaths.remove("");
		}

		applyFilter();
		listHeight = height - LIST_Y - 70;

		addDrawableChild(ButtonWidget.builder(Text.literal("Категория: " + CATEGORIES[categoryIndex]), button -> {
			categoryIndex = (categoryIndex + 1) % CATEGORIES.length;
			applyFilter();
			button.setMessage(Text.literal("Категория: " + CATEGORIES[categoryIndex]));
		}).dimensions(LIST_X, LIST_Y - 24, 150, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Выделить всё"), button -> {
			for (int index : visibleIndices) {
				selectedPaths.add(allEntries.get(index).path());
			}
		}).dimensions(width - 360, LIST_Y - 24, 110, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Снять всё"), button -> selectedPaths.clear()).dimensions(width - 240, LIST_Y - 24, 100, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Применить выбранное"), button -> applySelection()).dimensions(width / 2 - 260, height - 30, 180, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Применить всё"), button -> applyAll()).dimensions(width / 2 - 60, height - 30, 120, 20).build());

		addDrawableChild(ButtonWidget.builder(Text.literal("Отмена"), button -> close()).dimensions(width / 2 + 80, height - 30, 100, 20).build());
	}

	private void applyFilter() {
		visibleIndices.clear();
		Predicate<String> matcher = categoryMatcher();

		for (int index = 0; index < allEntries.size(); index++) {
			if (matcher.test(allEntries.get(index).path())) {
				visibleIndices.add(index);
			}
		}

		scrollOffset = 0;
		selectedIndex = visibleIndices.isEmpty() ? -1 : visibleIndices.get(0);
		updatePreview();
	}

	private Predicate<String> categoryMatcher() {
		return switch (categoryIndex) {
			case 1 -> path -> path.contains("textures/block") || path.contains("blockstates");
			case 2 -> path -> path.contains("textures/item");
			case 3 -> path -> path.contains("textures/gui") || path.contains("font");
			case 4 -> path -> path.contains("sounds") || path.contains("sounds.json");
			case 5 -> path -> path.contains("models") || path.contains("textures/entity") || path.contains("textures/particle");
			case 6 -> path -> path.contains("shaders");
			default -> path -> true;
		};
	}

	private void applySelection() {
		if (selectedPaths.isEmpty()) {
			applyAll();
			return;
		}

		try {
			cache.rebuildOverlay(serverKey, selectedPaths);
		} catch (Exception e) {
			org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to rebuild overlay", e);
		}

		ServerPackInterceptor.applyCached(client, serverKey, packId);
		close();
	}

	private void applyAll() {
		try {
			cache.clearOverlay(serverKey);
			cache.promoteVersionToBase(serverKey, packId.toString(), cache.readMeta(serverKey).map(meta -> meta.latestSha1).orElse(null));
		} catch (Exception e) {
			org.example.ronin.serverpackcache.ElinotpohueLogger.LOGGER.warn("Failed to promote version to base", e);
		}

		ServerPackInterceptor.applyCached(client, serverKey, packId);
		close();
	}

	public static String statusLabel(ServerPackCache.DiffEntry entry) {
		return switch (entry.status()) {
			case "added" -> "новый";
			case "removed" -> "удалён";
			default -> categoryOf(entry.path());
		};
	}

	public static String categoryOf(String path) {
		if (path.contains("textures/block") || path.contains("blockstates")) {
			return "Блоки";
		}

		if (path.contains("textures/item")) {
			return "Предметы";
		}

		if (path.contains("textures/gui") || path.contains("font")) {
			return "GUI";
		}

		if (path.contains("sounds") || path.contains("sounds.json")) {
			return "Звуки";
		}

		if (path.contains("models") || path.contains("textures/entity") || path.contains("textures/particle")) {
			return "Модели";
		}

		if (path.contains("shaders")) {
			return "Шейдеры";
		}

		return "Прочее";
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, "Обновление серверного пака: " + allEntries.size() + " изменённых файлов", width / 2, 15, UiHelper.HEADER_COLOR);
		context.drawCenteredTextWithShadow(textRenderer, "Выбранное применится поверх старого пака; клик по [x] — выбор файла, по названию — предпросмотр", width / 2, 28, UiHelper.DIM_TEXT_COLOR);

		int listWidth = width / 2 - LIST_X - 10;
		UiHelper.drawPanel(context, LIST_X, LIST_Y, listWidth, listHeight);

		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, visibleIndices.size() - visibleRows);
		scrollOffset = Math.min(scrollOffset, maxOffset);

		for (int row = 0; row < visibleRows; row++) {
			int listIndex = scrollOffset + row;

			if (listIndex >= visibleIndices.size()) {
				break;
			}

			int index = visibleIndices.get(listIndex);
			ServerPackCache.DiffEntry entry = allEntries.get(index);
			int y = LIST_Y + row * ROW_HEIGHT;
			boolean hovered = UiHelper.inRect(mouseX, mouseY, LIST_X, y, listWidth, ROW_HEIGHT);
			int background = index == selectedIndex ? UiHelper.SELECTED_ROW_COLOR : hovered ? UiHelper.ROW_COLOR : 0;
			context.fill(LIST_X + 1, y + 1, LIST_X + listWidth - 1, y + ROW_HEIGHT - 1, background);

			boolean checked = selectedPaths.contains(entry.path());
			context.drawTextWithShadow(textRenderer, checked ? "[x]" : "[ ]", LIST_X + 6, y + 5, checked ? 0xFF80FF80 : UiHelper.DIM_TEXT_COLOR);
			String label = trim(entry.path(), listWidth - 110);
			int color = switch (entry.status()) {
				case "added" -> 0xFF80C0FF;
				case "removed" -> 0xFFFF8080;
				default -> UiHelper.TEXT_COLOR;
			};
			context.drawTextWithShadow(textRenderer, label, LIST_X + 40, y + 5, color);
			context.drawTextWithShadow(textRenderer, statusLabel(entry), LIST_X + listWidth - 62, y + 5, UiHelper.DIM_TEXT_COLOR);
		}

		renderPreviewPanel(context, LIST_X + listWidth + 10, LIST_Y, width - LIST_X - (LIST_X + listWidth + 20), listHeight);
	}

	private void renderPreviewPanel(DrawContext context, int x, int y, int panelWidth, int panelHeight) {
		UiHelper.drawPanel(context, x, y, panelWidth, panelHeight);

		if (selectedIndex < 0 || selectedIndex >= allEntries.size()) {
			context.drawTextWithShadow(textRenderer, "Выберите файл для предпросмотра", x + 8, y + 8, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		ServerPackCache.DiffEntry entry = allEntries.get(selectedIndex);
		context.drawTextWithShadow(textRenderer, trim(entry.path(), panelWidth - 16), x + 8, y + 8, UiHelper.TEXT_COLOR);

		if (entry.status().equals("removed")) {
			context.drawTextWithShadow(textRenderer, "Файл удалён в новой версии — применится при полном обновлении", x + 8, y + 26, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		if (!entry.path().endsWith(".png") || entry.status().equals("added")) {
			context.drawTextWithShadow(textRenderer, entry.status().equals("added") ? "Новый файл" : "Предпросмотр доступен для изображений", x + 8, y + 26, UiHelper.DIM_TEXT_COLOR);
			return;
		}

		context.drawTextWithShadow(textRenderer, "Было", x + 12, y + 28, UiHelper.DIM_TEXT_COLOR);
		context.drawTextWithShadow(textRenderer, "Стало", x + panelWidth / 2 + 4, y + 28, UiHelper.DIM_TEXT_COLOR);
		drawCheckerboard(context, x + 12, y + 42, PREVIEW_SIZE * PREVIEW_SCALE, PREVIEW_SIZE * PREVIEW_SCALE / 2);
		drawCheckerboard(context, x + panelWidth / 2 + 4, y + 42, PREVIEW_SIZE * PREVIEW_SCALE, PREVIEW_SIZE * PREVIEW_SCALE / 2);

		if (oldTexture != null) {
			context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, Identifier.of("elinotpohue", "diff/old"),
				x + 12, y + 42, 0.0f, 0.0f, oldWidth * PREVIEW_SCALE, oldHeight * PREVIEW_SCALE, oldWidth * PREVIEW_SCALE, oldHeight * PREVIEW_SCALE);
		}

		if (newTexture != null) {
			context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, Identifier.of("elinotpohue", "diff/new"),
				x + panelWidth / 2 + 4, y + 42, 0.0f, 0.0f, newWidth * PREVIEW_SCALE, newHeight * PREVIEW_SCALE, newWidth * PREVIEW_SCALE, newHeight * PREVIEW_SCALE);
		}
	}

	private void drawCheckerboard(DrawContext context, int x, int y, int width, int height) {
		for (int cy = 0; cy * 8 < height; cy++) {
			for (int cx = 0; cx * 8 < width; cx++) {
				int color = (cx + cy) % 2 == 0 ? 0xFF404048 : 0xFF505058;
				context.fill(x + cx * 8, y + cy * 8, Math.min(x + cx * 8 + 8, x + width), Math.min(y + cy * 8 + 8, y + height), color);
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

	private void updatePreview() {
		releaseTextures();

		if (selectedIndex < 0 || selectedIndex >= allEntries.size()) {
			return;
		}

		ServerPackCache.DiffEntry entry = allEntries.get(selectedIndex);

		if (!entry.path().endsWith(".png") || entry.status().equals("added")) {
			return;
		}

		byte[] oldBytes = readFromZip(cache.basePath(serverKey), entry.path()).orElse(null);
		byte[] newBytes = cache.latestVersionPath(serverKey).flatMap(path -> readFromZip(path, entry.path())).orElse(null);

		if (oldBytes != null) {
			NativeImage image = readImage(oldBytes);

			if (image != null) {
				oldTexture = new NativeImageBackedTexture(() -> "elinotpohue/diff", image);
				oldTexture.upload();
				oldWidth = image.getWidth();
				oldHeight = image.getHeight();
				Identifier id = Identifier.of("elinotpohue", "diff/old");
				client.getTextureManager().registerTexture(id, oldTexture);
				managedTextures.add(id);
			}
		}

		if (newBytes != null) {
			NativeImage image = readImage(newBytes);

			if (image != null) {
				newTexture = new NativeImageBackedTexture(() -> "elinotpohue/diff", image);
				newTexture.upload();
				newWidth = image.getWidth();
				newHeight = image.getHeight();
				Identifier id = Identifier.of("elinotpohue", "diff/new");
				client.getTextureManager().registerTexture(id, newTexture);
				managedTextures.add(id);
			}
		}
	}

	private NativeImage readImage(byte[] bytes) {
		try {
			return NativeImage.read(new ByteArrayInputStream(bytes));
		} catch (Exception e) {
			return null;
		}
	}

	private java.util.Optional<byte[]> readFromZip(java.nio.file.Path zip, String path) {
		if (zip == null || !java.nio.file.Files.isRegularFile(zip)) {
			return java.util.Optional.empty();
		}

		try (java.util.zip.ZipFile file = new java.util.zip.ZipFile(zip.toFile())) {
			java.util.zip.ZipEntry entry = file.getEntry(path);

			if (entry == null) {
				return java.util.Optional.empty();
			}

			return java.util.Optional.of(file.getInputStream(entry).readAllBytes());
		} catch (Exception e) {
			return java.util.Optional.empty();
		}
	}

	private void releaseTextures() {
		for (Identifier id : managedTextures) {
			client.getTextureManager().destroyTexture(id);
		}

		managedTextures.clear();
		oldTexture = null;
		newTexture = null;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
		int listWidth = width / 2 - LIST_X - 10;
		int visibleRows = listHeight / ROW_HEIGHT;

		for (int row = 0; row < visibleRows; row++) {
			int listIndex = scrollOffset + row;

			if (listIndex >= visibleIndices.size()) {
				break;
			}

			int y = LIST_Y + row * ROW_HEIGHT;

			if (UiHelper.inRect(click.x(), click.y(), LIST_X, y, listWidth, ROW_HEIGHT)) {
				int index = visibleIndices.get(listIndex);
				String path = allEntries.get(index).path();

				if (click.x() < LIST_X + 36) {
					if (selectedPaths.contains(path)) {
						selectedPaths.remove(path);
					} else {
						selectedPaths.add(path);
					}
				} else {
					selectedIndex = index;
					updatePreview();
				}

				return true;
			}
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int visibleRows = listHeight / ROW_HEIGHT;
		int maxOffset = Math.max(0, visibleIndices.size() - visibleRows);
		scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset - (int) Math.signum(vertical)));
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public void close() {
		releaseTextures();
		client.setScreen(parent);
	}

	@Override
	public void removed() {
		releaseTextures();
		super.removed();
	}
}
