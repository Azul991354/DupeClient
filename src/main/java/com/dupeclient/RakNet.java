package com.dupeclient;

import java.net.*;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class RakNet {
    private static final byte[] MAGIC = {
        0x00,(byte)0xff,(byte)0xff,0x00,(byte)0xfe,(byte)0xfe,(byte)0xfe,(byte)0xfe,
        (byte)0xfd,(byte)0xfd,(byte)0xfd,(byte)0xfd,0x12,0x34,0x56,0x78
    };

    public static final byte ID_ACK = (byte)0xC0;
    public static final byte ID_NACK = (byte)0xA0;

    // Instancias conocidas de la red Infinite Games
    public static final long SERVER_ID_A = 1917146152L; // 2b2tpe.org (protocol 419)
    public static final long SERVER_ID_B = 1639273839L; // 2b2tbe.org (protocol 2259)

    // secuencia -> timestamp de envío
    private static final Map<Long, Long> pending = new ConcurrentHashMap<>();
    private static final Set<Long> confirmed = ConcurrentHashMap.newKeySet();

    public static byte[] connectionRequest(long clientGuid, long timeMs) {
        ByteBuffer b = ByteBuffer.allocate(1 + 8 + 16 + 8);
        b.put((byte)0x09);
        b.putLong(timeMs);
        b.put(MAGIC);
        b.putLong(clientGuid);
        return b.array();
    }

    // Extrae sequence de un frame set (0x80-0x8F). -1 si no aplica.
    public static long extractSeq(byte[] data, int len) {
        if (len < 2) return -1L;
        int flags = data[0] & 0xFF;
        if (flags < 0x80 || flags > 0x8F) return -1L;
        int seqLen = (flags & 0x0F) + 1;
        if (len < 1 + seqLen) return -1L;
        long seq = 0;
        for (int i = 0; i < seqLen; i++) {
            seq = (seq << 8) | (data[1 + i] & 0xFF);
        }
        return seq;
    }

    public static void markSent(long seq) {
        if (seq < 0) return;
        pending.put(seq, System.currentTimeMillis());
    }

    // Parsea ACK/NACK del server y marca confirmadas
    public static void parseAckNack(byte[] data, int len) {
        if (len < 3) return;
        byte id = data[0];
        if (id != ID_ACK && id != ID_NACK) return;
        int records = (data[1] & 0xFF) + 1;
        int off = 2;
        for (int r = 0; r < records && off < len; r++) {
            if (off + 1 >= len) break;
            boolean single = data[off++] == 1;
            if (single) {
                if (off + 8 > len) break;
                long seq = 0;
                for (int i = 0; i < 8; i++) seq = (seq << 8) | (data[off++] & 0xFF);
                if (id == ID_ACK) {
                    confirmed.add(seq);
                    pending.remove(seq);
                } else {
                    pending.remove(seq); // NACK: se reenvía solo, no falsificamos
                }
            } else {
                if (off + 16 > len) break;
                long s = 0, e = 0;
                for (int i = 0; i < 8; i++) s = (s << 8) | (data[off++] & 0xFF);
                for (int i = 0; i < 8; i++) e = (e << 8) | (data[off++] & 0xFF);
                if (id == ID_ACK) {
                    for (long q = s; q <= e && q - s < 4096; q++) {
                        confirmed.add(q);
                        pending.remove(q);
                    }
                } else {
                    for (long q = s; q <= e && q - s < 4096; q++) pending.remove(q);
                }
            }
        }
    }

    public static byte[] buildAck(long seq) {
        ByteBuffer b = ByteBuffer.allocate(1 + 1 + 1 + 8);
        b.put(ID_ACK);
        b.put((byte)0);
        b.put((byte)1);
        b.putLong(seq);
        return b.array();
    }

    // Devuelve secuencias pendientes con antigüedad > ms
    public static java.util.List<Long> stale(long ms) {
        long now = System.currentTimeMillis();
        java.util.List<Long> out = new java.util.ArrayList<>();
        for (Map.Entry<Long, Long> e : pending.entrySet()) {
            if (now - e.getValue() > ms && !confirmed.contains(e.getKey())) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    public static boolean isAckOrNack(byte[] data, int len) {
        if (len < 1) return false;
        return data[0] == ID_ACK || data[0] == ID_NACK;
    }

    public static long parseServerIdFromReply1(byte[] data, int len) {
        if (len < 25 || data[0] != 0x06) return -1L;
        long id = 0;
        for (int i = 17; i < 25; i++) id = (id << 8) | (data[i] & 0xFF);
        return id;
    }

    public static void clear() {
        pending.clear();
        confirmed.clear();
    }
}
