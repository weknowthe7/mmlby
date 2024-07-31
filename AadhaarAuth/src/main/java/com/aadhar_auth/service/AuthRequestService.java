package com.aadhar_auth.service;

import com.aadhar_auth.exceptions.ResourceNotFound;
import lombok.RequiredArgsConstructor;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
@RequiredArgsConstructor
public class AuthRequestService {

    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;

    @Value("${aua.sendOtpUrl}")
    private String auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private String kuaURlForOtpVerification;

    @Value("${decryptionURl}")
    private String decryptionURl;

    RestTemplate restTemplate = new RestTemplate();

    public String sendOtpUsingAUAbyAadhaar(String aadhaar) throws Exception {

        try {
            HttpHeaders jsonHeaders = new HttpHeaders();
            jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

            // JSON request body
            String encryptRequestBody = "{\"aadhaar\": \"" + aadhaar + "\"}";
            System.out.println("encryptRequestBody : " + encryptRequestBody);

            HttpEntity<String> encryptRequestEntity = new HttpEntity<>(encryptRequestBody, jsonHeaders);
            System.out.println("encryptRequestEntity :" + encryptRequestEntity);

            ResponseEntity<String> decryptedAadhaar = restTemplate.exchange(decryptionURl, HttpMethod.POST, encryptRequestEntity, String.class);

            if (decryptedAadhaar.getStatusCode() != HttpStatus.OK) {
                throw new ResourceNotFound("Failed to decrypt Aadhaar number. Status code: " + decryptedAadhaar.getStatusCode());
            }

            JSONObject jsonObject = new JSONObject(decryptedAadhaar.getBody());
            System.out.println("jsonObject : " + decryptedAadhaar.getBody());

            int statusValue = jsonObject.getInt("status");
            System.out.println("statusValue : " + statusValue);

            if (statusValue == 0) {
                throw new ResourceNotFound(jsonObject.getString("message"));
            }

            JSONObject data = jsonObject.getJSONObject("data");
            String aadhaarValue = data.getString("aadhaar");
            System.out.println("Aadhaar value: " + aadhaarValue);

            String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(aadhaarValue);

            System.out.println("AuaRequestBody : " + requestBody);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(requestBody, headers);
            String auaResponse = restTemplate.postForObject(auaURlForSendingOtp, requestEntity, String.class);

            System.out.println("auaXMLResponse " + auaResponse);

            return auaResponse;
        } catch (ResourceNotFound ex) {
            throw new ResourceNotFound(ex.getMessage());
        }

    }

    public String verifyOTPByKUA(String aadhaar, String otp) throws Exception {

        try {
            HttpHeaders jsonHeaders = new HttpHeaders();
            jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

            // JSON request body
            String encryptRequestBody = "{\"aadhaar\": \"" + aadhaar + "\"}";
            System.out.println("encryptRequestBody : " + encryptRequestBody);

            HttpEntity<String> encryptRequestEntity = new HttpEntity<>(encryptRequestBody, jsonHeaders);
            System.out.println("encryptRequestEntity :" + encryptRequestEntity);

            ResponseEntity<String> decryptedAadhaar = restTemplate.exchange(decryptionURl, HttpMethod.POST, encryptRequestEntity, String.class);

            if (decryptedAadhaar.getStatusCode() != HttpStatus.OK) {
                throw new ResourceNotFound("Failed to decrypt Aadhaar number. Status code: " + decryptedAadhaar.getStatusCode());
            }

            JSONObject jsonObject = new JSONObject(decryptedAadhaar.getBody());
            System.out.println("jsonObject : " + decryptedAadhaar.getBody());
            JSONObject data = jsonObject.getJSONObject("data");
            String aadhaarValue = data.getString("aadhaar");
            System.out.println("Aadhaar value: " + aadhaarValue);

            String kuaRequestBody = generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(aadhaarValue, otp);

            System.out.println("KuaRequestBody : " + kuaRequestBody);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(kuaRequestBody, headers);
            String kuaXMLResponse = restTemplate.postForObject(kuaURlForOtpVerification, requestEntity, String.class);
            System.out.println("kuaXMLResponse : " + kuaXMLResponse);
            return kuaXMLResponse;
        } catch (ResourceNotFound ex) {
            throw new ResourceNotFound(ex.getMessage());
        }
    }
}
