package org.example.ronin.serverpackcache.relay;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import org.example.ronin.serverpackcache.ElinotpohueLogger;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Reliable ordered NBT-frame channel over one UDP path (a hole-punched NAT
 * mapping). Frames are the same compressed-NBT blobs the TCP relay uses, split
 * into small datagrams; delivery is stop-and-wait with retransmission, which
 * is plenty for one inventory snapshot per second.
 *
 * Raw datagrams are sent through the shared {@link P2pManager} socket and raw
 * packets for this remote are forwarded here by the manager's receive loop.
 */
public final class UdpFrameLink {
	private static final int DATAGRAM_LIMIT = 1000;
	private static final int ACK_TIMEOUT_MS = 500;
	private static final int MAX_RETRIES = 20;

	private final DatagramSocket socket;
	private final InetSocketAddress remote;
	private final String label;
	private volatile boolean alive = true;
	private int nextSeq = 0;
	private final ConcurrentHashMap<Integer, Reassembly> reassembling = new ConcurrentHashMap<>();
	private final BlockingQueue<NbtCompound> incoming = new ArrayBlockingQueue<>(64);
	Thread reader;

	UdpFrameLink(DatagramSocket socket, InetSocketAddress remote, String label) {
		this.socket = socket;
		this.remote = remote;
		this.label = label;
	}

	public String label() {
		return label;
	}

	public boolean alive() {
		return alive && socket != null && !socket.isClosed();
	}

	public void kill() {
		alive = false;

		if (reader != null) {
			reader.interrupt();
		}
	}

	private void readLoop() {
		while (alive) {
			try {
				Thread.sleep(200);
			} catch (InterruptedException e) {
				break;
			}
		}
	}

	void startReader() {
		reader = new Thread(this::readLoop, "Elinotpohue-P2pRead-" + remote.getPort());
		reader.setDaemon(true);
		reader.start();
	}

	/** Handles one raw datagram that belongs to this remote. */
	void onRawPacket(byte[] data, int length) {
		if (!alive || length < 1) {
			return;
		}

		byte type = data[0];

		if (type == P2pManager.TYPE_ACK && length >= 5) {
			int seq = ((data[1] & 0xFF) << 24) | ((data[2] & 0xFF) << 16) | ((data[3] & 0xFF) << 8) | (data[4] & 0xFF);
			Sender current = sending;

			if (current != null && current.seq == seq) {
				current.acked = true;
			}

			return;
		}

		if (type != P2pManager.TYPE_DATA || length < 10) {
			return;
		}

		int seq = ((data[1] & 0xFF) << 24) | ((data[2] & 0xFF) << 16) | ((data[3] & 0xFF) << 8) | (data[4] & 0xFF);
		int fragIdx = ((data[5] & 0xFF) << 8) | (data[6] & 0xFF);
		int fragCount = ((data[7] & 0xFF) << 8) | (data[8] & 0xFF);

		if (fragIdx < 0 || fragCount <= 0 || fragIdx >= fragCount) {
			return;
		}

		Reassembly state = reassembling.computeIfAbsent(seq, s -> new Reassembly(fragCount));
		state.chunks[fragIdx] = java.util.Arrays.copyOfRange(data, 9, length);
		state.received++;

		if (state.received == fragCount) {
			reassembling.remove(seq);

			try {
				ByteArrayOutputStream all = new ByteArrayOutputStream();

				for (byte[] chunk : state.chunks) {
					all.write(chunk);
				}

				NbtCompound frame = NbtIo.readCompressed(new ByteArrayInputStream(all.toByteArray()),
					NbtSizeTracker.ofUnlimitedBytes());

				if (!incoming.offer(frame)) {
					incoming.poll();
					incoming.offer(frame);
				}
			} catch (IOException e) {
				ElinotpohueLogger.LOGGER.warn("P2P: failed to decode frame from {}", remote, e);
			}
		}

		byte[] ack = new byte[5];
		ack[0] = P2pManager.TYPE_ACK;
		ack[1] = (byte) (seq >> 24);
		ack[2] = (byte) (seq >> 16);
		ack[3] = (byte) (seq >> 8);
		ack[4] = (byte) seq;
		P2pManager.sendRaw(socket, remote, ack);
	}

	private static final class Reassembly {
		final byte[][] chunks;
		int received;

		Reassembly(int count) {
			this.chunks = new byte[count][];
		}
	}

	private static final class Sender {
		final int seq;
		volatile boolean acked;

		Sender(int seq) {
			this.seq = seq;
		}
	}

	private volatile Sender sending;

	public void send(NbtCompound frame) throws IOException {
		if (!alive) {
			throw new IOException("link closed");
		}

		ByteArrayOutputStream buffer = new ByteArrayOutputStream(2048);
		NbtIo.writeCompressed(frame, buffer);
		byte[] payload = buffer.toByteArray();

		int fragCount = Math.max(1, (payload.length + DATAGRAM_LIMIT - 1) / DATAGRAM_LIMIT);

		if (fragCount > 60000) {
			throw new IOException("frame too large");
		}

		int seq = nextSeq++;

		synchronized (this) {
			Sender sender = new Sender(seq);
			sending = sender;

			byte[] header = new byte[9];
			header[0] = P2pManager.TYPE_DATA;
			header[1] = (byte) (seq >> 24);
			header[2] = (byte) (seq >> 16);
			header[3] = (byte) (seq >> 8);
			header[4] = (byte) seq;
			header[5] = 0;
			header[6] = 0;
			header[7] = (byte) (fragCount >> 8);
			header[8] = (byte) fragCount;

			byte[][] fragments = new byte[fragCount][];

			for (int i = 0; i < fragCount; i++) {
				int from = i * DATAGRAM_LIMIT;
				int size = Math.min(DATAGRAM_LIMIT, payload.length - from);
				byte[] fragment = new byte[9 + size];
				System.arraycopy(header, 0, fragment, 0, 9);
				System.arraycopy(payload, from, fragment, 9, size);
				fragment[5] = (byte) (i >> 8);
				fragment[6] = (byte) i;
				fragments[i] = fragment;
			}

			for (int attempt = 0; attempt < MAX_RETRIES && alive; attempt++) {
				for (byte[] fragment : fragments) {
					P2pManager.sendRaw(socket, remote, fragment);
				}

				try {
					TimeUnit.MILLISECONDS.sleep(ACK_TIMEOUT_MS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					break;
				}

				if (sender.acked) {
					sending = null;
					return;
				}
			}

			sending = null;
			alive = false;
			throw new IOException("peer stopped acknowledging (timeout)");
		}
	}

	public NbtCompound read() throws IOException {
		while (alive) {
			try {
				NbtCompound frame = incoming.poll(500, TimeUnit.MILLISECONDS);

				if (frame != null) {
					return frame;
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				break;
			}
		}

		throw new IOException("link closed");
	}
}
