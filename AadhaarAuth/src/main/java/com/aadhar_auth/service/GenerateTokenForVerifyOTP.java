package com.aadhar_auth.service;

import org.bouncycastle.crypto.engines.AESEngine;
import org.bouncycastle.crypto.modes.GCMBlockCipher;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.util.encoders.Hex;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.security.Key;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.PublicKey;
import java.security.Security;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.Date;

@Service
public class GenerateTokenForVerifyOTP {

    private static String encUID;
    @Value("${kua.xmlnsURI}")
    private String kuaXmlns;

    public static byte[] generateIv(String ts) throws UnsupportedEncodingException {
        return AESCipher.getLastBits(ts, AESCipher.IV_SIZE_BITS / 8);
    }

    public static byte[] generateaad(String ts) throws UnsupportedEncodingException {
        return AESCipher.getLastBits(ts, AESCipher.AAD_SIZE_BITS / 8);
    }

    public String generateTknReqBodyForOtpVerification(String aadhaar, String otp, String uuid) throws Exception {

        Key key = generateSessionKey(256);
        String txnNo = "UKC:" + uuid;
        String token = generateToken(key, aadhaar, txnNo);
        System.out.println("Token : " + token);

        String kuaSKey = new String(org.bouncycastle.util.encoders.Base64
                .encode(encryptUsingPublicKEy(key, "JMENEW.cer")));

//        "/app/JMENEW.cer"
//        "C:\\Users\\LENOVO\\Downloads\\aadharkyc 2\\aadharkyc\\AadhaarAuth\\JMENEW.cer"
        System.out.println("KUASKEY : " + kuaSKey);

        Date date = new Date();
        String pattern = "yyyy-MM-dd'T'hh:mm:ss";
        SimpleDateFormat formatter = new SimpleDateFormat(pattern);
        String timeStamp = formatter.format(date);
        System.out.println("Timestamp : " + timeStamp);

        StringBuilder pidBlock = new StringBuilder();
        pidBlock.append(String.format("<Pid ts=\"%s\" ver=\"2.0\" wadh=\"\">", timeStamp));
        pidBlock.append("<Pv otp=\"").append(otp).append("\"/>");
        pidBlock.append("</Pid>");

        byte[] pid_blockHash = encrypt2_5(pidBlock.toString().getBytes(), key.getEncoded(), timeStamp);
        String encryptPIDBlock = new String(org.bouncycastle.util.encoders.Base64.encode(pid_blockHash));
        String sKey = new String(org.bouncycastle.util.encoders.Base64.encode(encryptUsingPublicKEy(key, "uidai_authprod.cer")));
//        "C:\\Users\\LENOVO\\Downloads\\aadharkyc 2\\aadharkyc\\uidai_authprod.cer"
///app/uidai_authprod.cer
//        C:\Users\LENOVO\Desktop\laadki behan\aadharkyc\AadhaarAuth\JMENEW.cer
        byte[] iv = AESCipher.generateIv(timeStamp);
        byte[] aad = AESCipher.generateAad(timeStamp);
        System.out.println(pidBlock.toString());
        System.out.println("Data : " + encryptPIDBlock);
        System.out.println("SKEY : " + sKey);

        byte[] encPidHash = generateSha256Hash(pidBlock.toString().getBytes());
        byte[] encHashPIDBlock = encryptDecryptUsingSessionKey(encPidHash, key.getEncoded(), timeStamp, iv, aad);

        String encryptHashPIDBlock = new String(org.bouncycastle.util.encoders.Base64.encode(encHashPIDBlock));

        System.out.println("Hash PID BLOCK : " + encryptHashPIDBlock);

        StringBuilder xmlBuilder = new StringBuilder();
        xmlBuilder.append("<KUAData xmlns=\"").append(kuaXmlns).append("\">");
        xmlBuilder.append("<uid>").append(encUID).append("</uid>");
        xmlBuilder.append("<appCode>KYCApp</appCode>");
        xmlBuilder.append("<Token>").append(token).append("</Token>");
        xmlBuilder.append("<KUASkey>").append(kuaSKey).append("</KUASkey>");
        xmlBuilder.append("<sa>PWCDG23066</sa>");
        xmlBuilder.append("<saTxn>").append(txnNo).append("</saTxn>");
        xmlBuilder.append("<Data type=\"X\">").append(encryptPIDBlock).append("</Data>");
        xmlBuilder.append("<Hmac>").append(encryptHashPIDBlock).append("</Hmac>");
        xmlBuilder.append("<Skey ci=\"20250923\">").append(sKey).append("</Skey>");
        xmlBuilder.append("<Uses otp=\"y\" pin=\"n\" bio=\"n\" pfa=\"n\" pa=\"n\" pi=\"n\"/>");
        xmlBuilder.append("<Meta rdsId=\"\" rdsVer=\"\" dpId=\"\" dc=\"\" mi=\"\" mc=\"\"/>");
        xmlBuilder.append("<type>A</type>");
        xmlBuilder.append("<rc>Y</rc>");
        xmlBuilder.append("<lr>Y</lr>");
        xmlBuilder.append("<pfr>N</pfr>");
        xmlBuilder.append("</KUAData>");

        return xmlBuilder.toString();
    }

    public static Key generateSessionKey(int n) throws NoSuchAlgorithmException, NoSuchProviderException {
        SecretKey key = null;
        try {
            KeyGenerator kgen = KeyGenerator.getInstance("AES", "BC");
            //KeyGenerator kgen = KeyGenerator.getInstance("AES");
            kgen.init(n);
            key = kgen.generateKey();
        } catch (Exception e) {
            e.printStackTrace();
        }
        return key;
    }

