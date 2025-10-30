package com.aadhar_auth.service.serviceimpl;

import com.aadhar_auth.Util.AESUtil;
import com.aadhar_auth.domain.UserDetails;
import com.aadhar_auth.exception.ResourceAlreadyExists;
import com.aadhar_auth.exception.ResourceNotFoundException;
import com.aadhar_auth.mapper.UserDetailsMapper;
import com.aadhar_auth.model.AadhaarAuthResponseDTO;
import com.aadhar_auth.model.AadhaarUserInfoDTO;
import com.aadhar_auth.model.VerifyOtpResponseDTO;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;
import com.aadhar_auth.repository.UserDetailsRepository;

import com.aadhar_auth.service.AsyncHttpXmlService;
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.GenerateTokenForVerifyOTP;
import com.aadhar_auth.service.GenerateTokenValues;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

@Service
@RequiredArgsConstructor
public class AuthRequestServiceImpl implements AuthRequestService {

    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;

    @Autowired
    @Qualifier("restTemplateTwo")
    RestTemplate restTemplate;
    @Autowired @Qualifier("taskExecutor") private Executor taskExecutor;


    private final AESUtil aesUtil;
    private final UserDetailsMapper userDetailsMapper;
    private final UserDetailsRepository userDetailsRepository;
    private final HttpServletRequest httpServletRequest;
    private final AsyncHttpXmlService asyncHttpXmlService;

    private static final Logger logger = LoggerFactory.getLogger(AuthRequestServiceImpl.class);
    private static Random randomNo = new Random();

    @Value("${aua.sendOtpUrl}")
    private String auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private String kuaURlForOtpVerification;

    @Value("${decryptionURl}")
    private String decryptionURl;

//    @Value("${otp.timeout:30}")
    private int otpTimeout;



