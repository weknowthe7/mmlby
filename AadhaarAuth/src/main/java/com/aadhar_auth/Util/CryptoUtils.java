package com.aadhar_auth.Util;


import com.aadhar_auth.exception.EncryptionException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.crypto.engines.AESEngine;
import org.bouncycastle.crypto.modes.GCMBlockCipher;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.util.encoders.Hex;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Security;
import java.util.Base64;
import java.util.function.Function;

@Slf4j
@RequiredArgsConstructor
public final class CryptoUtils {
    private static final String PROVIDER = "BC";

    static {
        Security.addProvider(new BouncyCastleProvider());
    }


    public static SecretKey generateSessionKey(int bits) {
        try {
            KeyGenerator kg = KeyGenerator.getInstance("AES", PROVIDER);
            kg.init(bits);
            return kg.generateKey();
        } catch (Exception e) {
            throw new EncryptionException("Failed to generate session key", e);
        }
    }

    public static byte[] sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256", PROVIDER);
            return md.digest(data);
        } catch (Exception e) {
            throw new EncryptionException("SHA-256 generation failed", e);
        }
    }

    public static byte[] encryptUsingPublicKey(Key secretKey, String publicCertClasspath) {
        try {
            PublicKey pk = CertificateUtils.getPublicKey(publicCertClasspath);
            Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding", PROVIDER);
            cipher.init(Cipher.ENCRYPT_MODE, pk);
            return cipher.doFinal(secretKey.getEncoded());
        } catch (Exception e) {
            throw new EncryptionException("Public key encryption failed for " + publicCertClasspath, e);
        }
    }

    public static byte[] encryptAesCbc(byte[] input, Key key) {
        try {
            byte[] ivBytes = "uidaimaharashtra".getBytes(StandardCharsets.UTF_8);
            IvParameterSpec ivSpec = new IvParameterSpec(ivBytes);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS7Padding", PROVIDER);
            cipher.init(Cipher.ENCRYPT_MODE, key, ivSpec);
            return cipher.doFinal(input);
        } catch (Exception e) {
            throw new EncryptionException("AES/CBC encryption failed", e);
        }
    }

    public static byte[] encryptGcm(byte[] input, byte[] skey, byte[] iv, byte[] aad) {
        try {
            AEADParameters aeadParam = new AEADParameters(new KeyParameter(skey), AesAadIvUtil.AUTH_TAG_SIZE_BITS, iv, aad);
            GCMBlockCipher gcmb = new GCMBlockCipher(new AESEngine());
            gcmb.init(true, aeadParam);

            int outputSize = gcmb.getOutputSize(input.length);
            byte[] result = new byte[outputSize];
            int len = gcmb.processBytes(input, 0, input.length, result, 0);
            gcmb.doFinal(result, len);
            return result;
        } catch (Exception e) {
            throw new EncryptionException("AES/GCM encryption failed", e);
        }
    }

    public static String toHex(byte[] bytes) {
        return new String(Hex.encode(bytes));
    }

    // generic base64 helper demonstrating simple use of generics + Function
    public static <T> String base64Encode(T value, Function<T, byte[]> mapper) {
        byte[] bytes = mapper.apply(value);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
