package org.example.ronin.serverpackcache.relay;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.ConcurrentHashMap;
import org.example.ronin.serverpackcache.ElinotpohueLogger;

/**
 * P2P transport manager, "manual exchange" scheme (no third-party servers
 * except public STUN for address discovery):
 *
 * 1. Each side opens one UDP socket and learns its public ip:port via STUN.
 * 2. The players copy-paste each other's code (ip:port) into the relay screen.
 * 3. Both sides punch: bursts of small UDP packets toward the peer's public
 *    endpoint open the NAT mappings; the first valid packet in each direction
 *    establishes the link.
 * 4. Traffic then runs over {@link UdpFrameLink} — the same NBT frames as the
 *    TCP relay.
 *
 * All inbound datagrams are handled by a single receive loop; punching only
 * sends. Works when at least one side is not behind a symmetric NAT (CGNAT on
 * BOTH sides is the only case that cannot be punched).
 */
public final class P2pManager {
	static final byte TYPE_PUNCH = 0x50;
	static final byte TYPE_DATA = 0x44;
	static final byte TYPE_ACK = 0x41;

	private static volatile DatagramSocket socket;
	private static volatile InetSocketAddress publicEndpoint;
	private static volatile boolean running = false;
	private static volatile boolean hubMode = false;
	private static final ConcurrentHashMap<InetSocketAddress, UdpFrameLink> links = new ConcurrentHashMap<>();
	private static volatile java.util.function.Consumer<UdpFrameLink> onLinkUp;

	private P2pManager() {
	}

	public static boolean running() {
		return running;
	}

	public static String publicAddress() {
		InetSocketAddress endpoint = publicEndpoint;
		return endpoint != null ? endpoint.getAddress().getHostAddress() + ":" + endpoint.getPort() : null;
	}

	public static synchronized void shutdown() {
		running = false;
		hubMode = false;
		publicEndpoint = null;

		for (UdpFrameLink link : links.values()) {
			link.kill();
		}

		links.clear();

		DatagramSocket current = socket;

		if (current != null) {
			current.close();
			socket = null;
		}
	}

	/**
	 * Opens (or reuses) the shared P2P socket and discovers the public endpoint.
	 *
	 * @param preferredPort local bind port, 0 = ephemeral
	 * @return public "ip:port" code, or null on failure
	 */
	public static synchronized String open(int preferredPort, boolean hub) {
		shutdown();

		try {
			DatagramSocket created = new DatagramSocket(null);
			created.setReuseAddress(true);
			created.bind(new InetSocketAddress(InetAddress.getByName("0.0.0.0"),
				preferredPort > 0 ? preferredPort : 0));
			created.setReceiveBufferSize(1 << 18);
			socket = created;
			hubMode = hub;
			running = true;

			InetSocketAddress mapped = StunClient.query(created);

			if (mapped == null) {
				created.close();
				socket = null;
				running = false;
				return null;
			}

			publicEndpoint = mapped;
			startReceiveLoop();
			return mapped.getAddress().getHostAddress() + ":" + mapped.getPort();
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("P2P socket open failed", e);
			running = false;
			return null;
		}
	}

	public static void setOnLinkUp(java.util.function.Consumer<UdpFrameLink> callback) {
		onLinkUp = callback;
	}

	/** Sends punch bursts toward the peer until the deadline (or forever while running). */
	public static void beginPunch(InetSocketAddress target, int seconds) {
		Thread puncher = new Thread(() -> {
			DatagramSocket current = socket;
			long deadline = System.currentTimeMillis() + seconds * 1000L;
			byte[] punch = {TYPE_PUNCH, 0x45, 0x0F, 0x02, 0x11};

			while (running && current != null && !current.isClosed()
				&& (seconds <= 0 || System.currentTimeMillis() < deadline)) {
				try {
					current.send(new DatagramPacket(punch, punch.length, target));
				} catch (Exception e) {
					return;
				}

				try {
					Thread.sleep(150);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "Elinotpohue-P2pPunch");
		puncher.setDaemon(true);
		puncher.start();
	}

	/** Waits until a link to the given endpoint exists (established by the receive loop). */
	public static UdpFrameLink awaitLink(InetSocketAddress target, int seconds) {
		long deadline = System.currentTimeMillis() + seconds * 1000L;

		while (running && System.currentTimeMillis() < deadline) {
			UdpFrameLink link = links.get(target);

			if (link != null && link.alive()) {
				return link;
			}

			try {
				Thread.sleep(200);
			} catch (InterruptedException e) {
				return null;
			}
		}

		return null;
	}

	public static InetSocketAddress parseCode(String code) {
		try {
			String cleaned = code.trim().split("#")[0].trim();
			int colon = cleaned.lastIndexOf(':');

			if (colon <= 0) {
				return null;
			}

			String host = cleaned.substring(0, colon).trim();
			int port = Integer.parseInt(cleaned.substring(colon + 1).trim());

			if (port <= 0 || port > 65535) {
				return null;
			}

			return new InetSocketAddress(InetAddress.getByName(host), port);
		} catch (Exception e) {
			return null;
		}
	}

	public static UdpFrameLink linkFor(InetSocketAddress remote) {
		DatagramSocket current = socket;
		return links.computeIfAbsent(remote, address ->
			new UdpFrameLink(current, address, address.getAddress().getHostAddress() + ":" + address.getPort()));
	}

	private static void startReceiveLoop() {
		Thread loop = new Thread(P2pManager::receiveLoop, "Elinotpohue-P2pReceive");
		loop.setDaemon(true);
		loop.start();
	}

	private static void receiveLoop() {
		DatagramSocket current = socket;
		byte[] buffer = new byte[2048];
		DatagramPacket packet = new DatagramPacket(buffer, buffer.length);

		while (running && current != null && !current.isClosed()) {
			try {
				current.setSoTimeout(500);
				current.receive(packet);
			} catch (java.net.SocketTimeoutException e) {
				continue;
			} catch (Exception e) {
				if (running) {
					continue;
				}

				break;
			}

			InetSocketAddress from = new InetSocketAddress(packet.getAddress(), packet.getPort());
			byte[] data = java.util.Arrays.copyOfRange(packet.getData(), packet.getOffset(),
				packet.getOffset() + packet.getLength());

			if (data.length >= 5 && data[0] == TYPE_PUNCH) {
				byte[] reply = {TYPE_PUNCH, 0x45, 0x0F, 0x02, 0x11};
				sendRaw(current, from, reply);

				UdpFrameLink link = linkFor(from);

				if (link.reader == null) {
					link.startReader();

					if (hubMode) {
						notifyUp(link);
					}
				}

				continue;
			}

			UdpFrameLink link = linkFor(from);

			if (link.reader == null) {
				link.startReader();

				if (hubMode) {
					notifyUp(link);
				}
			}

			link.onRawPacket(data, data.length);
		}
	}

	private static void notifyUp(UdpFrameLink link) {
		java.util.function.Consumer<UdpFrameLink> callback = onLinkUp;

		if (callback != null) {
			try {
				callback.accept(link);
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("P2P link callback failed", e);
			}
		}
	}

	static void sendRaw(DatagramSocket target, InetSocketAddress remote, byte[] data) {
		try {
			target.send(new DatagramPacket(data, data.length, remote));
		} catch (Exception ignored) {
		}
	}
}
