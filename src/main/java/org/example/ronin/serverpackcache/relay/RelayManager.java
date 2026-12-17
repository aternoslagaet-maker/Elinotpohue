package org.example.ronin.serverpackcache.relay;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.NbtOps;
import org.example.ronin.serverpackcache.ModConfig;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Client-to-client relay in the style of PlayerRelay: one player hosts a tiny
 * TCP server inside their game, friends connect directly to its address, and
 * status/inventory snapshots travel between clients only. The Minecraft server
 * is never involved and needs no server-side mod.
 */
public final class RelayManager {
	public enum Mode { OFF, HOSTING, CONNECTED, P2P_HOSTING }

	/** Transport-independent frame channel (TCP socket or punched UDP link). */
	public interface Link {
		void send(NbtCompound frame);

		NbtCompound read() throws IOException;

		void kill();

		boolean alive();

		String label();
	}

	private static final int FRAME_LIMIT = 1024 * 1024;

	private static volatile Mode mode = Mode.OFF;
	private static volatile String statusMessage = "Реле выключено";
	private static volatile boolean hasError = false;
	private static final List<Link> clients = new CopyOnWriteArrayList<>();
	private static volatile Link upstream;
	private static volatile ServerSocket serverSocket;
	private static volatile boolean running = false;

	private RelayManager() {
	}

	public static class Conn implements Link {
		public final Socket socket;
		private final DataInputStream in;
		private final DataOutputStream out;
		public final String label;

		Conn(Socket socket, String label) throws IOException {
			this.socket = socket;
			this.in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
			this.out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
			this.label = label;
		}

		@Override
		public synchronized void send(NbtCompound frame) {
			if (!socket.isConnected() || socket.isClosed()) {
				return;
			}

			try {
				ByteArrayOutputStream buffer = new ByteArrayOutputStream(2048);
				NbtIo.writeCompressed(frame, buffer);
				out.writeInt(buffer.size());
				out.write(buffer.toByteArray());
				out.flush();
			} catch (IOException e) {
				kill();
			}
		}

		@Override
		public NbtCompound read() throws IOException {
			int length = in.readInt();

			if (length <= 0 || length > FRAME_LIMIT) {
				throw new IOException("bad frame size " + length);
			}

			byte[] bytes = new byte[length];
			in.readFully(bytes);
			return NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtSizeTracker.ofUnlimitedBytes());
		}

		@Override
		public void kill() {
			try {
				socket.close();
			} catch (IOException ignored) {
			}
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public boolean alive() {
			return socket.isConnected() && !socket.isClosed();
		}
	}

	public static Mode mode() {
		return mode;
	}

	public static String statusMessage() {
		return statusMessage;
	}

	public static boolean hasError() {
		return hasError;
	}

	private static volatile int activePort;

	public static int activePort() {
		return activePort;
	}

	public static synchronized void host(int port) {
		stopInternal();

		ServerSocket server = null;
		int taken = port;
		String problem = "";

		for (int attempt = 0; attempt < 10; attempt++) {
			taken = port + attempt;

			try {
				ServerSocket candidate = new ServerSocket();
				candidate.setReuseAddress(true);
				candidate.bind(new InetSocketAddress(InetAddress.getByName("0.0.0.0"), taken));
				server = candidate;
				break;
			} catch (IOException e) {
				server = null;
				problem = e.getMessage() == null ? "занят" : e.getMessage();
			}
		}

		if (server == null) {
			running = false;
			mode = Mode.OFF;
			hasError = true;
			statusMessage = "Порты " + port + "–" + (port + 9) + " заняты (" + problem
				+ "). Закрой другие окна Minecraft/старый хостинг или освободи порт.";
			return;
		}

		serverSocket = server;
		activePort = taken;
		running = true;
		mode = Mode.HOSTING;
		hasError = false;

		if (taken != port) {
			statusMessage = "Порт " + port + " занят — хостим на " + taken + ". Дай друзьям твой IP:" + taken;
		} else {
			statusMessage = "Хостим на порту " + taken + " — дай друзьям твой IP:" + taken;
		}

		startThreads();
	}