    private static String generateToken(Key key, String aadhaar, String txnNo) throws Exception {

        encUID = new String(org.bouncycastle.util.encoders.Base64.encode(Encrypt(aadhaar.getBytes(), key)));

        String PasswordUID = new String(org.bouncycastle.util.encoders.Base64.encode(Encrypt("women@123".getBytes(), key)));

        String encodedkey = Base64.getEncoder().encodeToString(key.getEncoded());

        String HA256KeyValue = byteArray2Hex(generateSha256Hash(encodedkey.getBytes()));

        System.out.println("txn value in kua : " + txnNo);
        String hashTxn = byteArray2Hex(generateSha256Hash(txnNo.getBytes()));

        System.out.println("PasswordUID :" + PasswordUID);
        System.out.println("encUID :" + encUID);
        System.out.println("HA256KeyValue :" + HA256KeyValue);
        System.out.println("hashTxn :" + hashTxn);

        String token = PasswordUID + "~" + encUID + "~" + HA256KeyValue + "~" + hashTxn;

        String generatedToken = byteArray2Hex(generateSha256Hash(token.toLowerCase().getBytes()));

        return generatedToken;

    }

    public static byte[] encryptUsingPublicKEy(Key sesKey, String pubKey) throws Exception {
        byte[] sessKeys = sesKey.getEncoded();
        PublicKey pbKey = getPublicKey(pubKey);
        Cipher pkCipher = Cipher.getInstance("RSA/ECB/PKCS1Padding", "BC");
        pkCipher.init(Cipher.ENCRYPT_MODE, pbKey);
        byte[] encData = pkCipher.doFinal(sessKeys);
        return encData;
    }

    public static byte[] encrypt2_5(byte[] input, byte[] skey, String timestamp) throws Exception {
        byte[] packedCipherData = null;
        try {

            byte[] iv = AESCipher.generateIv(timestamp);
            byte[] aad = AESCipher.generateAad(timestamp);

            byte[] cipherText = encryptDecryptUsingSessionKey(input, skey, timestamp, iv, aad);
            byte[] tsInBytes = timestamp.getBytes("UTF-8");

            packedCipherData = new byte[cipherText.length + tsInBytes.length];

//			Arrays.copy(tsInBytes, 0, packedCipherData, 0, tsInBytes.length);
//			Arrays.copy(cipherText,0, packedCipherData, tsInBytes.length,cipherText.length);

            System.arraycopy(tsInBytes, 0, packedCipherData, 0, tsInBytes.length);
            System.arraycopy(cipherText, 0, packedCipherData, tsInBytes.length, cipherText.length);
        } catch (Exception e) {
            e.printStackTrace();
        }

        return packedCipherData;
    }

    public static byte[] generateSha256Hash(byte[] message) {
        String algorithm = "SHA-256";
        String SECURITY_PROVIDER = "BC";

        byte[] hash = null;

        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance(algorithm, SECURITY_PROVIDER);
            digest.reset();
            hash = digest.digest(message);
        } catch (Exception e) {
            e.printStackTrace();
        }

        return hash;
    }

    public static byte[] encryptDecryptUsingSessionKey(byte[] input, byte[] skey, String timestamp, byte[] iv, byte[] aad) throws Exception {
        byte[] result = null;
        try {
            AEADParameters aeadParam = new AEADParameters(new KeyParameter(skey), AESCipher.AUTH_TAG_SIZE_BITS, iv,
                    aad);
            GCMBlockCipher gcmb = new GCMBlockCipher(new AESEngine());
            gcmb.init(true, aeadParam);

            int outputSize = gcmb.getOutputSize(input.length);
            result = new byte[outputSize];

            int processLen = gcmb.processBytes(input, 0, input.length, result, 0);

            gcmb.doFinal(result, processLen);
        } catch (Exception e) {
            e.printStackTrace();
        }

        return result;
    }

    public static byte[] Encrypt(byte[] input, Key skey) throws Exception {
        byte[] encrypted = null;
        byte[] ivc = "uidaimaharashtra".getBytes();
        IvParameterSpec ivspec = null;
        try {
            Security.addProvider(new BouncyCastleProvider());
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS7Padding", "BC");
            ivspec = new IvParameterSpec(ivc);
            cipher.init(Cipher.ENCRYPT_MODE, skey, ivspec);
            encrypted = cipher.doFinal(input);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return encrypted;
    }

    ;

    private static String byteArray2Hex(byte[] generateSha256Hash) {
        return new String(Hex.encode(generateSha256Hash));
    }

    public static PublicKey getPublicKey(String publicFile) {
        final String CERTIFICATE_TYPE = "X.509";
        PublicKey publicKey;
        final String JCE_PROVIDER = "BC";
        InputStream fileInputStream = null;
        try {
            CertificateFactory certFactory = CertificateFactory.getInstance(CERTIFICATE_TYPE, JCE_PROVIDER);
            ClassPathResource classPathResource = new ClassPathResource(publicFile);
            fileInputStream = classPathResource.getInputStream();
//            fileInputStream = new FileInputStream(new File(publicFile));
            X509Certificate cert = (X509Certificate) certFactory.generateCertificate(fileInputStream);
            publicKey = cert.getPublicKey();
            return publicKey;
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Could not intialize encryption module", e);
        } finally {
            if (fileInputStream != null) {
                try {
                    fileInputStream.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }

    }
}
