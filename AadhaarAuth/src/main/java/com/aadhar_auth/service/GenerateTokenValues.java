package com.aadhar_auth.service;

import lombok.RequiredArgsConstructor;
import org.bouncycastle.crypto.engines.AESEngine;
import org.bouncycastle.crypto.modes.GCMBlockCipher;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.util.encoders.Hex;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import java.io.*;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Random;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;

@Service
public class GenerateTokenValues {

    @Value("${aua.xmlnsURI}")
    private String xmlnsURI;

    @Value("${aua.version}")
    private String version;

    @Value("${aua.subAUACode}")
    private String subAUACode;

    @Value("${aua.reqType}")
    private String reqType;

    @Value("${aua.deviceId}")
    private String deviceId;

    @Value("${aua.type}")
    private String type;

    @Value("${aua.ch}")
    private String chapter;

    static Random random = new Random();

    private static String generateUniqueTxnId() {
        String timestamp = new SimpleDateFormat("yyyyMMddHHmmssSSS").format(new Date());
        String randomTxnNO = String.valueOf(random.nextInt(1000000)); // Adjust the upper limit as needed
//        UUID uuid = UUID.randomUUID();
        return "OTP-Alpha-" + timestamp + "-" + randomTxnNO;// + "-" + uuid;
    }



    static String txn = generateUniqueTxnId();

    private static String encUID;

    


    public JSONObject GenerateTokenValuesUsignAadhar(String aadhar, String sauCodeString) throws Exception {

        String txnNumber = generateUniqueTxnId();
        Key key = generateSessionKey(256);
        String token = generateToken(key, aadhar, txnNumber);
       

        String kuaSKey = new String(org.bouncycastle.util.encoders.Base64.encode(encryptUsingPublicKEy(key,"/Users/suryakant/Desktop/suryakant/Development/Vineet/LadkiBahinYojana/Code/Aadhaarkyc/DIT.cer")));
         System.out.println("KUASKEY : " + kuaSKey);

        StringBuilder pidBlock = new StringBuilder();
        AESCipher aesCipher = new AESCipher();
        String timeStamp = aesCipher.getCurrentISOTimeInUTF8();
        pidBlock.append("<Pid ts=\"" + timeStamp + "\" ver=\"2.0\"wadh=\"\">");
        pidBlock.append("<Demo lang=\"\">");
        pidBlock.append("<Pi ms=\"\" mv=\"\" name=\"\" lname=\"\" lmv=\"\" gender=\"\" dob=\"\" dobt=\"\" \r\n"
                + "				age=\"\" phone=\"\" email=\"\"/>\r\n"
                + "				<Pa ms=\"E\" co=\"\" house=\"\" street=\"\" lm=\"\" loc=\"\" \r\n"
                + "				 vtc=\"\" subdist=\"\" dist=\"\" state=\"\" country=\"\" pc=\"\" po=\"\"/>\r\n"
                + "				<Pfa ms=\"E\" mv=\"\" av=\"\" lav=\"\" lmv=\"\"/>\r\n"
                + "				</Demo>");
        pidBlock.append("<Biosdih=\"\">");
        pidBlock.append("<Bio type=\"\" posh=\"\" bs=\"\"></Bio>\r\n" + "				</Bios>");
        pidBlock.append("<Pv otp=\"" + 5656 + " \"pin=\"\"/>");
        pidBlock.append("</Pid>");

        byte[] pid_blockHash = encrypt2_5(pidBlock.toString().getBytes(), key.getEncoded(), timeStamp);
//        String encryptPIDBlock = new String(org.bouncycastle.util.encoders.Base64.encode(pid_blockHash));
//        String sKey =
//                new String(org.bouncycastle.util.encoders.Base64.encode(encryptUsingPublicKEy(key
//                        , "/opt/aadharkyc/AadhaarAuth/uidai_auth_preprod.cer")));

        byte[] iv = generateIv(timeStamp);
        byte[] aad = generateaad(timeStamp);


        // System.out.println("OTP-Alpha-"+randomTxnNO);
        // System.out.println("Data : " + encryptPIDBlock);
        // System.out.println("SKEY : " + sKey);

        byte[] encHashPIDBlock = encryptDecryptUsingSessionKey(pid_blockHash, key.getEncoded(), timeStamp, iv, aad);

        String encryptHashPIDBlock = byteArray2Hex(generateSha256Hash(encHashPIDBlock));

        System.out.println("Hash PID BLOCK : " + encryptHashPIDBlock);

        StringBuilder xmlBuilder = new StringBuilder();
        xmlBuilder.append("<Auth xmlns=\"").append(xmlnsURI).append("\">");
        xmlBuilder.append("<Txn>").append(txnNumber).append("</Txn>");
        xmlBuilder.append("<Ver>").append(version).append("</Ver>");
        xmlBuilder.append("<SubAUACode>").append(sauCodeString).append("</SubAUACode>");
        xmlBuilder.append("<AUAToken>").append(token).append("</AUAToken>");
        xmlBuilder.append("<AUASkey>").append(kuaSKey).append("</AUASkey>");
        xmlBuilder.append("<ReqType>").append(reqType).append("</ReqType>");
        xmlBuilder.append("<DeviceId>").append(deviceId).append("</DeviceId>");
        xmlBuilder.append("<UID>").append(encUID).append("</UID>");
        xmlBuilder.append("<type>").append(type).append("</type>");
        xmlBuilder.append("<Ch>01</Ch>");
        xmlBuilder.append("</Auth>");

        String xmlRequest = xmlBuilder.toString();
        JSONObject jsonObjectResponse = new JSONObject();
        jsonObjectResponse.put("txn", txnNumber);
        jsonObjectResponse.put("xmlRequest", xmlRequest);
        return jsonObjectResponse;
    }

