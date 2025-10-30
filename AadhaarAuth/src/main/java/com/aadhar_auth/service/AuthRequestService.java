package com.aadhar_auth.service;

import com.aadhar_auth.model.AadhaarAuthResponseDTO;
import com.aadhar_auth.model.AadhaarUserInfoDTO;
import com.aadhar_auth.model.VerifyOtpResponseDTO;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;

import java.util.concurrent.CompletableFuture;

public interface AuthRequestService {
    public CompletableFuture<AadhaarAuthResponseDTO> sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest, String clientIp, String userAgent);
    public CompletableFuture<String> verifyOTPByKUA(VerifyOtpRequest verifyOtpRequest) throws Exception;
    public String storeReferenceNumber(String uid);
    public String getAadhaarFromReference(String referenceNumber);
    public String extractUidFromXml(String xml);
    void persistVerificationRelatedProperties(String uuid, boolean isDependent, AadhaarUserInfoDTO aadhaarUserInfoDTO);
    VerifyOtpResponseDTO findDetailsForVerifyOtpResponse(String uuid);
}
