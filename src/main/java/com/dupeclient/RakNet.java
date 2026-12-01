package com.dupeclient;

import java.io.ByteArrayOutputStream;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.*;

final class RakNet {
    static final byte[] MAGIC = {
        0x00,(byte)0xff,(byte)0xff,0x00,(byte)0xfe,(byte)0xfe,(byte)0xfe,(byte)0xfe,
        (byte)0xfd,(byte)0xfd,(byte)0xfd,(byte)0xfd,0x12,0x34,0x56,0x78
    };
    static final int PROTOCOL = 11;
    static final int MTU = 1400;

    static byte[] openReq1() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0x05);
        o.write(MAGIC, 0, 16);
        o.write(PROTOCOL);
        for (int i = 0; i < MTU - 18; i++) o.write(0);
        return o.toByteArray();
    }

    static byte[] reply1(long guid, byte[] pub, byte[] sig) {
        ByteBuffer b = ByteBuffer.allocate(1 + 16 + 8 + 1 + 2 + 2 + pub.length + 2 + sig.length);
        b.put((byte) 0x06).put(MAGIC).putLong(guid).put((byte) 1).putShort((short) MTU);
        b.putShort((short) pub.length).put(pub);
        b.putShort((short) sig.length).put(sig);
        return b.array();
    }

    static byte[] openReq2(SocketAddress srv, long guid, byte[] pub) {
        ByteBuffer b = ByteBuffer.allocate(1 + 16 + 7 + 2 + 8 + 2 + pub.length);
        b.put((byte) 0x07).put(MAGIC);
        writeAddr(b, (InetSocketAddress) srv);
        b.putShort((short) MTU).putLong(guid);
        b.putShort((short) pub.length).put(pub);
        return b.array();
    }

    static byte[] reply2(long guid, SocketAddress cli, byte[] pub) {
        ByteBuffer b = ByteBuffer.allocate(1 + 16 + 8 + 7 + 2 + 1 + 2 + pub.length);
        b.put((byte) 0x08).put(MAGIC).putLong(guid);
        writeAddr(b, (InetSocketAddress) cli);
        b.putShort((short) MTU).put((byte) 1);
        b.putShort((short) pub.length).put(pub);
        return b.array();
    }

    static void writeAddr(ByteBuffer b, InetSocketAddress a) {
        b.put((byte) 4).put(a.getAddress().getAddress())
         .putShort((short) a.getPort());
    }

    static InetSocketAddress readAddr(ByteBuffer b) {
        b.get();
        byte[] ip = new byte[4];
        b.get(ip);
        int port = b.getShort() & 0xFFFF;
        try { return new InetSocketAddress(InetAddress.getByAddress(ip), port); }
        catch (Exception e) { return null; }
    }

    static byte[] pong(byte[] data, long guid, String motd) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0x1C);
        for (int i = 5; i < data.length && i < 13; i++) o.write(data[i]);
        o.write(MAGIC, 0, 16);
        byte[] s = ("MCPE;" + motd + ";11;1.21.0;0;10;" + guid + ";DupeLocal;Survival;1;19132;19133;")
            .getBytes();
        try {
            o.write(ByteBuffer.allocate(2).order(ByteOrder.BIG_ENDIAN).putShort((short) s.length).array());
        } catch (Exception ignored) {}
        o.write(s, 0, s.length);
        return o.toByteArray();
    }

    static byte[] ack(int seq) {
        return new byte[] { (byte) 0xC0, 0, 1, 1,
            (byte) seq, (byte) (seq >> 8), (byte) (seq >> 16) };
    }
}
