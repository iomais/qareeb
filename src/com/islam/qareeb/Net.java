package com.islam.qareeb;

import android.util.Log;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** UDP room on the local network: discovery, text and live audio. */
public class Net {

    static final String TAG = "Qareeb";
    public static final int PORT = 45454;
    public static final int AUDIO_PORT = 45455;
    static final String GROUP = "224.0.0.167";
    static final char SEP = '\u0001';

    public interface Listener {
        void onMessage(String senderId, String senderName, String mid, String text, boolean mine);
        void onReaction(String senderId, String mid, String emoji);
        void onPeers();
        void onAudio(String senderId, byte[] pcm, int len);
    }

    public static class Peer {
        public final String id;
        public volatile String name = "";
        public volatile String ip;
        public volatile long lastSeen;
        public volatile long lastHello;
        public volatile long lastMsg;
        public volatile long lastAudio;
        Peer(String id) { this.id = id; }
    }

    private final String myId;
    private final String myName;
    private volatile Listener listener;
    private MulticastSocket sock;
    private DatagramSocket asock;
    private volatile boolean running;
    private final Map<String, Peer> peers = new ConcurrentHashMap<>();
    private final Map<String, Long> seen = Collections.synchronizedMap(
            new LinkedHashMap<String, Long>() {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Long> e) {
                    return size() > 400;
                }
            });
    private final ExecutorService sender = Executors.newSingleThreadExecutor();
    private int seq = 0;
    private int aseq = 0;
    private final String gatewayIp;

    public Net(String id, String name, Listener l, String gatewayIp) {
        myId = id;
        myName = name;
        listener = l;
        this.gatewayIp = gatewayIp;
    }

    public String id() { return myId; }
    public String name() { return myName; }
    public Collection<Peer> peers() { return peers.values(); }
    public void setListener(Listener l) { listener = l; }

    public boolean start() {
        try {
            sock = new MulticastSocket(null);
            sock.setReuseAddress(true);
            sock.bind(new InetSocketAddress(PORT));
            sock.setBroadcast(true);
            try {
                sock.joinGroup(new InetSocketAddress(InetAddress.getByName(GROUP), PORT), null);
            } catch (Exception e) {
                Log.w(TAG, "multicast join failed: " + e);
            }
            asock = new DatagramSocket(null);
            asock.setReuseAddress(true);
            asock.bind(new InetSocketAddress(AUDIO_PORT));
        } catch (Exception e) {
            Log.e(TAG, "socket setup failed", e);
            return false;
        }
        running = true;
        startThread(this::recvLoop, "q-recv");
        startThread(this::audioRecvLoop, "q-arecv");
        startThread(this::helloLoop, "q-hello");
        return true;
    }

    private void startThread(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        try { if (sock != null) sock.close(); } catch (Exception ignored) {}
        try { if (asock != null) asock.close(); } catch (Exception ignored) {}
        sender.shutdownNow();
    }

    /** Text goes out on a worker thread: a socket send on the UI thread is refused by Android. */
    private int ringSeq = 0;
    private final Map<String, Integer> lastRingSeq = new ConcurrentHashMap<>();

    /** Starts the ring on every other device in the room (the sender never rings itself). */
    public void sendRingStart() { sendRing("1"); }

    /** Stops the ring on every other device, the moment the bell is released. */
    public void sendRingStop() { sendRing("0"); }

    private void sendRing(String state) {
        final int seq = ++ringSeq;
        final byte[] data = ("R" + SEP + myId + SEP + state + SEP + seq).getBytes(StandardCharsets.UTF_8);
        sender.execute(() -> {
            sendAll(sock, PORT, data);
            try { Thread.sleep(140); } catch (InterruptedException ignored) {}
            sendAll(sock, PORT, data);
        });
    }

    public String sendText(final String text) {
        final String mid = myId + "-" + (++seq);
        final byte[] data = ("M" + SEP + "0" + SEP + myId + SEP + mid + SEP + myName + SEP + text)
                .getBytes(StandardCharsets.UTF_8);
        sender.execute(() -> {
            sendAll(sock, PORT, data);
            try { Thread.sleep(140); } catch (InterruptedException ignored) {}
            sendAll(sock, PORT, data);
        });
        Listener l = listener;
        if (l != null) l.onMessage(myId, myName, mid, text, true);
        return mid;
    }

    /** A reaction travels the same way as a message: the whole room, twice for reliability. */
    public void sendReaction(final String mid, final String emoji) {
        final byte[] data = ("E" + SEP + "0" + SEP + myId + SEP + mid + SEP + emoji)
                .getBytes(StandardCharsets.UTF_8);
        sender.execute(() -> {
            sendAll(sock, PORT, data);
            try { Thread.sleep(140); } catch (InterruptedException ignored) {}
            sendAll(sock, PORT, data);
        });
    }

    public void sendAudio(byte[] pcm, int len) {
        if (asock == null) return;
        try {
            byte[] idb = myId.getBytes(StandardCharsets.UTF_8);
            ByteBuffer bb = ByteBuffer.allocate(2 + idb.length + 4 + len);
            bb.put((byte) 'A');
            bb.put((byte) idb.length);
            bb.put(idb);
            bb.putInt(++aseq);
            bb.put(pcm, 0, len);
            byte[] out = bb.array();
            for (Peer p : peers.values()) {
                if (p.ip == null) continue;
                asock.send(new DatagramPacket(out, out.length, InetAddress.getByName(p.ip), AUDIO_PORT));
            }
        } catch (Exception e) {
            Log.w(TAG, "audio send failed: " + e);
        }
    }

    private void sendAll(DatagramSocket s, int port, byte[] data) {
        if (s == null) return;
        List<InetAddress> targets = broadcasts();
        for (InetAddress a : targets) {
            try { s.send(new DatagramPacket(data, data.length, a, port)); }
            catch (Exception e) { Log.w(TAG, "send to " + a + " failed: " + e); }
        }
        for (Peer p : peers.values()) {
            if (p.ip == null) continue;
            try { s.send(new DatagramPacket(data, data.length, InetAddress.getByName(p.ip), port)); }
            catch (Exception e) { Log.w(TAG, "send to peer failed: " + e); }
        }
        if (gatewayIp != null) {
            try { s.send(new DatagramPacket(data, data.length, InetAddress.getByName(gatewayIp), port)); }
            catch (Exception ignored) {}
        }
    }

    private List<InetAddress> broadcasts() {
        List<InetAddress> out = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (ia.getBroadcast() != null) out.add(ia.getBroadcast());
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "interface scan failed: " + e);
        }
        try { out.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) {}
        try { out.add(InetAddress.getByName(GROUP)); } catch (Exception ignored) {}
        return out;
    }

    private void recvLoop() {
        byte[] buf = new byte[8192];
        while (running) {
            try {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                sock.receive(p);
                String s = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                String[] f = s.split(String.valueOf(SEP), -1);
                if (f.length >= 3 && "H".equals(f[0])) {
                    String id = f[1];
                    if (id.equals(myId)) continue;
                    Peer peer = peers.get(id);
                    boolean added = false;
                    if (peer == null) { peer = new Peer(id); peers.put(id, peer); added = true; }
                    peer.name = f[2];
                    peer.ip = p.getAddress().getHostAddress();
                    peer.lastSeen = System.currentTimeMillis();
                    peer.lastHello = peer.lastSeen;
                    if (added) notifyPeers();
                } else if (f.length >= 2 && "R".equals(f[0])) {
                    if (f[1].equals(myId)) continue;
                    Peer peer = peers.get(f[1]);
                    if (peer != null) peer.lastSeen = System.currentTimeMillis();
                    boolean stop = f.length >= 3 && "0".equals(f[2]);
                    // a late duplicate must not undo a newer command
                    if (f.length >= 4) {
                        int seq;
                        try { seq = Integer.parseInt(f[3].trim()); } catch (Exception e) { seq = -1; }
                        if (seq >= 0) {
                            Integer prev = lastRingSeq.get(f[1]);
                            if (prev != null && seq <= prev) continue;
                            lastRingSeq.put(f[1], seq);
                        }
                    }
                    if (stop) Ring.stop();
                    else Ring.start(QareebApp.ctx);
                } else if (f.length >= 5 && "E".equals(f[0])) {
                    String hop = f[1];
                    String id = f[2];
                    if (id.equals(myId)) continue;
                    String mid = f[3];
                    String emoji = f[4];
                    Peer peer = peers.get(id);
                    if (peer != null) peer.lastSeen = System.currentTimeMillis();
                    Listener l = listener;
                    if (l != null) l.onReaction(id, mid, emoji);
                    if ("0".equals(hop)) {
                        final byte[] relay = ("E" + SEP + "1" + SEP + id + SEP + mid + SEP + emoji)
                                .getBytes(StandardCharsets.UTF_8);
                        sender.execute(() -> sendAll(sock, PORT, relay));
                    }
                } else if (f.length >= 6 && "M".equals(f[0])) {
                    String hop = f[1];
                    String id = f[2];
                    if (id.equals(myId)) continue;
                    String mid = f[3];
                    synchronized (seen) {
                        if (seen.containsKey(mid)) continue;
                        seen.put(mid, 1L);
                    }
                    Peer peer = peers.get(id);
                    if (peer != null) { peer.lastMsg = System.currentTimeMillis(); peer.lastSeen = peer.lastMsg; }
                    Listener l = listener;
                    if (l != null) l.onMessage(id, f[4], mid, f[5], false);
                    if ("0".equals(hop)) relayText(p.getData(), p.getLength(), p.getAddress(), id, mid, f[4], f[5]);
                }
            } catch (Exception e) {
                if (!running) return;
                Log.w(TAG, "recv: " + e);
            }
        }
    }

    /** Any phone that receives a message forwards it once to the peers it knows. */
    private void relayText(byte[] raw, int len, InetAddress from, String senderId, String mid,
                           String senderName, String text) {
        byte[] data = ("M" + SEP + "1" + SEP + senderId + SEP + mid + SEP + senderName + SEP + text)
                .getBytes(StandardCharsets.UTF_8);
        for (Peer p : peers.values()) {
            if (p.ip == null || p.ip.equals(from.getHostAddress())) continue;
            try {
                sock.send(new DatagramPacket(data, data.length, InetAddress.getByName(p.ip), PORT));
            } catch (Exception e) {
                Log.w(TAG, "relay failed: " + e);
            }
        }
    }

    private void audioRecvLoop() {
        byte[] buf = new byte[4096];
        while (running) {
            try {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                asock.receive(p);
                int len = p.getLength();
                if (len < 3 || p.getData()[0] != 'A') continue;
                int idLen = p.getData()[1] & 0xff;
                if (len < 2 + idLen + 4) continue;
                String id = new String(p.getData(), 2, idLen, StandardCharsets.UTF_8);
                if (id.equals(myId)) continue;
                Peer peer = peers.get(id);
                if (peer != null) {
                    peer.lastAudio = System.currentTimeMillis();
                    peer.lastSeen = peer.lastAudio;
                }
                int off = 2 + idLen + 4;
                byte[] pcm = new byte[len - off];
                System.arraycopy(p.getData(), off, pcm, 0, pcm.length);
                Listener l = listener;
                if (l != null) l.onAudio(id, pcm, pcm.length);
            } catch (Exception e) {
                if (!running) return;
            }
        }
    }

    private void helloLoop() {
        byte[] hello = ("H" + SEP + myId + SEP + myName).getBytes(StandardCharsets.UTF_8);
        while (running) {
            sendAll(sock, PORT, hello);
            long now = System.currentTimeMillis();
            boolean changed = false;
            for (Peer p : new ArrayList<>(peers.values())) {
                if (now - p.lastSeen > 9000) { peers.remove(p.id); changed = true; }
            }
            if (changed) notifyPeers();
            try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
        }
    }

    private void notifyPeers() {
        Listener l = listener;
        if (l != null) l.onPeers();
    }
}
