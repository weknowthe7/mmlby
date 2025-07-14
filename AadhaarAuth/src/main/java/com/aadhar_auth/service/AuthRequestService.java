package com.aadhar_auth.service;

import com.aadhar_auth.model.AadhaarAuthResponseDTO;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;

public interface AuthRequestService {
    public AadhaarAuthResponseDTO sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest) throws Exception;
    public String verifyOTPByKUA(VerifyOtpRequest verifyOtpRequest) throws Exception;
    public String storeReferenceNumber(String uid);
    public String getAadhaarFromReference(String referenceNumber);
    public String extractUidFromXml(String xml);
    Boolean findIfHusbandExists(String uuid);
    void persistVerificationRelatedProperties(String uuid, boolean isDependent, String relativeAadhaarRefNumber);
}
