package com.dupeclient;

import java.security.*;
import java.security.spec.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.*;

final class Crypto {
    private final KeyPair pair;
    private final byte[] sendIv = new byte[16];
    private final byte[] recvIv = new byte[16];
    private SecretKeySpec key;

    Crypto() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp384r1"), new SecureRandom());
        pair = g.generateKeyPair();
    }

    byte[] pub() { return pair.getPublic().getEncoded(); }

    byte[] sign(byte[] data) throws Exception {
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(pair.getPrivate());
        s.update(data);
        return s.sign();
    }

    boolean verify(byte[] data, byte[] sig, byte[] peerPub) throws Exception {
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initVerify(KeyFactory.getInstance("EC")
            .generatePublic(new X509EncodedKeySpec(peerPub)));
        s.update(data);
        return s.verify(sig);
    }

    void derive(byte[] peerPub) throws Exception {
        PublicKey peer = KeyFactory.getInstance("EC")
            .generatePublic(new X509EncodedKeySpec(peerPub));

        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(pair.getPrivate());
        ka.doPhase(peer, true);

        byte[] h = MessageDigest.getInstance("SHA-256").digest(ka.generateSecret());

        key = new SecretKeySpec(Arrays.copyOfRange(h, 0, 16), "AES");
        byte[] iv = Arrays.copyOfRange(h, 16, 32);
        System.arraycopy(iv, 0, sendIv, 0, 16);
        System.arraycopy(iv, 0, recvIv, 0, 16);
    }

    synchronized byte[] encrypt(byte[] data) throws Exception {
        Cipher c = Cipher.getInstance("AES/CFB8/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new IvParameterSpec(sendIv));
        byte[] out = c.doFinal(data);
        bump(sendIv);
        return out;
    }

    synchronized byte[] decrypt(byte[] data) throws Exception {
        Cipher c = Cipher.getInstance("AES/CFB8/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new IvParameterSpec(recvIv));
        byte[] out = c.doFinal(data);
        bump(recvIv);
        return out;
    }

    private static void bump(byte[] iv) {
        for (int i = 0; i < 8; i++) if (++iv[i] != 0) break;
    }
  }
