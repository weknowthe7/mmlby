package com.aadhar_auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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

    RestTemplate restTemplate = new RestTemplate();


    public String sendOtpUsingAUAbyAadhaar(String aadhaar) throws Exception {

        String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(aadhaar);

        System.out.println("requestBody : " + requestBody);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_XML);

        HttpEntity<String> requestEntity = new HttpEntity<>(requestBody, headers);

        return restTemplate.postForObject(auaURlForSendingOtp, requestEntity, String.class);
    }


    public String verifyOTPByKUA(String aadhaar, String otp) throws Exception {

        String kuaRequestBody =
                generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(aadhaar, otp);

        System.out.println("requestBody : " + kuaRequestBody);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_XML);

        HttpEntity<String> requestEntity = new HttpEntity<>(kuaRequestBody, headers);

        return restTemplate.postForObject(kuaURlForOtpVerification, requestEntity, String.class);
    }
}