	public static synchronized void connect(String address) {
		stopInternal();

		String host = address.trim();
		int port = ModConfig.get().relayPort;
		int colon = host.lastIndexOf(':');

		if (colon > 0) {
			try {
				port = Integer.parseInt(host.substring(colon + 1).trim());
				host = host.substring(0, colon).trim();
			} catch (NumberFormatException ignored) {
			}
		}

		final String fHost = host;
		final int fPort = port;

		Thread opener = new Thread(() -> {
			try {
				Socket socket = new Socket();
				socket.connect(new InetSocketAddress(fHost, fPort), 8000);
				Conn conn = new Conn(socket, fHost + ":" + fPort);

				synchronized (RelayManager.class) {
					if (!running) {
						conn.kill();
						return;
					}

					upstream = conn;
					running = true;
					mode = Mode.CONNECTED;
					hasError = false;
					statusMessage = "Подключён к " + conn.label;
				}

				conn.send(hello());
				conn.send(snapshot());
				startThreads();
				readLoop(conn);
			} catch (IOException e) {
				synchronized (RelayManager.class) {
					if (running && mode == Mode.CONNECTED) {
						stopInternal();
					}

					hasError = true;
					statusMessage = "Нет связи с " + fHost + ":" + fPort + " — " + connectHint(e);
				}
			}
		}, "Elinotpohue-RelayConnect");

		opener.setDaemon(true);
		opener.start();

		statusMessage = "Подключаемся к " + host + ":" + port + "...";
		hasError = false;
	}

	/** Adapter: a punched UDP link behaving like a relay connection. */
	private static final class UdpLinkConn implements Link {
		private final UdpFrameLink link;

		UdpLinkConn(UdpFrameLink link) {
			this.link = link;
		}

		@Override
		public void send(NbtCompound frame) {
			try {
				link.send(frame);
			} catch (IOException e) {
				link.kill();

				if (upstream == this) {
					hasError = true;
					statusMessage = "P2P-связь потеряна (" + e.getMessage() + ")";
				}
			}
		}

		@Override
		public NbtCompound read() throws IOException {
			return link.read();
		}

		@Override
		public void kill() {
			link.kill();
		}

		@Override
		public boolean alive() {
			return link.alive();
		}

		@Override
		public String label() {
			return "P2P " + link.label();
		}
	}

	/**
	 * P2P hosting: opens the UDP port, learns the public address via STUN and
	 * accepts punched peers as relay clients (no port forwarding needed).
	 */
	public static synchronized void hostP2p(int port) {
		stopInternal();

		String code = P2pManager.open(port, true);

		if (code == null) {
			running = false;
			mode = Mode.OFF;
			hasError = true;
			statusMessage = "P2P: не удалось открыть UDP-порт " + port + " или STUN недоступен. Проверь интернет/брандмауэр.";
			return;
		}

		running = true;
		mode = Mode.P2P_HOSTING;
		hasError = false;
		statusMessage = "P2P: твой код " + code + " — отправь другу, сам введи его код и жми «Соединиться P2P».";
		startThreads();
	}

	/**
	 * P2P connect: punches toward the peer's code. Without an existing P2P
	 * hosting session this client connects upstream; with one, it just punches
	 * back (needed for symmetric NATs on both sides).
	 */
	public static synchronized void connectP2p(String code) {
		InetSocketAddress target = P2pManager.parseCode(code);

		if (target == null) {
			hasError = true;
			statusMessage = "P2P: неверный код «" + code + "», нужен формат ip:порт";
			return;
		}

		if (!P2pManager.running()) {
			String own = P2pManager.open(0, false);

			if (own == null) {
				hasError = true;
				statusMessage = "P2P: не удалось открыть UDP-сокет или STUN недоступен.";
				return;
			}
		}

		boolean hosting = mode == Mode.P2P_HOSTING;
		P2pManager.beginPunch(target, 30);
		statusMessage = "P2P: пробиваю NAT к " + target.getAddress().getHostAddress() + ":" + target.getPort() + "...";
		hasError = false;

		if (hosting) {
			return;
		}

		Thread opener = new Thread(() -> {
			UdpFrameLink link = P2pManager.awaitLink(target, 35);
			final UdpLinkConn conn;

			synchronized (RelayManager.class) {
				if (link == null) {
					if (running && mode == Mode.OFF) {
						P2pManager.shutdown();
					}

					hasError = true;
					statusMessage = "P2P: не удалось пробить NAT за 30 сек. Оба должны нажать «P2P-хостинг» и обменяться кодами; если у обоих серый IP (CGNAT) — только ZeroTier/Hamachi.";
					return;
				}

				if (mode == Mode.P2P_HOSTING) {
					return;
				}

				conn = new UdpLinkConn(link);
				upstream = conn;
				running = true;
				mode = Mode.CONNECTED;
				hasError = false;
				statusMessage = "P2P: подключён к " + conn.label();
			}

			conn.send(hello());
			conn.send(snapshot());
			startThreads();
			readLoop(conn);
		}, "Elinotpohue-P2pConnect");

		opener.setDaemon(true);
		opener.start();
	}

