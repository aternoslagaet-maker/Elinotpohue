package org.example.ronin.serverpackcache.relay;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;

/**
 * Minimal STUN (RFC 5389) client: sends a Binding Request through the given
 * socket and reads back XOR-MAPPED-ADDRESS, i.e. the public ip:port the NAT
 * assigned to that socket. No external libraries.
 */
public final class StunClient {
	private static final int MAGIC = 0x2112A44B;
	private static final String[] SERVERS = {
		"stun.l.google.com:19302",
		"stun1.l.google.com:19302",
		"stun.jami.net:3478",
		"stun.cloudflare.com:3478"
	};

	private StunClient() {
	}

	/**
	 * Returns the public endpoint of the socket, or null when every server
	 * failed (offline, hard firewall).
	 */
	public static InetSocketAddress query(DatagramSocket socket) {
		for (String server : SERVERS) {
			InetSocketAddress result = queryOne(socket, server);

			if (result != null) {
				return result;
			}
		}

		return null;
	}

	private static InetSocketAddress queryOne(DatagramSocket socket, String server) {
		try {
			String host = server.substring(0, server.indexOf(':'));
			int port = Integer.parseInt(server.substring(server.indexOf(':') + 1));
			InetSocketAddress target = new InetSocketAddress(InetAddress.getByName(host), port);

			byte[] request = new byte[20];
			request[0] = 0x00;
			request[1] = 0x01;

			byte[] transactionId = new byte[12];
			new SecureRandom().nextBytes(transactionId);
			System.arraycopy(transactionId, 0, request, 8, 12);

			byte[] buffer = new byte[256];
			DatagramPacket packet = new DatagramPacket(buffer, buffer.length);

			for (int attempt = 0; attempt < 3; attempt++) {
				socket.send(new DatagramPacket(request, request.length, target));
				socket.setSoTimeout(1500);

				try {
					socket.receive(packet);
				} catch (SocketTimeoutException e) {
					continue;
				}

				return parseResponse(packet, transactionId);
			}
		} catch (Exception ignored) {
		}

		return null;
	}

	private static InetSocketAddress parseResponse(DatagramPacket packet, byte[] transactionId) {
		byte[] data = packet.getData();
		int length = packet.getLength();

		if (length < 20) {
			return null;
		}

		int type = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);

		if (type != 0x0101) {
			return null;
		}

		for (int i = 8; i < 12; i++) {
			if (data[i] != transactionId[i - 8]) {
				return null;
			}
		}

		int messageLength = ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);
		int pos = 20;
		int end = Math.min(20 + messageLength, length);

		while (pos + 4 <= end) {
			int attribute = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
			int size = ((data[pos + 2] & 0xFF) << 8) | (data[pos + 3] & 0xFF);

			if (attribute == 0x0020 && size >= 8) {
				int port = ((data[pos + 6] & 0xFF) << 8) | (data[pos + 7] & 0xFF);
				port ^= (MAGIC >>> 16);

				byte[] address = new byte[4];

				for (int i = 0; i < 4; i++) {
					address[i] = (byte) ((data[pos + 8 + i] & 0xFF) ^ (MAGIC >>> (24 - 8 * i)));
				}

				try {
					return new InetSocketAddress(InetAddress.getByAddress(address), port);
				} catch (Exception ignored) {
					return null;
				}
			}

			if (attribute == 0x0001 && size >= 8) {
				int port = ((data[pos + 6] & 0xFF) << 8) | (data[pos + 7] & 0xFF);
				byte[] address = new byte[4];
				System.arraycopy(data, pos + 8, address, 0, 4);

				try {
					return new InetSocketAddress(InetAddress.getByAddress(address), port);
				} catch (Exception ignored) {
					return null;
				}
			}

			pos += 4 + ((size + 3) & ~3);
		}

		return null;
	}
}
