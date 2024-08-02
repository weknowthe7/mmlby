package com.aadhar_auth.service;

import com.aadhar_auth.exceptions.ResourceNotFound;
import lombok.RequiredArgsConstructor;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Service
@RequiredArgsConstructor
public class AuthRequestService {

    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;
    private final Random random = new Random();

    @Value("${aua.sendOtpUrl}")
    private List<String> auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private List<String> kuaURlForOtpVerification;

    @Value("${decryptionURl}")
    private String decryptionURl;

    RestTemplate restTemplate = new RestTemplate();

    public String sendOtpUsingAUAbyAadhaar(String aadhaar, String captcha, String userAgent) throws Exception {

        try {

            String randomUrlToSendOtp = getRandomUrlToSendOTP();
            System.out.println("Random URl to send OTP : " + randomUrlToSendOtp);

            HttpHeaders jsonHeaders = new HttpHeaders();
            jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

            // JSON request body
            String encryptRequestBody = "{"
                    + "\"aadhaar\": \"" + aadhaar + "\", "
                    + "\"captchaCode\": \"" + captcha + "\", "
                    + "\"userAgent\": \"" + userAgent + "\""
                    + "}";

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
            String auaResponse = restTemplate.postForObject(randomUrlToSendOtp, requestEntity, String.class);

            System.out.println("auaXMLResponse " + auaResponse);

            return auaResponse;
        } catch (ResourceNotFound ex) {
            throw new ResourceNotFound(ex.getMessage());
        }

    }

    public String verifyOTPByKUA(String aadhaar, String otp) throws Exception {

        try {
            String randomUrlToVerifyOtp = getRandomUrlToVerifyOTP();
            System.out.println("Random URl to verify OTP : " + randomUrlToVerifyOtp);

            HttpHeaders jsonHeaders = new HttpHeaders();
            jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

            // JSON request body
            String encryptRequestBody = "{"
                             + "\"aadhaar\": \"" + aadhaar + "\", "
                             + "\"validateAadhaar\": " + false
                             + "}";
            System.out.println("encryptRequestBody - otp : " + encryptRequestBody);

            HttpEntity<String> encryptRequestEntity = new HttpEntity<>(encryptRequestBody, jsonHeaders);
            System.out.println("encryptRequestEntity - otp :" + encryptRequestEntity);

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
            String kuaXMLResponse = restTemplate.postForObject(randomUrlToVerifyOtp, requestEntity, String.class);
            System.out.println("kuaXMLResponse : " + kuaXMLResponse);
            return kuaXMLResponse;
        } catch (ResourceNotFound ex) {
            throw new ResourceNotFound(ex.getMessage());
        }
    }

    public String getRandomUrlToSendOTP() {
        List<String> auaUrlList = new ArrayList<>();
        auaUrlList.add("https://aua25.maharashtra.gov.in/aua25/aua/rest/authreqv2"); // working
        auaUrlList.add("https://aua.maharashtra.gov.in/aua25/aua/rest/authreqv2");
        auaUrlList.add("https://auanew25.maharashtra.gov.in:8080/aua25/aua/rest/authreqv2");

//         return auaUrlList.get(random.nextInt(auaUrlList.size()));
        return "https://auanew25.maharashtra.gov.in:8080/aua25/aua/rest/authreqv2";
    }

    public String getRandomUrlToVerifyOTP() {
        List<String> kuaUrlList = new ArrayList<>();
        kuaUrlList.add("https://kua25.maharashtra.gov.in/kua25/KUA/rest/kycreq"); // working
        kuaUrlList.add("https://kua.maharashtra.gov.in/kua25/KUA/rest/kycreq"); // N-Working
        kuaUrlList.add("https://kuanew25.maharashtra.gov.in:8443/kua25/KUA/rest/kycreq"); // Working

//         return kuaUrlList.get(random.nextInt(kuaUrlList.size()));
        return "https://kuanew25.maharashtra.gov.in:8443/kua25/KUA/rest/kycreq";
    }
}
