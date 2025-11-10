package com.aadhar_auth.Util;


import com.aadhar_auth.exception.EncryptionException;
import lombok.NoArgsConstructor;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

@NoArgsConstructor
public final class CertificateUtils {

    private static final String CERT_TYPE = "X.509";
    private static final String PROVIDER = "BC";

    public static PublicKey getPublicKey(String classpathResource) {
        try (InputStream is = new ClassPathResource(classpathResource).getInputStream()) {
            CertificateFactory cf = CertificateFactory.getInstance(CERT_TYPE, PROVIDER);
            X509Certificate cert = (X509Certificate) cf.generateCertificate(is);
            return cert.getPublicKey();
        } catch (Exception e) {
            throw new EncryptionException("Failed to load public key from " + classpathResource, e);
        }
    }
}
