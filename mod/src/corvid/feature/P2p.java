package corvid.feature;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Joining a friend's world without servers or port forwarding: both games learn their public UDP address from a STUN
 * server, swap addresses through the friends inboxes, and send to each other until the routers let the packets through
 * (hole punching). The Minecraft connection then goes through that UDP path with its own ordering and resending. Two
 * strict (symmetric) NATs cannot be punched through; then the join fails with a message.
 */
public final class P2p {
    private static final byte PUNCH = 1, DATA = 2, ACK = 3, FIN = 4;
    private static final int HEADER = 13, CHUNK = 1100, WINDOW = 512;
    private static final String[][] STUN = {{"stun.l.google.com", "19302"}, {"stun1.l.google.com", "19302"}, {"stun.cloudflare.com", "3478"}};
    private static final SecureRandom RANDOM = new SecureRandom();
    /** Answers to your join requests, by session id: the host's addresses. */
    static final Map<String, BlockingQueue<String>> answers = new ConcurrentHashMap<String, BlockingQueue<String>>();
    /** Self-test: the share of packets dropped on send, to check the resending. */
    static volatile double loss;
    /** Self-test: packets held back because the game was not reading. */
    static volatile int held;

    private P2p() {
    }

    static String newSession() {
        byte[] b = new byte[8];
        RANDOM.nextBytes(b);
        StringBuilder s = new StringBuilder();
        for (byte x : b) {
            s.append(String.format("%02x", x));
        }
        return s.toString();
    }

    /** This socket's address as a STUN server sees it (the router's public side), or null when none answers. */
    static InetSocketAddress stun(DatagramSocket s) {
        for (String[] server : STUN) {
            try {
                InetSocketAddress to = new InetSocketAddress(InetAddress.getByName(server[0]), Integer.parseInt(server[1]));
                byte[] req = new byte[20];
                ByteBuffer.wrap(req).putShort((short) 1).putShort((short) 0).putInt(0x2112A442);
                byte[] id = new byte[12];
                RANDOM.nextBytes(id);
                System.arraycopy(id, 0, req, 8, 12);
                int timeout = s.getSoTimeout();
                s.setSoTimeout(1500);
                try {
                    for (int attempt = 0; attempt < 2; attempt++) {
                        s.send(new DatagramPacket(req, req.length, to));
                        byte[] buf = new byte[512];
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        try {
                            s.receive(p);
                        } catch (SocketTimeoutException e) {
                            continue;
                        }
                        InetSocketAddress mapped = mapped(buf, p.getLength(), id);
                        if (mapped != null) {
                            return mapped;
                        }
                    }
                } finally {
                    s.setSoTimeout(timeout);
                }
            } catch (Exception e) {
            }
        }
        return null;
    }

    /** The (XOR-)MAPPED-ADDRESS of a STUN answer to transaction `id`, IPv4 only. */
    static InetSocketAddress mapped(byte[] buf, int length, byte[] id) throws java.net.UnknownHostException {
        ByteBuffer b = ByteBuffer.wrap(buf, 0, length);
        if (length < 20 || b.getShort() != 0x0101) {
            return null;
        }
        int bodyEnd = 20 + (b.getShort() & 0xFFFF);
        if (b.getInt() != 0x2112A442) {
            return null;
        }
        for (int i = 0; i < 12; i++) {
            if (b.get() != id[i]) {
                return null;
            }
        }
        while (b.position() + 4 <= Math.min(bodyEnd, length)) {
            int type = b.getShort() & 0xFFFF, len = b.getShort() & 0xFFFF, start = b.position();
            if ((type == 0x0020 || type == 0x0001) && len >= 8 && b.get(start + 1) == 1) {
                int port = b.getShort(start + 2) & 0xFFFF;
                byte[] ip = new byte[4];
                for (int k = 0; k < 4; k++) {
                    ip[k] = b.get(start + 4 + k);
                }
                if (type == 0x0020) {
                    port ^= 0x2112;
                    byte[] cookie = {0x21, 0x12, (byte) 0xA4, 0x42};
                    for (int k = 0; k < 4; k++) {
                        ip[k] ^= cookie[k];
                    }
                }
                return new InetSocketAddress(InetAddress.getByAddress(ip), port);
            }
            b.position(start + ((len + 3) & ~3));
        }
        return null;
    }

