package com.aadhar_auth.service;

/*******************************************************************************
 * DISCLAIMER: The sample code or utility or tool described herein
 *    is provided on an "as is" basis, without warranty of any kind.
 *    UIDAI does not warrant or guarantee the individual success
 *    developers may have in implementing the sample code on their
 *    environment.
 *
 *    UIDAI does not warrant, guarantee or make any representations
 *    of any kind with respect to the sample code and does not make
 *    any representations or warranties regarding the use, results
 *    of use, accuracy, timeliness or completeness of any data or
 *    information relating to the sample code. UIDAI disclaims all
 *    warranties, express or implied, and in particular, disclaims
 *    all warranties of merchantability, fitness for a particular
 *    purpose, and warranties related to the code, or any service
 *    or software related thereto.
 *
 *    UIDAI is not responsible for and shall not be liable directly
 *    or indirectly for any direct, indirect damages or costs of any
 *    type arising out of use or any action taken by you or others
 *    related to the sample code.
 *
 *    THIS IS NOT A SUPPORTED SOFTWARE.
 ******************************************************************************/

import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.io.UnsupportedEncodingException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Security;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;

/**
 * This class provides utility methods that can be used for
 * encryption of various data as per the UIDAI Authentication API.
 * <p>
 * It uses <a href="http://www.bouncycastle.org/">Bouncy Castle APIs</a>.
 *
 * @author UIDAI
 */
public class AESCipher {

    // AES-GCM parameters

    // AES Key size - in bits
    public static final int AES_KEY_SIZE_BITS = 256;

    // IV length - last 96 bits of ISO format timestamp
    public static final int IV_SIZE_BITS = 96;

    // Additional authentication data - last 128 bits of ISO format timestamp
    public static final int AAD_SIZE_BITS = 128;

    // Authentication tag length - in bits
    public static final int AUTH_TAG_SIZE_BITS = 128;

    private static final String JCE_PROVIDER = "BC";
    /**
     * SHA-256 Implementation provider
     */
    private final static String SECURITY_PROVIDER = "BC";

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    /**
     * Hashing Algorithm Used for encryption and decryption
     */
    private String algorithm = "SHA-256";
    /**
     * Default Size of the HMAC/Hash Value in bytes
     */
    private int HMAC_SIZE = 32;

    /**
     * Encrypts given data using session key, iv, aad
     * @param cipherOperation - true for encrypt, false otherwise
     * @param skey    - Session key
     * @param iv    - initialization vector or nonce
     * @param aad    - additional authenticated data
     * @param data    - data to encrypt
     * @return encrypted data
     * @throws IllegalStateException
     * @throws InvalidCipherTextException
     */

    /**
     * Get current ISO time
     *
     * @return current time in String
     * @throws NoSuchAlgorithmException
     * @throws NoSuchProviderException
     */
    public static String getCurrentISOTimeInUTF8() {
        SimpleDateFormat df = new SimpleDateFormat("YYYY-MM-DD'T'hh:mm:ss");
        String timeNow = df.format(new Date());
        return timeNow;
    }

    /**
     * Generate IV using timestamp
     *
     * @param ts - timestamp string
     * @return 12 bytes array
     * @throws UnsupportedEncodingException
     */
    public static byte[] generateIv(String ts) throws UnsupportedEncodingException {
        return getLastBits(ts, IV_SIZE_BITS / 8);
    }

    /**
     * Fetch specified last bits from String
     *
     * @param ts   - timestamp string
     * @param bits - no of bits to fetch
     * @return byte array of specified length
     * @throws UnsupportedEncodingException
     */
    public static byte[] getLastBits(String ts, int bits) throws UnsupportedEncodingException {
        byte[] tsInBytes = ts.getBytes("UTF-8");
        return Arrays.copyOfRange(tsInBytes, tsInBytes.length - bits, tsInBytes.length);
    }

    /**
     * Generate AAD using timestamp
     *
     * @param ts - timestamp string
     * @return 16 bytes array
     * @throws UnsupportedEncodingException
     */
    public static byte[] generateAad(String ts) throws UnsupportedEncodingException {
        return getLastBits(ts, AAD_SIZE_BITS / 8);
    }

    /**
     * Convert hex string to byte array
     *
     * @param data - input hex string
     * @return byte array
     */
    private static byte[] hexStringToByteArray(String data) {
        int k = 0;
        byte[] results = new byte[data.length() / 2];
        for (int i = 0; i < data.length(); ) {
            results[k] = (byte) (Character.digit(data.charAt(i++), 16) << 4);
            results[k] += (byte) (Character.digit(data.charAt(i++), 16));
            k++;
        }
        return results;
    }

    /**
     * Creates a AES key that can be used as session key (skey)
     *
     * @return session key byte array
     * @throws NoSuchAlgorithmException
     * @throws NoSuchProviderException
     */
    private byte[] generateSessionKey() throws NoSuchAlgorithmException, NoSuchProviderException {
        KeyGenerator kgen = KeyGenerator.getInstance("AES", JCE_PROVIDER);
        kgen.init(AES_KEY_SIZE_BITS);
        SecretKey key = kgen.generateKey();
        byte[] symmKey = key.getEncoded();
        return symmKey;
    }

    /**
     * Returns true / false value based on Hash comparison between source and generated
     *
     * @param srcHash
     * @param plainTextWithTS
     * @return hash value
     * @throws Exception
     */
    private boolean validateHash(byte[] srcHash, byte[] plainTextWithTS) throws Exception {
        byte[] actualHash = this.generateHash(plainTextWithTS);
        System.out.println("Hash of actual plain text in cipher hex:--->" + byteArrayToHexString(actualHash));
//		boolean tr =  Arrays.equals(srcHash, actualHash);
        if (new String(srcHash, "UTF-8").equals(new String(actualHash, "UTF-8"))) {
            return true;
        } else {
            return false;
        }
    }

    /**
     * Encrypts given data using a generated session and used ts as for all other needs.
     * @param inputData - data to encrypt
     * @param sessionKey  - Session key
     * @param ts - timestamp as per the PID
     * @return encrypted data
     * @throws IllegalStateException
     * @throws InvalidCipherTextException
     * @throws Exception
     */

    /**
     * Decrypts given input data using a sessionKey.
     * @param inputData - data to decrypt
     * @param sessionKey  - Session key
     * @return decrypted data
     * @throws IllegalStateException
     * @throws InvalidCipherTextException
     * @throws Exception
     */

//	------------------------------------------------------------------------------------------------------------------------------------------------------------------

    /*
     * Returns the 256 bit hash value of the message
     *
     * @param message full plain text
     * @return hash value
     * @throws HashingException
     * @throws HashingException I/O errors
     */
    public byte[] generateHash(byte[] message) throws Exception {
        byte[] hash = null;
        try {
            MessageDigest digest = MessageDigest.getInstance(algorithm, SECURITY_PROVIDER);
            digest.reset();
            HMAC_SIZE = digest.getDigestLength();
            hash = digest.digest(message);
        } catch (GeneralSecurityException e) {
            throw new Exception(
                    "SHA-256 Hashing algorithm not available");
        }
        return hash;
    }

    /**
     * Convert byte array to hex string
     *
     * @param bytes - input bytes
     * @return - hex string
     */
    private static String byteArrayToHexString(byte[] bytes) {
        StringBuffer result = new StringBuffer();
        for (int i = 0; i < bytes.length; i++) {
            result.append(Integer.toString((bytes[i] & 0xff) + 0x100, 16)
                    .substring(1));
        }
        return result.toString();
    }

}

