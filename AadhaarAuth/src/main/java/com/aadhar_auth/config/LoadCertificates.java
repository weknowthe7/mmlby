package com.aadhar_auth.config;

import org.springframework.stereotype.Component;

import java.io.FileInputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;

public class LoadCertificates {

    public static KeyStore loadCertificates(String... certPaths) throws Exception {
        if (certPaths.length != 2) {
            throw new IllegalArgumentException("Exactly two certificate file paths are required.");
        }

        KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
        trustStore.load(null, null); // Initialize empty keystore

        CertificateFactory cf = CertificateFactory.getInstance("X.509");

        for (int i = 0; i < certPaths.length; i++) {
            try (InputStream certInputStream = new FileInputStream(certPaths[i])) {
                Certificate cert = cf.generateCertificate(certInputStream);
                trustStore.setCertificateEntry("cert" + i, cert);
            }
        }

        return trustStore;
    }
}
