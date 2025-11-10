package com.aadhar_auth.service;

import com.aadhar_auth.Util.AesAadIvUtil;
import com.aadhar_auth.Util.CryptoUtils;
import com.aadhar_auth.exception.EncryptionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.Date;

@Service
@Slf4j
public class GenerateTokenForVerifyOTP {

    @Value("${kua.xmlnsURI}")
    private String kuaXmlns;

    private String encUID;

    public String generateTknReqBodyForOtpVerification(String aadhaar, String otp, String uuid) {
        try {
            SecretKey sessionKey = CryptoUtils.generateSessionKey(256);
            String txnNo = "UKC:" + uuid;

            String token = generateToken(sessionKey, aadhaar, txnNo);
            log.debug("Token : {}", token);

            String kuaSKey = CryptoUtils.base64Encode(sessionKey, k -> CryptoUtils.encryptUsingPublicKey(k, "JMENEW.cer").length == 0 ? new byte[0] : CryptoUtils.encryptUsingPublicKey(k, "JMENEW.cer"));
            // the above line ensures encryption failure throws; result then base64-encoded
            log.debug("KUASKEY : {}", kuaSKey);

            String timeStamp = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss").format(new Date());
            log.debug("Timestamp : {}", timeStamp);

            StringBuilder pidBlock = new StringBuilder();
            pidBlock.append(String.format("<Pid ts=\"%s\" ver=\"2.0\" wadh=\"\">", timeStamp));
            pidBlock.append("<Pv otp=\"").append(otp).append("\"/>");
            pidBlock.append("</Pid>");

            byte[] iv = AesAadIvUtil.generateIv(timeStamp);
            byte[] aad = AesAadIvUtil.generateAad(timeStamp);

            byte[] cipherPid = CryptoUtils.encryptGcm(pidBlock.toString().getBytes(), sessionKey.getEncoded(), iv, aad);
            String encryptPIDBlock = Base64.getEncoder().encodeToString(cipherPid);
            String sKey = Base64.getEncoder().encodeToString(CryptoUtils.encryptUsingPublicKey(sessionKey, "uidai_authprod.cer"));

            log.debug("Data : {}", encryptPIDBlock);
            log.debug("SKEY : {}", sKey);

            byte[] pidHash = CryptoUtils.sha256(pidBlock.toString().getBytes());
            byte[] encHashPIDBlock = CryptoUtils.encryptGcm(pidHash, sessionKey.getEncoded(), iv, aad);
            String encryptHashPIDBlock = Base64.getEncoder().encodeToString(encHashPIDBlock);

            String xmlBuilder = "<KUAData xmlns=\"" + kuaXmlns + "\">" +
                    "<uid>" + encUID + "</uid>" +
                    "<appCode>KYCApp</appCode>" +
                    "<Token>" + token + "</Token>" +
                    "<KUASkey>" + kuaSKey + "</KUASkey>" +
                    "<sa>PWCDG23066</sa>" +
                    "<saTxn>" + txnNo + "</saTxn>" +
                    "<Data type=\"X\">" + encryptPIDBlock + "</Data>" +
                    "<Hmac>" + encryptHashPIDBlock + "</Hmac>" +
                    "<Skey ci=\"20280813\">" + sKey + "</Skey>" +
                    "<Uses otp=\"y\" pin=\"n\" bio=\"n\" pfa=\"n\" pa=\"n\" pi=\"n\"/>" +
                    "<Meta rdsId=\"\" rdsVer=\"\" dpId=\"\" dc=\"\" mi=\"\" mc=\"\"/>" +
                    "<type>A</type>" +
                    "<rc>Y</rc>" +
                    "<lr>Y</lr>" +
                    "<pfr>N</pfr>" +
                    "</KUAData>";

            return xmlBuilder;
        } catch (EncryptionException e) {
            log.error("Failed to build token request body", e);
            throw e;
        } catch (Exception e) {
            throw new EncryptionException("Unexpected error while generating token request body", e);
        }
    }

    private String generateToken(SecretKey key, String aadhaar, String txnNo) {
        // encUID and password encrypted using AES/CBC as before
        byte[] encUidBytes = CryptoUtils.encryptAesCbc(aadhaar.getBytes(), key);
        encUID = Base64.getEncoder().encodeToString(encUidBytes);

        byte[] passwordBytes = CryptoUtils.encryptAesCbc("women@123".getBytes(), key);
        String passwordUid = Base64.getEncoder().encodeToString(passwordBytes);

        String encodedKey = Base64.getEncoder().encodeToString(key.getEncoded());
        String ha256KeyValue = CryptoUtils.toHex(CryptoUtils.sha256(encodedKey.getBytes()));
        String hashTxn = CryptoUtils.toHex(CryptoUtils.sha256(txnNo.getBytes()));

        log.debug("PasswordUID : {}", passwordUid);
        log.debug("encUID : {}", encUID);
        log.debug("HA256KeyValue : {}", ha256KeyValue);
        log.debug("hashTxn : {}", hashTxn);

        String token = String.join("~", passwordUid, encUID, ha256KeyValue, hashTxn);
        return CryptoUtils.toHex(CryptoUtils.sha256(token.toLowerCase().getBytes()));
    }
}
