package com.aadhar_auth.service;

import com.aadhar_auth.model.AadhaarAuthResponseDTO;
import com.aadhar_auth.model.AadhaarUserInfoDTO;
import com.aadhar_auth.model.VerifyOtpResponseDTO;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;

public interface AuthRequestService {
    AadhaarAuthResponseDTO sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest);

    String verifyOTPByKUA(VerifyOtpRequest verifyOtpRequest);

    String storeReferenceNumber(String uid);

    String getAadhaarFromReference(String referenceNumber);

    String extractUidFromXml(String xml);

    void persistVerificationRelatedProperties(String uuid, boolean isDependent, AadhaarUserInfoDTO aadhaarUserInfoDTO);

    VerifyOtpResponseDTO findDetailsForVerifyOtpResponse(String uuid);
}