	private static String connectHint(IOException e) {
		String raw = e.getMessage() == null ? "" : e.getMessage().toLowerCase();

		if (raw.contains("refused")) {
			return "ОТКАЗ — на том конце порт никто не слушает. На хосте должно быть нажато «Хостить», Java разрешена в брандмауэре Windows (входящие), а в Porthole порт проброшен именно на этот ПК.";
		}

		if (raw.contains("timed out") || raw.contains("timeout")) {
			return "ТАЙМАУТ — пакеты не доходят. Проверь проброс порта в Porthole (внешний порт = 25900 → этот ПК), брандмауэр, и что IP верный. Если у провайдера серый IP (CGNAT), проброс не поможет — используй ZeroTier/Hamachi.";
		}

		if (raw.contains("unreachable")) {
			return "НЕДОСТИЖИМ — сеть не маршрутизируется. Проверь IP и проброс порта.";
		}

		return "" + e.getMessage();
	}

	public static synchronized void stop() {
		stopInternal();
		statusMessage = "Реле выключено";
		hasError = false;
	}

	private static void stopInternal() {
		running = false;
		mode = Mode.OFF;
		upstream = null;

		ServerSocket server = serverSocket;
		serverSocket = null;

		if (server != null) {
			try {
				server.close();
			} catch (IOException ignored) {
			}
		}

		P2pManager.shutdown();

		for (Link conn : clients) {
			conn.kill();
		}

		clients.clear();
		Link up = upstream;

		if (up != null) {
			up.kill();
		}

		RelayState.clear();
	}

	private static void startThreads() {
		Thread scheduler = new Thread(RelayManager::schedulerLoop, "Elinotpohue-RelayScheduler");
		scheduler.setDaemon(true);
		scheduler.start();

		Thread accept = new Thread(RelayManager::acceptLoop, "Elinotpohue-RelayAccept");
		accept.setDaemon(true);
		accept.start();
	}

	private static void acceptLoop() {
		ServerSocket server = serverSocket;

		while (running && mode == Mode.HOSTING && server != null && !server.isClosed()) {
			try {
				Socket socket = server.accept();
				socket.setTcpNoDelay(true);
				Conn conn = new Conn(socket, socket.getRemoteSocketAddress().toString());
				clients.add(conn);
				conn.send(hello());
				conn.send(snapshot());

				Thread reader = new Thread(() -> readLoop(conn), "Elinotpohue-RelayRead");
				reader.setDaemon(true);
				reader.start();
			} catch (IOException e) {
				if (running) {
					sleep(200);
				}
			}
		}
	}

	private static void readLoop(Link conn) {
		while (running && conn.alive()) {
			NbtCompound frame;

			try {
				frame = conn.read();
			} catch (IOException e) {
				break;
			}

			RelayState.apply(parse(frame));
			spread(conn, frame);
		}

		clients.remove(conn);

		if (upstream == conn) {
			upstream = null;

			synchronized (RelayManager.class) {
				if (running && mode == Mode.CONNECTED) {
					stopInternal();
					hasError = true;
					statusMessage = "Хост отключился";
				}
			}
		}
	}

	private static void spread(Link from, NbtCompound frame) {
		if (frame == null) {
			return;
		}

		for (Link conn : clients) {
			if (conn != from && conn.alive()) {
				conn.send(frame);
			}
		}
	}

