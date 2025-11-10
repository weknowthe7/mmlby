package com.aadhar_auth.Util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Slf4j
@Component
public class AESUtil {

    @Value("${aes.secret-key}")
    private String secretKey;

    @Value("${aes.init-vector}")
    private String initVector;

    public String encrypt(String data) {
        try {
            byte[] decodedKey = Base64.getDecoder().decode(secretKey);
            SecretKeySpec secretKeySpec = new SecretKeySpec(decodedKey, "AES");

            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            IvParameterSpec iv = new IvParameterSpec(initVector.getBytes(StandardCharsets.UTF_8));

            cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, iv);
            byte[] encrypted = cipher.doFinal(data.getBytes(StandardCharsets.UTF_8));

            return Base64.getEncoder().encodeToString(encrypted);

        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            throw new RuntimeException("Error occurred while encrypting data: " + ex.getMessage(), ex);
        }
    }

    public String decrypt(String encryptedData) {
        try {
            byte[] decodedKey = Base64.getDecoder().decode(secretKey);
            SecretKeySpec secretKeySpec = new SecretKeySpec(decodedKey, "AES");

            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            IvParameterSpec iv = new IvParameterSpec(initVector.getBytes(StandardCharsets.UTF_8));

            cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, iv);
            byte[] original = cipher.doFinal(Base64.getDecoder().decode(encryptedData));

            return new String(original, StandardCharsets.UTF_8);

        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            throw new RuntimeException("Error occurred while decrypting data: " + ex.getMessage(), ex);
        }
    }
}
