package com.aadhar_auth.service.serviceimpl;

import com.aadhar_auth.Util.AESUtil;
import com.aadhar_auth.domain.UserDetails;
import com.aadhar_auth.exception.CaptchaNotFoundException;
import com.aadhar_auth.exception.ResourceAlreadyExists;
import com.aadhar_auth.exception.ResourceNotFoundException;
import com.aadhar_auth.mapper.UserDetailsMapper;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;
import com.aadhar_auth.repository.UserDetailsRepository;
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.GenerateTokenForVerifyOTP;
import com.aadhar_auth.service.GenerateTokenValues;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
@RequiredArgsConstructor
public class AuthRequestServiceImpl implements AuthRequestService {

    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;
    private final RestTemplate restTemplate;
    private final AESUtil aesUtil;
    private final UserDetailsMapper userDetailsMapper;
    private final UserDetailsRepository userDetailsRepository;
    private final HttpServletRequest httpServletRequest;

    private static final Logger logger = LoggerFactory.getLogger(AuthRequestServiceImpl.class);

    @Value("${aua.sendOtpUrl}")
    private String auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private String kuaURlForOtpVerification;

    @Value("${decryptionURl}")
    private String decryptionURl;

    public String sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest) throws Exception {
        UserDetails userDetails =  userDetailsMapper.toEntity(sentOtpRequest);
        userDetails.setIpAddress(getClientIp(httpServletRequest));
        userDetailsRepository.save(userDetails);

        String decryptedAadhaar = aesUtil.decrypt(sentOtpRequest.getAadhaar());
        String decryptedCaptcha = aesUtil.decrypt(sentOtpRequest.getCaptcha());
        System.err.println("decrypted aadhaar: "+ decryptedAadhaar);

        if (!isValidAadhaar(decryptedAadhaar)) {
            logger.warn("Invalid Aadhaar number in sent otp: {}. Aadhaar must be a 12-digit number starting with 2-9.", decryptedAadhaar);
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }

        System.err.println("testing aadhaar is present or not "+userDetailsRepository.countByAadhaarNo(decryptedAadhaar));
        if (userDetailsRepository.countByAadhaarNo(sentOtpRequest.getAadhaar()) == 0) {
            throw new ResourceAlreadyExists("Aadhaar number not registered: " + decryptedAadhaar);
        }

        Boolean isVerified =  userDetailsRepository.isAadhaarVerified(sentOtpRequest.getAadhaar());
        System.err.println("aadhaar number verification status: "+isVerified +" for aadhaar number: "+decryptedAadhaar);
        if (isVerified) {
            throw new ResourceAlreadyExists("Aadhaar already verified for: " + decryptedAadhaar);
        }

        System.err.println("captcha is present or not "+userDetailsRepository.countByCaptcha(decryptedCaptcha));

        if (userDetailsRepository.countByCaptcha(decryptedCaptcha) == 0) {
            throw new ResourceAlreadyExists("Invalid Captcha " + decryptedCaptcha);
        }

        try {
            String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(decryptedAadhaar);
            System.out.println("AuaRequestBody : " + requestBody);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(requestBody, headers);
            String auaResponse = restTemplate.postForObject(auaURlForSendingOtp, requestEntity, String.class);
            System.out.println("auaXMLResponse " + auaResponse);

            return auaResponse;
        } catch (ResourceNotFoundException ex) {
            throw new ResourceNotFoundException(ex.getMessage());
        }
    }

    public String verifyOTPByKUA(VerifyOtpRequest verifyOtpRequest) throws Exception {

        String decryptedAadhaar = aesUtil.decrypt(verifyOtpRequest.getAadhaar());
        System.err.println(decryptedAadhaar);

        if (!isValidAadhaar(decryptedAadhaar)) {
            logger.warn("Invalid Aadhaar number in verify otp: {}. Aadhaar must be a 12-digit number starting with 2-9.", decryptedAadhaar);
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }

        try {

            String kuaRequestBody = generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(decryptedAadhaar, verifyOtpRequest.getOtp());
            logger.debug("Generated KUA Request Body for OTP Verification: {}", kuaRequestBody);
            System.out.println("KuaRequestBody : " + kuaRequestBody);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(kuaRequestBody, headers);
            String kuaXMLResponse = restTemplate.postForObject(kuaURlForOtpVerification, requestEntity, String.class);
            logger.debug("Received KUA Response: {}", kuaXMLResponse);

            System.out.println("kuaXMLResponse : " + kuaXMLResponse);

            return kuaXMLResponse;
        } catch (ResourceNotFoundException ex) {
            logger.error("Error occurred while verifying OTP for Aadhaar: {} with OTP: {}", decryptedAadhaar, verifyOtpRequest.getOtp(), ex);
            throw new ResourceNotFoundException(ex.getMessage());
        }
    }

    private Boolean isValidAadhaar(String aadhaar) {
        String aadhaarRegex = "^[2-9]{1}[0-9]{11}$";
        return aadhaar != null && aadhaar.matches(aadhaarRegex);
    }

    private String getClientIp(HttpServletRequest request) {
        String remoteAddr = request.getHeader("X-Forwarded-For");
        if (remoteAddr == null || remoteAddr.isEmpty()) {
            remoteAddr = request.getRemoteAddr();
        }
        return remoteAddr;
    }

}
