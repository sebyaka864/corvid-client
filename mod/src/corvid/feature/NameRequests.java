package corvid.feature;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.mojang.authlib.GameProfile;

import net.minecraft.client.Minecraft;

/**
 * Friend requests by name. A request goes to a public topic named after the player, so it carries no friend code: only
 * a public key. The answer carries the friend code encrypted for that key (EC P-256 key agreement, AES-GCM), so codes
 * never travel in the open. Who sent a message is checked as servers check players: the sender tells Mojang's session
 * server it joined "server" sha1(message), and the reader asks whether that name did (it works for a few minutes, and
 * only for Microsoft accounts; older or offline-account messages show as not verified).
 */
final class NameRequests {
    static final String TOPIC = "corvid-name-v1-";

    private NameRequests() {
    }

    static String topic(String name) {
        return TOPIC + name.toLowerCase();
    }

    static String b64(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    static byte[] unb64(String s) {
        return Base64.getUrlDecoder().decode(s);
    }

    static KeyPair newKeys() throws java.security.GeneralSecurityException {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    static PublicKey publicKey(String b64) throws java.security.GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(unb64(b64)));
    }

    static PrivateKey privateKey(String b64) throws java.security.GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(unb64(b64)));
    }

    private static SecretKeySpec shared(PrivateKey own, PublicKey other) throws java.security.GeneralSecurityException {
        KeyAgreement a = KeyAgreement.getInstance("ECDH");
        a.init(own);
        a.doPhase(other, true);
        return new SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(a.generateSecret()), "AES");
    }

    /** `text` for the holder of `to`'s private key: a one-time public key, a nonce and the AES-GCM sealed text. */
    static String seal(PublicKey to, String text) throws java.security.GeneralSecurityException {
        KeyPair once = newKeys();
        byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, shared(once.getPrivate(), to), new GCMParameterSpec(128, nonce));
        byte[] sealed = c.doFinal(text.getBytes(StandardCharsets.UTF_8)), key = once.getPublic().getEncoded();
        return b64(ByteBuffer.allocate(2 + key.length + 12 + sealed.length).putShort((short) key.length).put(key).put(nonce).put(sealed).array());
    }

    static String open(PrivateKey own, String b64) throws java.security.GeneralSecurityException {
        ByteBuffer b = ByteBuffer.wrap(unb64(b64));
        byte[] key = new byte[b.getShort()], nonce = new byte[12];
        b.get(key).get(nonce);
        byte[] sealed = new byte[b.remaining()];
        b.get(sealed);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, shared(own, KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(key))),
                new GCMParameterSpec(128, nonce));
        return new String(c.doFinal(sealed), StandardCharsets.UTF_8);
    }

    /**
     * `text` between two friends: only they can make the key (each one's private key with the other's public one), so
     * who opens it also knows who wrote it. `way` is "sender>receiver", so a message cannot be sent back as an answer.
     */
    static String box(PrivateKey own, PublicKey friend, String way, String text) throws java.security.GeneralSecurityException {
        byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, shared(own, friend), new GCMParameterSpec(128, nonce));
        c.updateAAD(way.toLowerCase().getBytes(StandardCharsets.UTF_8));
        byte[] sealed = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
        return b64(ByteBuffer.allocate(12 + sealed.length).put(nonce).put(sealed).array());
    }

    static String unbox(PrivateKey own, PublicKey friend, String way, String b64) throws java.security.GeneralSecurityException {
        byte[] b = unb64(b64);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, shared(own, friend), new GCMParameterSpec(128, b, 0, 12));
        c.updateAAD(way.toLowerCase().getBytes(StandardCharsets.UTF_8));
        return new String(c.doFinal(b, 12, b.length - 12), StandardCharsets.UTF_8);
    }

    private static String serverId(String message) {
        try {
            return new BigInteger(MessageDigest.getInstance("SHA-1").digest(message.getBytes(StandardCharsets.UTF_8))).toString(16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Vouches for `message` with Mojang; false for offline accounts or when Mojang says no. */
    static boolean vouch(String message) {
        Minecraft mc = Minecraft.getMinecraft();
        try {
            mc.getSessionService().joinServer(mc.getSession().getProfile(), mc.getSession().getToken(), serverId(message));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** True when Mojang says `name` vouched for `message` lately. */
    static boolean vouched(String name, String message) {
        try {
            GameProfile p = Minecraft.getMinecraft().getSessionService().hasJoinedServer(new GameProfile(null, name), serverId(message));
            return p != null && name.equalsIgnoreCase(p.getName());
        } catch (Exception e) {
            return false;
        }
    }

    /** Self-test: a code sealed for a key opens with its private key and not with another. */
    static boolean check() {
        try {
            KeyPair a = newKeys(), b = newKeys();
            String sealed = seal(publicKey(b64(a.getPublic().getEncoded())), "abcdefghij012345");
            boolean opens = open(privateKey(b64(a.getPrivate().getEncoded())), sealed).equals("abcdefghij012345");
            boolean others;
            try {
                open(b.getPrivate(), sealed);
                others = true;
            } catch (java.security.GeneralSecurityException e) {
                others = false;
            }
            return opens && !others;
        } catch (java.security.GeneralSecurityException e) {
            return false;
        }
    }
}
