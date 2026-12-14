package org.example.ronin.serverpackcache;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PvpPredictor {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Pattern startPattern;

	private static String targetPlayer = "";
	private static long startedAtTick = -1;
	private static String lastTriggerMessage = "";

	private PvpPredictor() {
	}

	public static void init() {
		reloadPattern();
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> onChat(message));
	}

	public static void reloadPattern() {
		String regex = ModConfig.get().pvpStartPattern;
		startPattern = regex == null || regex.isBlank() ? null : Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
	}

	private static void onChat(Text message) {
		if (startPattern == null) {
			return;
		}

		String plain = message.getString();
		Matcher matcher = startPattern.matcher(plain);

		if (!matcher.find()) {
			return;
		}

		targetPlayer = matcher.groupCount() >= 1 ? matcher.group(matcher.groupCount()) : "";
		lastTriggerMessage = plain;
		startedAtTick = MinecraftClient.getInstance() != null && MinecraftClient.getInstance().world != null
			? MinecraftClient.getInstance().world.getTime()
			: -1;

		ElinotpohueLogger.LOGGER.info("PvP predictor triggered by chat: {}", plain);
	}

	public static boolean isActive() {
		return startedAtTick >= 0;
	}

	public static String getTargetPlayer() {
		return targetPlayer;
	}

	public static long getTicksSinceStart() {
		return startedAtTick >= 0 && MinecraftClient.getInstance().world != null
			? MinecraftClient.getInstance().world.getTime() - startedAtTick
			: 0;
	}

	public static String getTriggerMessage() {
		return lastTriggerMessage;
	}

	public static void reset() {
		targetPlayer = "";
		startedAtTick = -1;
		lastTriggerMessage = "";
	}

	public static void exportTemplate() {
		try {
			Path file = FabricLoader.getInstance().getConfigDir()
				.resolve(ModConfig.CONFIG_DIR_NAME)
				.resolve("pvp_predictor_readme.txt");
			Files.createDirectories(file.getParent());
			String text = """
				PvP-прогноз (5.4): сейчас активируется по сообщению в чате.

				1. Пришли сообщение, которое сервер пишет при начале PvP (точно как в чате).
				2. Я впишу его в pvpStartPattern в config/elinotpohue.json (регулярное выражение).
				3. Если в сообщении есть имя игрока — возьми его в круглые скобки в шаблоне,
				   тогда мод запомнит противника: пример: .*начал бой с (.+)!.*

				Текущий шаблон хранится в config/elinotpohue.json → pvpStartPattern.
				""";
			try (Writer writer = Files.newBufferedWriter(file)) {
				writer.write(text);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to write pvp predictor readme", e);
		}
	}
}