    @Override
    public CompletableFuture<AadhaarAuthResponseDTO> sendOtpUsingAUAbyAadhaar(
            SentOtpRequest sentOtpRequest, String clientIp, String userAgent) {

        // use your custom executor
        return CompletableFuture.supplyAsync(() -> {
            try {
                return actualSendOtpUsingAUAbyAadhaar(sentOtpRequest, clientIp, userAgent);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, taskExecutor);
    }

    private AadhaarAuthResponseDTO actualSendOtpUsingAUAbyAadhaar(
            SentOtpRequest sentOtpRequest, String clientIp, String userAgent) throws Exception {

        // ===== Decryption & Basic Validation =====
        String decryptedAadhaar = aesUtil.decrypt(sentOtpRequest.getAadhaar());
        String decryptedCaptcha = aesUtil.decrypt(sentOtpRequest.getCaptcha());
        logger.info("decrypted aadhaar: {}", decryptedAadhaar);

        if (!isValidAadhaar(decryptedAadhaar)) {
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }

        String uuid;
        if (Boolean.TRUE.equals(sentOtpRequest.getIsDependent())) {
            if (sentOtpRequest.getUuid() == null || sentOtpRequest.getUuid().isBlank())
                throw new ResourceNotFoundException("UUID is required.");

            Long uuidCount = userDetailsRepository.countByUuid(sentOtpRequest.getUuid());
            if (uuidCount == 0)
                throw new ResourceNotFoundException("Aadhaar with UUID " + sentOtpRequest.getUuid() + " not registered.");

            String applicantAadhaar = userDetailsRepository.findApplicantAadhaarByUuid(sentOtpRequest.getUuid());
            if (applicantAadhaar != null && applicantAadhaar.equals(decryptedAadhaar))
                throw new ResourceAlreadyExists("Relative Aadhaar number cannot be the same as applicant Aadhaar number.");
        } else {
            Long aadhaarCount = userDetailsRepository.countByAadhaarNo(decryptedAadhaar);
            if (aadhaarCount == 0)
                throw new ResourceNotFoundException("हा आधार क्रमांक मुख्यमंत्री माझी लाडकी बहिण योजनेच्या यादीत नाही.");

            Long count = userDetailsRepository.isVerifiedWithinLastYear(decryptedAadhaar);
            boolean isVerified = count != null && count > 0;
            logger.info("Aadhaar [{}] verification status: {}", decryptedAadhaar, isVerified);

            if (isVerified) {
                uuid = userDetailsRepository.findUuidByAadhaarNumber(decryptedAadhaar);
                return getAadhaarAuthResponseDTO(uuid, null, true);
            }
        }

        // ===== Captcha Check =====
        Long countByCaptcha = userDetailsRepository.countByCaptcha(decryptedCaptcha);
        if (countByCaptcha == 0)
            throw new ResourceAlreadyExists("Invalid Captcha " + decryptedCaptcha);

        // ===== Save Request Info =====
        UserDetails userDetails = userDetailsMapper.toEntity(sentOtpRequest);
        userDetails.setIpAddress(clientIp);
        userDetails.setUserAgent(userAgent);
        userDetailsRepository.save(userDetails);
        extracted(sentOtpRequest, clientIp, userAgent);

        // ===== Generate Transaction =====
        String txnNo;
        if (Boolean.TRUE.equals(sentOtpRequest.getIsDependent())) {
            txnNo = sentOtpRequest.getUuid();
        } else {
            String randomNumber = String.valueOf(randomNo.nextInt(999999999));
            String currentTimeStamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
            txnNo = "OTP-Alpha-" + randomNumber + currentTimeStamp;
        }

        logger.info("Generated transaction number: {}", txnNo);
        String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(decryptedAadhaar, txnNo);

        // ===== Async AUA Request =====
        CompletableFuture<String> future = asyncHttpXmlService.postXmlAsync(
                auaURlForSendingOtp,
                requestBody,
                "AUA SEND OTP"
        );

        AtomicReference<String> auaResponseRef = new AtomicReference<>("");

        future.whenComplete((resp, error) -> {
            if (error != null) {
                logger.error("[ASYNC] AUA OTP request failed: {}", error.getMessage(), error);
                auaResponseRef.set("<error>" + error.getMessage() + "</error>");
            } else {
                logger.info("[ASYNC] AUA OTP response received: {}", resp);
                auaResponseRef.set(resp);
            }
        });

        // Wait (max 5 sec) for response — only inside async thread
        try {
            future.get(5, TimeUnit.SECONDS);
        } catch (TimeoutException te) {
            logger.warn("AUA response not received within 5 seconds.");
        }

        // ===== Update UUID in DB =====
        if (Boolean.TRUE.equals(sentOtpRequest.getIsDependent())) {
            uuid = sentOtpRequest.getUuid();
            userDetailsRepository.setRelativeAadhaarNumber(uuid, decryptedAadhaar);
        } else {
            userDetailsRepository.setTxnAsUuidForAadhaarNumber(txnNo, decryptedAadhaar);
            uuid = txnNo;
        }

        // ===== Parse XML into readable fields =====
        String auaResponse = auaResponseRef.get();
        String responseCode = null;
        String responseMsg = null;

        if (auaResponse != null && auaResponse.contains("<AuthRes")) {
            try {
                XmlMapper xmlMapper = new XmlMapper();
                JsonNode node = xmlMapper.readTree(auaResponse);
                responseCode = node.path("ResponseCode").asText(null);
                responseMsg = node.path("ResponseMsg").asText(null);
            } catch (Exception e) {
                logger.error("Failed to parse AUA XML response: {}", e.getMessage());
            }
        }

        // ===== Return Final DTO =====
        AadhaarAuthResponseDTO dto = getAadhaarAuthResponseDTO(uuid, auaResponse, false);
        dto.setXmlResponse(auaResponse);
        dto.setResponseCode(responseCode);
        dto.setResponseMsg(responseMsg);

        return dto;
    }

    @Transactional
    private void extracted(SentOtpRequest sentOtpRequest, String clientIp, String userAgent) {
        UserDetails userDetails = userDetailsMapper.toEntity(sentOtpRequest);
        userDetails.setIpAddress(clientIp);
        userDetails.setUserAgent(userAgent);
        userDetailsRepository.save(userDetails);
    }



    private @NotNull AadhaarAuthResponseDTO getAadhaarAuthResponseDTO(
            String uuid, String auaResponse, boolean alreadyAadhaarVerified) {

        boolean husbandExists = Boolean.TRUE.equals(userDetailsRepository.doesHusbandExist(uuid));
        String relativeName = Optional.ofNullable(userDetailsRepository.findRelativeNameByUuid(uuid)).orElse("");
        boolean isRelativeAadhaarVerified = userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid) != null;
        String castValue = userDetailsRepository.findCastByUuid(uuid);
        boolean isCastFormSubmitted = castValue != null && !castValue.trim().isEmpty();

        AadhaarAuthResponseDTO dto = new AadhaarAuthResponseDTO(
                auaResponse,
                uuid,
                husbandExists,
                relativeName,
                isRelativeAadhaarVerified,
                alreadyAadhaarVerified,
                isCastFormSubmitted
        );
        dto.setXmlResponse(auaResponse);
        return dto;
    }


       // return new AadhaarAuthResponseDTO(auaResponse, uuid, husbandExists, relativeName, isRelativeAadhaarVerified, alreadyAadhaarVerified);

    @Override
    public CompletableFuture<String> verifyOTPByKUA(VerifyOtpRequest verifyOtpRequest) throws Exception {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return actualVerifyOTPByKUA(verifyOtpRequest);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private String actualVerifyOTPByKUA(VerifyOtpRequest verifyOtpRequest) throws Exception {

        String decryptedAadhaar = aesUtil.decrypt(verifyOtpRequest.getAadhaar());
        System.err.println(decryptedAadhaar);

        if (!isValidAadhaar(decryptedAadhaar)) {
            logger.warn("Invalid Aadhaar number in verify otp: {}. Aadhaar must be a 12-digit number starting with 2-9.", decryptedAadhaar);
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }

        if (verifyOtpRequest.getIsDependent()) {
            if (verifyOtpRequest.getUuid().isBlank())
                throw new ResourceNotFoundException("UUID is required.");

            Long uuidCount = userDetailsRepository.countByUuid(verifyOtpRequest.getUuid());
            logger.info("testing UUID is present or not {}.", uuidCount);
            if (uuidCount == 0) {
                throw new ResourceNotFoundException("Aadhaar with UUID " + verifyOtpRequest.getUuid() + " not registered.");
            }
        }

        String kuaRequestBody = generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(decryptedAadhaar, verifyOtpRequest.getOtp(), verifyOtpRequest.getUuid());
        logger.info("Generated KUA Request Body for OTP Verification: {}", kuaRequestBody);
        try {
            // Fire and forget — no blocking
            asyncHttpXmlService.verifyOtpAsyncRequest(kuaURlForOtpVerification, kuaRequestBody)
                    .whenComplete((response, error) -> {
                        if (error != null) {
                            logger.error("[ASYNC VERIFY OTP] Error for Aadhaar {}: {}", decryptedAadhaar, error.getMessage(), error);
                        } else {
                            logger.info("[ASYNC VERIFY OTP] Response received for Aadhaar {}: {}", decryptedAadhaar, response);
                            // you can add DB updates or auditing logic here if needed
                        }
                    });

            // Return immediately (non-blocking)
            return "OTP verification initiated. Processing in background.";
        } catch (Exception e) {
            logger.error("Error occurred while verifying OTP for Aadhaar: {} with OTP: {}", decryptedAadhaar, verifyOtpRequest.getOtp(), e);
            throw new ResourceNotFoundException("OTP Verification failed. Please try again.");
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


    public String storeReferenceNumber(String uid) {
        try {
            String url = "https://kua25.maharashtra.gov.in/kua25/KUA/rest/reqDataVault" +
                    "?id=" + uid + "&operation=STRUID";

            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            String body = response.getBody();
            logger.debug("Response body for Store Reference Number: {}", body);
            // <KuaRes ret="1118446kuaXMLResponse770482958336"/>
//            return body.replaceAll(".*ret=\"(\\d+)\".*", "$1");
            return body.replaceAll(".*ret=\"([a-zA-Z0-9#\\-_]+)\".*", "$1");


        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public String getAadhaarFromReference(String referenceNumber) {
        try {
            String url = "https://kua25.maharashtra.gov.in/kua25/KUA/rest/reqDataVault" +
                    "?id=" + referenceNumber + "&operation=GETUID";

            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            String body = response.getBody();
            logger.debug("Response body for get Aadhaar From Reference Number: {}", body);

            // <KuaRes ret="840588404141"/>
            return body.replaceAll(".*ret=\"(\\d{12})\".*", "$1");

        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public String extractUidFromXml(String xml) {
        try {
            // Example: <UidData uid="1113403268824944640">
            return xml.replaceAll(".*<UidData uid=\"(\\d+)\".*", "$1");
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    @Transactional
    public void persistVerificationRelatedProperties(String uuid, boolean isDependent, AadhaarUserInfoDTO aadhaarUserInfoDTO) {
        Timestamp verifiedAt = new Timestamp(System.currentTimeMillis());

        if (isDependent) {
            logger.info("Setting Relative Aadhaar Reference Number {} for given individual with UUID {} : at {}", aadhaarUserInfoDTO.getName(), uuid, verifiedAt);
            userDetailsRepository.setRelativeAadhaarUserInfo(uuid, aadhaarUserInfoDTO.getName(), aadhaarUserInfoDTO.getDob(), aadhaarUserInfoDTO.getGender(),
                    aadhaarUserInfoDTO.getDistrict(), aadhaarUserInfoDTO.getPincode(), aadhaarUserInfoDTO.getAddress(), aadhaarUserInfoDTO.getReferenceNumber(), verifiedAt);
        } else {
            logger.info("Setting Aadhaar Verified at {} for given individual with UUID {}", verifiedAt, uuid);
            userDetailsRepository.setAadhaarUserInfo(uuid, aadhaarUserInfoDTO.getName(), aadhaarUserInfoDTO.getDob(), aadhaarUserInfoDTO.getGender(),
                    aadhaarUserInfoDTO.getDistrict(), aadhaarUserInfoDTO.getPincode(), aadhaarUserInfoDTO.getAddress(), aadhaarUserInfoDTO.getCo(), aadhaarUserInfoDTO.getReferenceNumber(), verifiedAt);
        }
    }

    @Override
    public VerifyOtpResponseDTO findDetailsForVerifyOtpResponse(String uuid) {
        Boolean husbandExists = userDetailsRepository.doesHusbandExist(uuid);
        String relativeName = userDetailsRepository.findRelativeNameByUuid(uuid);
        boolean isRelativeAadhaarVerified = false;
        Timestamp relativeAadhaarVerifiedAt = userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid);
        if (relativeAadhaarVerifiedAt != null)
            isRelativeAadhaarVerified = true;


        String castValue = userDetailsRepository.findCastByUuid(uuid);
        Boolean isCastFormSubmitted = castValue != null && !castValue.trim().isEmpty();

        VerifyOtpResponseDTO dto = new VerifyOtpResponseDTO(husbandExists, relativeName, isRelativeAadhaarVerified, isCastFormSubmitted);
        return dto;
    }
}
