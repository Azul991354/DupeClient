package com.dupeclient;

import java.net.*;

public class Proxy {
    private DatagramSocket local;
    private DatagramSocket remote;
    private InetAddress target;
    private int targetPort;
    private volatile boolean running;
    private volatile boolean noPacket = false;
    private volatile boolean instanceOk = true;
    private long guid = (long)(Math.random() * Long.MAX_VALUE);

    private InetAddress clientAddr;
    private int clientPort;

    public void setNoPacket(boolean on) { noPacket = on; }
    public boolean isInstanceOk() { return instanceOk; }

    public void start(String host, int port, int localPort) throws Exception {
        target = InetAddress.getByName(host);
        targetPort = port;
        local = new DatagramSocket(localPort);
        remote = new DatagramSocket();
        running = true;
        RakNet.clear();

        byte[] req = RakNet.connectionRequest(guid, System.currentTimeMillis());
        remote.send(new DatagramPacket(req, req.length, target, targetPort));

        new Thread(this::pumpDown).start();
        new Thread(this::pumpUp).start();
        new Thread(this::ackTimer).start();
    }

    private void pumpDown() {
        byte[] buf = new byte[2048];
        try {
            while (running) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                local.receive(p);
                clientAddr = p.getAddress();
                clientPort = p.getPort();
                int len = p.getLength();
                byte[] data = p.getData();

                if (!RakNet.isAckOrNack(data, len)) {
                    long seq = RakNet.extractSeq(data, len);
                    if (seq >= 0) RakNet.markSent(seq);
                }

                remote.send(new DatagramPacket(data, len, target, targetPort));
            }
        } catch (Exception e) { }
    }

    private void pumpUp() {
        byte[] buf = new byte[2048];
        try {
            while (running) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                remote.receive(p);
                int len = p.getLength();
                byte[] data = p.getData();

                if (RakNet.isAckOrNack(data, len)) {
                    RakNet.parseAckNack(data, len);
                }

                if (len >= 1 && data[0] == 0x06) {
                    long sid = RakNet.parseServerIdFromReply1(data, len);
                    if (sid != -1L && sid != RakNet.SERVER_ID_A && sid != RakNet.SERVER_ID_B) {
                        instanceOk = false;
                    }
                }

                if (clientAddr == null) continue;
                local.send(new DatagramPacket(data, len, clientAddr, clientPort));
            }
        } catch (Exception e) { }
    }

    private void ackTimer() {
        try {
            while (running) {
                Thread.sleep(50);
                if (!noPacket || clientAddr == null) continue;
                for (Long seq : RakNet.stale(200)) {
                    byte[] ack = RakNet.buildAck(seq);
                    local.send(new DatagramPacket(ack, ack.length, clientAddr, clientPort));
                }
            }
        } catch (Exception e) { }
    }

    public void stop() {
        running = false;
        if (local != null) local.close();
        if (remote != null) remote.close();
    }
}