	private static void schedulerLoop() {
		while (running) {
			sleep(1000);

			if (!running) {
				break;
			}

			RelayState.prune();

			NbtCompound snap = snapshot();

			if (mode == Mode.HOSTING || mode == Mode.P2P_HOSTING) {
				spread(null, snap);
			} else if (mode == Mode.CONNECTED) {
				Link up = upstream;

				if (up != null) {
					up.send(snap);
				}
			}
		}
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static NbtCompound hello() {
		NbtCompound frame = snapshot();
		frame.putString("t", "hello");
		return frame;
	}

	private static NbtCompound snapshot() {
		NbtCompound frame = new NbtCompound();
		MinecraftClient client = MinecraftClient.getInstance();

		frame.putString("t", "status");

		if (client.player == null || client.world == null) {
			frame.putString("n", "??");
			return frame;
		}

		frame.putString("n", client.player.getName().getString());
		frame.putString("u", client.player.getUuid().toString());
		frame.putString("dim", client.world.getRegistryKey().getValue().toString());
		frame.putDouble("x", client.player.getX());
		frame.putDouble("y", client.player.getY());
		frame.putDouble("z", client.player.getZ());
		frame.putFloat("hp", client.player.getHealth());
		frame.putInt("food", client.player.getHungerManager().getFoodLevel());
		frame.putInt("xp", client.player.experienceLevel);

		PlayerListEntry entry = client.getNetworkHandler() != null
			? client.getNetworkHandler().getPlayerListEntry(client.player.getUuid())
			: null;
		frame.putString("gm", entry != null ? entry.getGameMode().getId() : "?");

		ModConfig config = ModConfig.get();
		frame.putBoolean("invOn", config.relayShareInventory);
		frame.putBoolean("echOn", config.relayShareEnderChest);

		if (config.relayShareInventory) {
			frame.put("inv", encodeSlots(collectInventory(client.player)));
		}

		if (config.relayShareEnderChest) {
			frame.put("ech", encodeSlots(collectEnderChest(client.player)));
		}

		return frame;
	}

	private static ItemStack[] collectInventory(net.minecraft.entity.player.PlayerEntity player) {
		ItemStack[] slots = new ItemStack[41];
		var inventory = player.getInventory();

		for (int i = 0; i < 36; i++) {
			slots[i] = inventory.getStack(i);
		}

		slots[36] = player.getEquippedStack(net.minecraft.entity.EquipmentSlot.HEAD);
		slots[37] = player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST);
		slots[38] = player.getEquippedStack(net.minecraft.entity.EquipmentSlot.LEGS);
		slots[39] = player.getEquippedStack(net.minecraft.entity.EquipmentSlot.FEET);
		slots[40] = player.getStackInHand(net.minecraft.util.Hand.OFF_HAND);
		return slots;
	}

	private static ItemStack[] collectEnderChest(net.minecraft.entity.player.PlayerEntity player) {
		ItemStack[] slots = new ItemStack[27];
		var chest = player.getEnderChestInventory();

		for (int i = 0; i < 27; i++) {
			slots[i] = chest.getStack(i);
		}

		return slots;
	}

	private static NbtList encodeSlots(ItemStack[] slots) {
		NbtList list = new NbtList();

		for (int i = 0; i < slots.length; i++) {
			ItemStack stack = slots[i];

			if (stack == null || stack.isEmpty()) {
				continue;
			}

			try {
				var result = ItemStack.CODEC.encodeStart(
					MinecraftClient.getInstance().world.getRegistryManager().getOps(NbtOps.INSTANCE),
					stack
				).result();

				if (result.isPresent() && result.get() instanceof NbtCompound encoded) {
					encoded.putInt("s", i);
					list.add(encoded);
				}
			} catch (Exception ignored) {
			}
		}

		return list;
	}

	private static RelayState.PlayerInfo parse(NbtCompound frame) {
		RelayState.PlayerInfo info = new RelayState.PlayerInfo();

		if (frame == null) {
			return info;
		}

		info.name = frame.getString("n", "");
		info.uuid = frame.getString("u", "");
		info.dimension = frame.getString("dim", "");
		info.x = frame.getDouble("x", 0.0);
		info.y = frame.getDouble("y", 0.0);
		info.z = frame.getDouble("z", 0.0);
		info.health = frame.getFloat("hp", 20.0F);
		info.food = frame.getInt("food", 20);
		info.xpLevel = frame.getInt("xp", 0);
		info.gamemode = frame.getString("gm", "?");
		info.echestShared = frame.getBoolean("echOn", false);

		fillSlots(info.inv, frame.getListOrEmpty("inv"));

		if (info.echestShared) {
			fillSlots(info.echest, frame.getListOrEmpty("ech"));
		} else {
			info.echest = new ItemStack[27];
		}

		return info;
	}

	private static void fillSlots(ItemStack[] slots, NbtList list) {
		for (int i = 0; i < slots.length; i++) {
			slots[i] = ItemStack.EMPTY;
		}

		for (int i = 0; i < list.size(); i++) {
			if (!(list.get(i) instanceof NbtCompound entry)) {
				continue;
			}

			int slot = Math.min(Math.max(entry.getInt("s", 0), 0), slots.length - 1);
			entry.remove("s");

			try {
				var result = ItemStack.CODEC.parse(
					MinecraftClient.getInstance().world.getRegistryManager().getOps(NbtOps.INSTANCE),
					entry
				).result();
				slots[slot] = result.orElse(ItemStack.EMPTY);
			} catch (Exception ignored) {
				slots[slot] = ItemStack.EMPTY;
			}
		}
	}

	public static String connectionInfo() {
		return switch (mode) {
			case HOSTING -> "Хостим: порт " + activePort + ", подключено: " + clients.size();
			case CONNECTED -> "Подключён: " + (upstream != null ? upstream.label() : "?");
			case P2P_HOSTING -> "P2P-хостим: " + P2pManager.publicAddress() + ", подключено: " + clients.size();
			case OFF -> "Выключено";
		};
	}
}