    /** Where the other game may reach this socket: the public address, this PC's network addresses and itself. */
    static String candidates(DatagramSocket s, InetSocketAddress pub) {
        List<String> list = new ArrayList<String>();
        if (pub != null) {
            list.add(pub.getAddress().getHostAddress() + ":" + pub.getPort());
        }
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) {
                    continue;
                }
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress() && list.size() < 6) {
                        list.add(a.getHostAddress() + ":" + s.getLocalPort());
                    }
                }
            }
        } catch (java.io.IOException e) {
            // Only the public address then.
        }
        list.add("127.0.0.1:" + s.getLocalPort());
        return String.join(",", list);
    }

    static List<InetSocketAddress> parse(String candidates) {
        List<InetSocketAddress> list = new ArrayList<InetSocketAddress>();
        for (String c : candidates.split(",")) {
            if (list.size() < 8 && c.matches("\\d{1,3}(\\.\\d{1,3}){3}:\\d{1,5}")) {
                String[] p = c.split(":");
                int port = Integer.parseInt(p[1]);
                if (port > 0 && port < 65536) {
                    list.add(new InetSocketAddress(p[0], port));
                }
            }
        }
        return list;
    }

    /** Hex session id to the 8 bytes every packet carries, so stray packets are ignored. */
    static byte[] sid(String hex) {
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) {
            b[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        }
        return b;
    }

    /** One punched UDP path carrying one TCP connection, in order and resent when lost. */
    static final class Tunnel {
        final DatagramSocket sock;
        private final byte[] sid;
        volatile InetSocketAddress peer;
        private volatile long lastHeard = System.currentTimeMillis();
        volatile boolean closed;
        private Socket tcp;
        private final BlockingQueue<byte[]> toTcp = new LinkedBlockingQueue<byte[]>();
        /** Sent and not acknowledged: seq to [packet, sent at (Long), sent once (Boolean)]. */
        private final ConcurrentSkipListMap<Integer, Object[]> unacked = new ConcurrentSkipListMap<Integer, Object[]>();
        private final Map<Integer, byte[]> early = new java.util.HashMap<Integer, byte[]>();
        private int nextSeq, expected, lastAck = -1, dupAcks;
        private volatile long rto = 300;
        private long srtt = -1;

        Tunnel(DatagramSocket sock, String session) throws java.net.SocketException {
            this.sock = sock;
            this.sid = sid(session);
            sock.setSoTimeout(500);
            Thread t = new Thread(this::receive, "Corvid P2P receive");
            t.setDaemon(true);
            t.start();
        }

        private void send(byte type, int seq, byte[] payload, int off, int len, InetSocketAddress to) {
            byte[] p = new byte[HEADER + len];
            p[0] = type;
            System.arraycopy(sid, 0, p, 1, 8);
            ByteBuffer.wrap(p, 9, 4).putInt(seq);
            System.arraycopy(payload, off, p, HEADER, len);
            sendRaw(p, to);
        }

        private void sendRaw(byte[] p, InetSocketAddress to) {
            if (to == null || closed || loss > 0 && RANDOM.nextDouble() < loss) {
                return;
            }
            try {
                sock.send(new DatagramPacket(p, p.length, to));
            } catch (java.io.IOException e) {
                // Lost like any UDP packet; resent if it was data.
            }
        }

        /** Sends to every candidate until one answers; true when the path is open. */
        boolean punch(List<InetSocketAddress> to, long ms) throws InterruptedException {
            long end = System.currentTimeMillis() + ms;
            while (System.currentTimeMillis() < end && !closed) {
                for (InetSocketAddress a : to) {
                    send(PUNCH, 0, new byte[0], 0, 0, a);
                }
                if (peer != null) {
                    for (int i = 0; i < 3; i++) {
                        send(PUNCH, 0, new byte[0], 0, 0, peer);
                    }
                    return true;
                }
                Thread.sleep(150);
            }
            return peer != null;
        }

        private void receive() {
            byte[] buf = new byte[2048];
            long keepalive = 0;
            while (!closed) {
                long now = System.currentTimeMillis();
                // Before the first packet: join() waits 45 s for the friend's answer, then punches for 20 s.
                if (now - lastHeard > (peer == null ? 70_000 : 20_000)) {
                    close();
                    return;
                }
                if (peer != null && now - keepalive > 1000) {
                    ack();
                    keepalive = now;
                }
                resend(now);
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    sock.setSoTimeout(unacked.isEmpty() ? 500 : 20);
                    sock.receive(p);
                } catch (SocketTimeoutException e) {
                    continue;
                } catch (java.io.IOException e) {
                    close();
                    return;
                }
                if (p.getLength() < HEADER || !java.util.Arrays.equals(java.util.Arrays.copyOfRange(buf, 1, 9), sid)) {
                    continue;
                }
                lastHeard = System.currentTimeMillis();
                peer = (InetSocketAddress) p.getSocketAddress();
                int seq = ByteBuffer.wrap(buf, 9, 4).getInt();
                byte type = buf[0];
                if (type == DATA) {
                    data(seq, java.util.Arrays.copyOfRange(buf, HEADER, p.getLength()));
                } else if (type == ACK) {
                    acked(seq);
                } else if (type == FIN) {
                    close();
                }
            }
        }

        private void data(int seq, byte[] payload) {
            // The game reads slower than data comes: leave it unacknowledged, so the sender's window waits and resends.
            if (seq == expected && toTcp.size() >= 2 * WINDOW) {
                held++;
                ack();
                return;
            }
            if (seq == expected) {
                toTcp.add(payload);
                expected++;
                for (byte[] next; (next = early.remove(expected)) != null; expected++) {
                    toTcp.add(next);
                }
            } else if (seq > expected && seq < expected + 4 * WINDOW) {
                early.put(seq, payload);
            }
            ack();
        }

        private void ack() {
            send(ACK, expected, new byte[0], 0, 0, peer);
        }

        private void acked(int next) {
            long now = System.currentTimeMillis();
            while (!unacked.isEmpty() && unacked.firstKey() < next) {
                Object[] e = unacked.pollFirstEntry().getValue();
                if ((Boolean) e[2]) {
                    long rtt = now - (Long) e[1];
                    srtt = srtt < 0 ? rtt : (7 * srtt + rtt) / 8;
                    rto = Math.max(100, Math.min(2000, 2 * srtt + 20));
                }
            }
            synchronized (unacked) {
                unacked.notifyAll();
            }
            dupAcks = next == lastAck ? dupAcks + 1 : 0;
            lastAck = next;
            Object[] lost = unacked.get(next);
            if (dupAcks == 3 && lost != null) {
                sendRaw((byte[]) lost[0], peer);
                lost[2] = Boolean.FALSE;
            }
        }

        private void resend(long now) {
            for (Object[] e : unacked.values()) {
                if (now - (Long) e[1] > rto) {
                    sendRaw((byte[]) e[0], peer);
                    e[1] = now;
                    e[2] = Boolean.FALSE;
                }
            }
        }

        /** Carries `socket` through the path both ways until either side closes. */
        void carry(Socket socket) {
            tcp = socket;
            Thread writer = new Thread(() -> {
                try (OutputStream out = socket.getOutputStream()) {
                    while (!closed || !toTcp.isEmpty()) {
                        byte[] b = toTcp.poll(500, TimeUnit.MILLISECONDS);
                        if (b != null) {
                            out.write(b);
                            if (toTcp.isEmpty()) {
                                out.flush();
                            }
                        }
                    }
                } catch (Exception e) {
                    close();
                }
            }, "Corvid P2P write");
            Thread reader = new Thread(() -> {
                byte[] chunk = new byte[CHUNK];
                try (InputStream in = socket.getInputStream()) {
                    for (int n; (n = in.read(chunk)) > 0 && !closed;) {
                        synchronized (unacked) {
                            while (unacked.size() >= WINDOW && !closed) {
                                unacked.wait(50);
                            }
                        }
                        int seq = nextSeq++;
                        byte[] p = new byte[HEADER + n];
                        p[0] = DATA;
                        System.arraycopy(sid, 0, p, 1, 8);
                        ByteBuffer.wrap(p, 9, 4).putInt(seq);
                        System.arraycopy(chunk, 0, p, HEADER, n);
                        unacked.put(seq, new Object[] {p, System.currentTimeMillis(), Boolean.TRUE});
                        sendRaw(p, peer);
                    }
                    long end = System.currentTimeMillis() + 10_000;
                    while (!unacked.isEmpty() && !closed && System.currentTimeMillis() < end) {
                        Thread.sleep(20);
                    }
                    for (int i = 0; i < 3; i++) {
                        send(FIN, 0, new byte[0], 0, 0, peer);
                    }
                } catch (Exception e) {
                }
                close();
            }, "Corvid P2P read");
            writer.setDaemon(true);
            reader.setDaemon(true);
            writer.start();
            reader.start();
        }

        void close() {
            if (closed) {
                return;
            }
            closed = true;
            sock.close();
            try {
                if (tcp != null) {
                    Thread.sleep(200);
                    tcp.close();
                }
            } catch (Exception e) {
                // Already closed.
            }
        }
    }

    /**
     * A socket for one session with the addresses it can be reached at, then its tunnel. STUN has to come first: once
     * the tunnel reads the socket it takes the STUN answer, and without the public address no one outside can answer.
     */
    static Object[] endpoint(String session) throws java.io.IOException {
        DatagramSocket sock = new DatagramSocket(0);
        String candidates = candidates(sock, stun(sock));
        return new Object[] {new Tunnel(sock, session), candidates};
    }

    /**
     * Guest: asks `friend` (whose inbox is `friendCode`) for a path, then gives back the local port Minecraft should
     * connect to; the connection is carried from there. Throws with a message for the menu when it cannot.
     */
    static int join(String friend, String friendCode, String ownName, String ownCode, boolean premium) throws Exception {
        String session = newSession();
        BlockingQueue<String> answer = new ArrayBlockingQueue<String>(1);
        answers.put(session, answer);
        try {
            Object[] end = endpoint(session);
            Tunnel t = (Tunnel) end[0];
            FriendInvites.tell(friend, friendCode, "punch " + ownName + " " + ownCode + " " + session + " " + end[1] + " " + (premium ? "m" : "o"));
            FriendInvites.fastUntil = System.currentTimeMillis() + 45_000;
            String theirs = answer.poll(45, TimeUnit.SECONDS);
            if (theirs == null) {
                t.close();
                throw new java.io.IOException(friend + " did not answer (are they in their world?)");
            }
            if (!t.punch(parse(theirs), 20_000)) {
                t.close();
                throw new java.io.IOException("no direct path to " + friend + ": both routers are strict (symmetric NAT)");
            }
            ServerSocket local = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
            local.setSoTimeout(30_000);
            int port = local.getLocalPort();
            Thread accept = new Thread(() -> {
                try (ServerSocket l = local) {
                    t.carry(l.accept());
                } catch (java.io.IOException e) {
                    t.close();
                }
            }, "Corvid P2P accept");
            accept.setDaemon(true);
            accept.start();
            return port;
        } finally {
            answers.remove(session);
        }
    }

    /** Host: answers a friend's join request and carries their connection to the world's LAN port. */
    static void host(String guest, String guestCode, String ownName, String ownCode, String session, String theirs, int lanPort) throws Exception {
        Object[] end = endpoint(session);
        Tunnel t = (Tunnel) end[0];
        FriendInvites.tell(guest, guestCode, "punched " + ownName + " " + ownCode + " " + session + " " + end[1]);
        if (!t.punch(parse(theirs), 25_000)) {
            t.close();
            throw new java.io.IOException("no direct path to your friend: both routers are strict (symmetric NAT)");
        }
        try {
            t.carry(new Socket(InetAddress.getLoopbackAddress(), lanPort));
        } catch (java.io.IOException e) {
            t.close();
            throw e;
        }
    }

    /** Self-test: a tunnel waits past 20 s of silence for the friend's answer, but not once it had a peer. */
    static boolean waitsForAnswer() throws Exception {
        Tunnel t = new Tunnel(new DatagramSocket(0), newSession());
        t.lastHeard = System.currentTimeMillis() - 44_000;
        Thread.sleep(700);
        boolean waited = !t.closed;
        t.peer = new InetSocketAddress(InetAddress.getLoopbackAddress(), t.sock.getLocalPort());
        for (int i = 0; i < 20 && !t.closed; i++) {
            t.lastHeard = System.currentTimeMillis() - 44_000;
            Thread.sleep(100);
        }
        boolean ended = t.closed;
        t.close();
        return waited && ended;
    }

    /** Self-test: a STUN server gives this PC's public address; a made-up STUN answer is read right. */
    static String stunCheck() {
        try (DatagramSocket s = new DatagramSocket(0)) {
            byte[] id = new byte[12], answer = new byte[32];
            ByteBuffer.wrap(answer).putShort((short) 0x0101).putShort((short) 12).putInt(0x2112A442).put(id)
                    .putShort((short) 0x0020).putShort((short) 8).put((byte) 0).put((byte) 1)
                    .putShort((short) (25565 ^ 0x2112)).putInt(0x55780102 ^ 0x2112A442);
            InetSocketAddress made = mapped(answer, answer.length, id);
            boolean parsed = made != null && made.getPort() == 25565 && made.getAddress().getHostAddress().equals("85.120.1.2");
            Object[] end = endpoint(newSession());
            ((Tunnel) end[0]).close();
            String first = ((String) end[1]).split(",")[0];
            boolean pub = !first.matches("(10|127|172|192)\\..*");
            return (parsed ? "parsed" : "PARSE-FAIL") + " " + (pub ? "public " + first.replaceAll("\\.\\d+\\.\\d+:", ".x.x:") : "no-public " + first);
        } catch (java.io.IOException e) {
            return "error " + e;
        }
    }

    /**
     * Self-test, on this PC: an echo server reached through two tunnels punched over loopback with `drop` of the
     * packets lost; true when 2 MB come back unchanged.
     */
    static boolean selfTest(double drop) {
        return selfTest(drop, 0);
    }

    /** As above; with `readAfter` ms the client starts reading late, so the tunnel has to hold the data back. */
    static boolean selfTest(double drop, long readAfter) {
        loss = drop;
        try (ServerSocket echo = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread e = new Thread(() -> {
                try (Socket s = echo.accept()) {
                    byte[] b = new byte[8192];
                    InputStream in = s.getInputStream();
                    OutputStream out = s.getOutputStream();
                    for (int n; (n = in.read(b)) > 0;) {
                        out.write(b, 0, n);
                    }
                } catch (java.io.IOException ex) {
                }
            });
            e.setDaemon(true);
            e.start();
            String session = newSession();
            DatagramSocket a = new DatagramSocket(0), b = new DatagramSocket(0);
            Tunnel guest = new Tunnel(a, session), host = new Tunnel(b, session);
            List<InetSocketAddress> toB = parse("127.0.0.1:" + b.getLocalPort()), toA = parse("127.0.0.1:" + a.getLocalPort());
            Thread hp = new Thread(() -> {
                try {
                    host.punch(toA, 5000);
                } catch (InterruptedException ex) {
                    // Ends the test.
                }
            });
            hp.start();
            if (!guest.punch(toB, 5000)) {
                return false;
            }
            hp.join();
            host.carry(new Socket(InetAddress.getLoopbackAddress(), echo.getLocalPort()));
            ServerSocket local = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
            Socket client = new Socket(InetAddress.getLoopbackAddress(), local.getLocalPort());
            guest.carry(local.accept());
            local.close();
            byte[] sent = new byte[2 << 20];
            RANDOM.nextBytes(sent);
            Thread w = new Thread(() -> {
                try {
                    client.getOutputStream().write(sent);
                } catch (java.io.IOException ex) {
                    // Seen as a mismatch.
                }
            });
            w.start();
            byte[] got = new byte[sent.length];
            Thread.sleep(readAfter);
            client.setSoTimeout(30_000);
            InputStream in = client.getInputStream();
            for (int off = 0, n; off < got.length; off += n) {
                if ((n = in.read(got, off, got.length - off)) < 0) {
                    return false;
                }
            }
            client.close();
            guest.close();
            host.close();
            return java.util.Arrays.equals(sent, got);
        } catch (Exception ex) {
            System.out.println("[corvid] P2P self-test: " + ex);
            return false;
        } finally {
            loss = 0;
        }
    }
}
