package com.dupeclient;

import java.security.*;
import java.security.spec.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.math.BigInteger;
import java.nio.ByteBuffer;

public class Crypto {
    // X25519 (protocol >= 1.16 / 1.19+). Bedrock 419 usa esto.
    private static final String X25519 = "X25519";

    private KeyPair keyPair;
    private byte[] sharedSecret;   // secreto ECDH
    private byte[] key;            // clave AES-256 derivada
    private byte[] iv;             // IV inicial (se incrementa por paquete)
    private boolean active = false;

    private Cipher encCipher;
    private Cipher decCipher;

    public boolean isActive() { return active; }

    public void generateKeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance(X25519);
        keyPair = kpg.generateKeyPair();
    }

    public byte[] publicKeyEncoded() {
        return keyPair.getPublic().getEncoded();
    }

    // raw X25519 (32 bytes) sin la cabecera DER
    public byte[] publicKeyRaw() {
        byte[] enc = keyPair.getPublic().getEncoded();
        // X.509 SPKI: últimos 32 bytes son la clave raw
        if (enc.length < 32) return enc;
        byte[] raw = new byte[32];
        System.arraycopy(enc, enc.length - 32, raw, 0, 32);
        return raw;
    }

    public void computeSharedSecret(byte[] serverPubRaw) throws Exception {
        KeyFactory kf = KeyFactory.getInstance(X25519);
        byte[] spki = new byte[44];
        // prefijo SPKI fijo para X25519
        byte[] prefix = {
            0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x6e,
            0x03, 0x21, 0x00
        };
        System.arraycopy(prefix, 0, spki, 0, prefix.length);
        System.arraycopy(serverPubRaw, 0, spki, prefix.length, 32);

        PublicKey serverPub = kf.generatePublic(new X509EncodedKeySpec(spki));
        KeyAgreement ka = KeyAgreement.getInstance(X25519);
        ka.init(keyPair.getPrivate());
        ka.doPhase(serverPub, true);
        sharedSecret = ka.generateSecret();
    }

    // Deriva clave AES + IV desde el secreto ECDH (SHA-256)
    public void deriveKeys() throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(sharedSecret);
        byte[] digest = md.digest(); // 32 bytes

        key = new byte[32];
        System.arraycopy(digest, 0, key, 0, 32);

        iv = new byte[16];
        // IV = primeros 16 bytes del hash del hash
        MessageDigest md2 = MessageDigest.getInstance("SHA-256");
        byte[] d2 = md2.digest(digest);
        System.arraycopy(d2, 0, iv, 0, 16);

        SecretKeySpec sk = new SecretKeySpec(key, "AES");
        encCipher = Cipher.getInstance("AES/CBC/NoPadding");
        decCipher = Cipher.getInstance("AES/CBC/NoPadding");
        encCipher.init(Cipher.ENCRYPT_MODE, sk, new IvParameterSpec(iv));
        decCipher.init(Cipher.DECRYPT_MODE, sk, new IvParameterSpec(iv));
        active = true;
    }

    // El checksum Bedrock: SHA-256 del payload + clave
    public byte[] checksum(byte[] payload) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(payload);
        md.update(key);
        return md.digest();
    }

    // Incrementa el IV como entero big-endian (comportamiento Bedrock)
    private void incrementIv(byte[] iv) {
        for (int i = iv.length - 1; i >= 0; i--) {
            if (++iv[i] != 0) break;
        }
    }

    public byte[] encrypt(byte[] payload) throws Exception {
        if (!active) return payload;
        byte[] ivCopy = iv.clone();
        encCipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                new IvParameterSpec(ivCopy));
        byte[] out = encCipher.doFinal(payload);
        incrementIv(iv);
        return out;
    }

    public byte[] decrypt(byte[] payload) throws Exception {
        if (!active) return payload;
        byte[] ivCopy = iv.clone();
        decCipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                new IvParameterSpec(ivCopy));
        byte[] out = decCipher.doFinal(payload);
        incrementIv(iv);
        return out;
    }

    public void reset() {
        active = false;
        sharedSecret = null;
        key = null;
        iv = null;
        keyPair = null;
    }
}