    private static String generateToken(Key key, String aadhar, String txnNumber) throws Exception {

         encUID =
                new String(org.bouncycastle.util.encoders.Base64.encode(Encrypt(aadhar.getBytes(),
                        key)));

        String PasswordUID = new String(org.bouncycastle.util.encoders.Base64.encode(Encrypt("test@123".getBytes(), key)));

        String encodedkey = Base64.getEncoder().encodeToString(key.getEncoded());

        String HA256KeyValue = byteArray2Hex(generateSha256Hash(encodedkey.getBytes()));

//        System.out.println("txn in aua : " + txn);
//        String hashTxn = byteArray2Hex(generateSha256Hash((txn).getBytes()));

        System.out.println("txn in aua : " + txnNumber);
        String hashTxn = byteArray2Hex(generateSha256Hash((txnNumber).getBytes()));

        System.out.println("PasswordUID :" + PasswordUID);
        System.out.println("encUID :" + encUID);
        System.out.println("HA256KeyValue :" + HA256KeyValue);
        System.out.println("hashTxn :" + hashTxn);

        String token = PasswordUID + "~" + encUID + "~" + HA256KeyValue + "~" + hashTxn;

        String generatedToken = byteArray2Hex(generateSha256Hash(token.toLowerCase().getBytes()));

        return generatedToken;

    }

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
            fileInputStream = new FileInputStream(new File(publicFile));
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

            byte[] iv = generateIv(timestamp);
            byte[] aad = generateaad(timestamp);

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

    public static byte[] generateIv(String ts) throws UnsupportedEncodingException {
        return AESCipher.getLastBits(ts, AESCipher.IV_SIZE_BITS / 8);
    }

    ;

    public static byte[] generateaad(String ts) throws UnsupportedEncodingException {
        return AESCipher.getLastBits(ts, AESCipher.AAD_SIZE_BITS / 8);
    }

    public static byte[] encryptDecryptUsingSessionKey(byte[] input, byte[] skey, String timestamp, byte[] iv, byte[] aad) throws Exception {
        byte[] result = null;
        try {
            AEADParameters aeadParam = new AEADParameters(new KeyParameter(skey), AESCipher.AUTH_TAG_SIZE_BITS, iv, aad);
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
}
