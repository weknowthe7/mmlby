//package com.aadhar_auth.service;
//
//import java.io.File;
//import java.io.FileInputStream;
//import java.io.IOException;
//import java.io.InputStream;
//import java.security.Key;
//import java.security.MessageDigest;
//import java.security.NoSuchAlgorithmException;
//import java.security.NoSuchProviderException;
//import java.security.PublicKey;
//import java.security.Security;
//import java.security.cert.CertificateFactory;
//import java.security.cert.X509Certificate;
//import java.util.Base64;
//import java.util.Random;
//
//import javax.crypto.Cipher;
//import javax.crypto.KeyGenerator;
//import javax.crypto.SecretKey;
//import javax.crypto.spec.IvParameterSpec;
//
//import org.bouncycastle.jce.provider.BouncyCastleProvider;
//import org.bouncycastle.util.encoders.Hex;
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//import org.springframework.stereotype.Service;
//
//import java.util.Base64;
//
//@Service
//public class Token {
//
//    private static final Logger log = LoggerFactory.getLogger(Token.class);
//
//    public String GenerateTokenString(String uid) throws Exception {
//
//        String UID = uid.trim();
//
//        String uidai = UID;
//        String pass="women@123";
//
//        //Get session key
//        System.out.print("mai called");
//        Key sesKey = generateSessionKey();
//
//        //Encrypt & encode uidai using ses key
//        String encUidai = new String(org.bouncycastle.util.encoders.Base64.encode(Encrypt(uidai.getBytes(), sesKey)));
//        //Encrypt & encode password using ses key
//        String PasswordUID =  new String(org.bouncycastle.util.encoders.Base64.encode(Encrypt(pass.getBytes(), sesKey)));
//
//        //byte[] encodUID=encUidai.getBytes();
//        //String uid2=new BASE64Encoder().encode(encodUID);
//        String incodedkey = Base64.getEncoder().encodeToString(sesKey.getEncoded());
//        byte[] _HA256KeyValue = generateSha256Hash(incodedkey.getBytes());
//        String HA256KeyValue = byteArray2Hex(_HA256KeyValue);
//
//        Random randomNo = new Random();
//        long randomTxnNO = randomNo.nextInt(999999999);
//        String txnId = "SESD:" + randomTxnNO;
//
//        byte[] _HA256saTxn = generateSha256Hash(txnId.getBytes());
//        String HA256saTxn = byteArray2Hex(_HA256saTxn);
//
//        String aa = PasswordUID + "~" + encUidai + "~" + HA256KeyValue + "~" + HA256saTxn;
//
//        String AuAToken=aa.toLowerCase();
//        aa = aa.toLowerCase();
//        byte[] _Token = generateSha256Hash(aa.getBytes());
//        String Token = byteArray2Hex(_Token);
//
//
//        String auaSKey =
//                new String(org.bouncycastle.util.encoders.Base64.encode(encryptUsingPublicKEy(sesKey,"D:\\Aadhar\\JMENEW.cer")));
//
//        String SKey =
//                new String(org.bouncycastle.util.encoders.Base64.encode(encryptUsingPublicKEy(sesKey,"D:\\Aadhar\\uidai_authprod.cer")));
//        // System.out.println("Encrypted key: "+auaSKey+ " & length: "+auaSKey.length());
/// /	  	StringBuilder build2 = new StringBuilder();
/// /	      build2.append("<Auth xmlns=\"http://aua.maharashtra.gov.in/auth/gom-auth-request\">");
/// /	      build2.append("<uid='' rc='' tid='' ac='' sa='' ver='' txn='"+txnId+"' lk='' ");
/// /	      build2.append("<Uses pi='' pa='' pfa='' bio='' bt='' pin='' otp=''/>");
/// /	      build2.append("<Device rdsId='' rdsVer='' dpId='' dc='' mi='' mc='' />");
/// /	      build2.append("<Skey ci=''>encrypted and encoded session key</Skey>");
/// /	      build2.append("<Hmac>SHA-256 Hash of Pid block, encrypted and then encoded</Hmac>");
/// /	      build2.append("<Data type='X|P'>encrypted PID block</Data>");
/// /	      build2.append("<Signature>Digital signature of AUA</Signature>");
/// /	      build2.append("</Auth>");
//        System.out.println("EnUid"+ encUidai);
//        System.out.println("aussKey" + auaSKey);
//        System.out.println("AuA Token " + AuAToken);
//        return Token+","+byteArray2Hex(sesKey.getEncoded())+","+txnId+","+aa+","+auaSKey+","+SKey+encUidai;
//
//
//    }
//
//    public static byte[] generateSha256Hash(byte[] message) {
//        String algorithm = "SHA-256";
//        String SECURITY_PROVIDER = "BC";
//
//        byte[] hash = null;
//
//        MessageDigest digest;
//        try {
//            digest = MessageDigest.getInstance(algorithm, SECURITY_PROVIDER);
//            digest.reset();
//            hash = digest.digest(message);
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//
//        return hash;
//    }
//
//    public static Key generateSessionKey() throws NoSuchAlgorithmException, NoSuchProviderException {
//
//        KeyGenerator kgen = KeyGenerator.getInstance("AES", "BC");
//        kgen.init(256);
//        SecretKey key = kgen.generateKey();
//
//        return key;
//    }
//
//    public static byte[] Encrypt(byte[] input, Key skey) throws Exception {
//
//        byte[] ivc = "uidaimaharashtra".getBytes();
//        IvParameterSpec ivspec = new IvParameterSpec(ivc);
//        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS7Padding","BC");
//
//        Security.addProvider(new BouncyCastleProvider());
//
//
//
//        cipher.init(Cipher.ENCRYPT_MODE, skey,ivspec);
//        byte[] encrypted = cipher.doFinal(input);
//        return encrypted;
//    }
//
//    public static String byteArray2Hex(final byte[] hash) {
//        return new String(Hex.encode(hash));
//    }
//
//    public static byte[] encryptUsingPublicKEy(Key sesKey, String publicFile) throws Exception {
//        byte[] sessKeys = sesKey.getEncoded();
//        PublicKey pbKey = getPublicKey(publicFile);
//        Cipher pkCipher = Cipher.getInstance("RSA/ECB/PKCS1Padding", "BC");
//        pkCipher.init(Cipher.ENCRYPT_MODE, pbKey);
//        byte[] encData = pkCipher.doFinal(sessKeys);
//        return encData;
//    }
//
//    public static PublicKey getPublicKey(String publicFile) throws Exception {
//
//        final String CERTIFICATE_TYPE = "X.509";
//        PublicKey publicKey;
//
//        final String JCE_PROVIDER = "BC";
//
//        InputStream fileInputStream = null;
//        try {
//            CertificateFactory certFactory = CertificateFactory.getInstance(CERTIFICATE_TYPE,JCE_PROVIDER);
//            fileInputStream = new FileInputStream(new File(publicFile));
//            X509Certificate cert = (X509Certificate) certFactory.generateCertificate(fileInputStream);
//            publicKey = cert.getPublicKey();
//            //System.out.println("pub Key: "+new String(Base64.encode(cert.getPublicKey().getEncoded())));
//            return publicKey;
//        } catch (Exception e) {
//            e.printStackTrace();
//            //System.out.println("Exception --> Could not initialize encryption module: "+e);
//            throw new RuntimeException("Could not intialize encryption module", e);
//        } finally {
//            if (fileInputStream != null) {
//                try {
//                    fileInputStream.close();
//                } catch (IOException e) {
//                    e.printStackTrace();
//                }
//            }
//        }
//
//    }
//
//
//}
//
