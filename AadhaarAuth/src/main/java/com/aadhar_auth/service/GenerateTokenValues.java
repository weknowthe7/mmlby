package com.aadhar_auth.service;

import com.aadhar_auth.Util.AesAadIvUtil;
import com.aadhar_auth.Util.CryptoUtils;
import com.aadhar_auth.exception.EncryptionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Service
public class GenerateTokenValues {
    private static final Logger log = LoggerFactory.getLogger(GenerateTokenValues.class);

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

    private String encUID;

    public String generateTokenValuesUsingAadhar(String aadhar, String txnNo) {
        try {
            SecretKey sessionKey = CryptoUtils.generateSessionKey(256);
            String token = generateToken(sessionKey, aadhar, txnNo);
            log.debug("Token : {}", token);

            String kuaSKey = CryptoUtils.base64Encode(sessionKey,
                    k -> CryptoUtils.encryptUsingPublicKey(k, "JMENEW.cer"));
            log.debug("KUASKEY : {}", kuaSKey);

            // build pid block (kept similar structure as original)
            AesAadIvUtil.getLastBits(timeStampPlaceholder(), 0);
            String timeStamp = timeStampPlaceholder();
            StringBuilder pidBlock = new StringBuilder();
            pidBlock.append("<Pid ts=\"").append(timeStamp).append("\" ver=\"2.0\" wadh=\"\">");
            pidBlock.append("<Demo lang=\"\">");
            pidBlock.append("<Pi ms=\"\" mv=\"\" name=\"\" lname=\"\" lmv=\"\" gender=\"\" dob=\"\" dobt=\"\" ")
                    .append("age=\"\" phone=\"\" email=\"\"/>");
            pidBlock.append("<Pa ms=\"E\" co=\"\" house=\"\" street=\"\" lm=\"\" loc=\"\" ")
                    .append("vtc=\"\" subdist=\"\" dist=\"\" state=\"\" country=\"\" pc=\"\" po=\"\"/>");
            pidBlock.append("<Pfa ms=\"E\" mv=\"\" av=\"\" lav=\"\" lmv=\"\"/>");
            pidBlock.append("</Demo>");
            pidBlock.append("<Bios></Bios>");
            pidBlock.append("<Pv otp=\"").append(5656).append("\" pin=\"\"/>");
            pidBlock.append("</Pid>");

            byte[] iv = AesAadIvUtil.generateIv(timeStamp);
            byte[] aad = AesAadIvUtil.generateAad(timeStamp);

            byte[] cipherPid = CryptoUtils.encryptGcm(pidBlock.toString().getBytes(StandardCharsets.UTF_8),
                    sessionKey.getEncoded(), iv, aad);
            String encryptPIDBlock = Base64.getEncoder().encodeToString(cipherPid);

            String sKey = Base64.getEncoder().encodeToString(CryptoUtils.encryptUsingPublicKey(sessionKey, "uidai_authprod.cer"));

            log.debug("Data : {}", encryptPIDBlock);
            log.debug("SKEY : {}", sKey);

            byte[] pidHash = CryptoUtils.sha256(pidBlock.toString().getBytes(StandardCharsets.UTF_8));
            byte[] encHashPIDBlock = CryptoUtils.encryptGcm(pidHash, sessionKey.getEncoded(), iv, aad);
            String encryptHashPIDBlock = Base64.getEncoder().encodeToString(encHashPIDBlock);

            return "<Auth xmlns=\"" + xmlnsURI + "\">" +
                    "<Txn>" + txnNo + "</Txn>" +
                    "<Ver>" + version + "</Ver>" +
                    "<SubAUACode>" + (subAUACode != null ? subAUACode : "PWCDG23066") + "</SubAUACode>" +
                    "<AUAToken>" + token + "</AUAToken>" +
                    "<AUASkey>" + kuaSKey + "</AUASkey>" +
                    "<ReqType>" + reqType + "</ReqType>" +
                    "<DeviceId>" + deviceId + "</DeviceId>" +
                    "<UID>" + encUID + "</UID>" +
                    "<type>" + type + "</type>" +
                    "<Ch>" + (chapter != null ? chapter : "01") + "</Ch>" +
                    "</Auth>";
        } catch (EncryptionException e) {
            log.error("Failed to build AUA token request body", e);
            throw e;
        } catch (Exception e) {
            throw new EncryptionException("Unexpected error while generating AUA token values", e);
        }
    }

    private String generateToken(SecretKey key, String aadhar, String txnNo) {
        try {
            byte[] encUidBytes = CryptoUtils.encryptAesCbc(aadhar.getBytes(StandardCharsets.UTF_8), key);
            encUID = Base64.getEncoder().encodeToString(encUidBytes);

            byte[] passwordBytes = CryptoUtils.encryptAesCbc("women@123".getBytes(StandardCharsets.UTF_8), key);
            String passwordUid = Base64.getEncoder().encodeToString(passwordBytes);

            String encodedKey = Base64.getEncoder().encodeToString(key.getEncoded());
            String ha256KeyValue = CryptoUtils.toHex(CryptoUtils.sha256(encodedKey.getBytes(StandardCharsets.UTF_8)));
            String hashTxn = CryptoUtils.toHex(CryptoUtils.sha256(txnNo.getBytes(StandardCharsets.UTF_8)));

            log.debug("PasswordUID : {}", passwordUid);
            log.debug("encUID : {}", encUID);
            log.debug("HA256KeyValue : {}", ha256KeyValue);
            log.debug("hashTxn : {}", hashTxn);

            String token = String.join("~", passwordUid, encUID, ha256KeyValue, hashTxn);
            return CryptoUtils.toHex(CryptoUtils.sha256(token.toLowerCase().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new EncryptionException("Failed to generate token", e);
        }
    }

    // placeholder helper to keep timestamp generation centralized; replace with proper ISO timestamp generator if available
    private String timeStampPlaceholder() {
        // original relied on AESCipher.getCurrentISOTimeInUTF8(); replicate simple ISO-like timestamp minimally
        return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
                .withZone(java.time.ZoneId.systemDefault())
                .format(java.time.Instant.now());
    }
}
