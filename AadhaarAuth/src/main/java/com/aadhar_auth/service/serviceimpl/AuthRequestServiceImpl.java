/*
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
import com.aadhar_auth.service.AsyncHttpXmlServiceNew;
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.GenerateTokenForVerifyOTP;
import com.aadhar_auth.service.GenerateTokenValues;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.Random;

@Service
@Slf4j
public class AuthRequestServiceImpl implements AuthRequestService {

    private static final Random randomNo = new Random();
    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;
    private final AESUtil aesUtil;
    private final UserDetailsMapper userDetailsMapper;
    private final UserDetailsRepository userDetailsRepository;
    private final HttpServletRequest httpServletRequest;
    private final AsyncHttpXmlServiceNew asyncHttpXmlService;

    @Qualifier("restTemplateTwo")
    RestTemplate restTemplate;
    @Value("${aua.sendOtpUrl}")
    private String auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private String kuaURlForOtpVerification;

    public AuthRequestServiceImpl( RestTemplate restTemplate, AsyncHttpXmlServiceNew asyncHttpXmlService, HttpServletRequest httpServletRequest, UserDetailsRepository userDetailsRepository, UserDetailsMapper userDetailsMapper, AESUtil aesUtil, GenerateTokenForVerifyOTP generateTokenForVerifyOTP, GenerateTokenValues generateTokenService) {
        this.restTemplate = restTemplate;
        this.asyncHttpXmlService = asyncHttpXmlService;
        this.httpServletRequest = httpServletRequest;
        this.userDetailsRepository = userDetailsRepository;
        this.userDetailsMapper = userDetailsMapper;
        this.aesUtil = aesUtil;
        this.generateTokenForVerifyOTP = generateTokenForVerifyOTP;
        this.generateTokenService = generateTokenService;
    }

    //    @Async
    public AadhaarAuthResponseDTO sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest) {

        // Validations
        String decryptedAadhaar = aesUtil.decrypt(sentOtpRequest.getAadhaar());
        String decryptedCaptcha = aesUtil.decrypt(sentOtpRequest.getCaptcha());
        log.info("decrypted aadhaar: {}.", decryptedAadhaar);

        if (!isValidAadhaar(decryptedAadhaar)) {
            log.warn("Invalid Aadhaar number in sent otp: {}. Aadhaar must be a 12-digit number starting with 2-9.", decryptedAadhaar);
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }

        log.info("Send OTP request for dependent: {}", sentOtpRequest.getIsDependent());
        String uuid;
        if (sentOtpRequest.getIsDependent()) {

            if (sentOtpRequest.getUuid() == null || sentOtpRequest.getUuid().isBlank())
                throw new ResourceNotFoundException("UUID is required.");

            Long uuidCount = userDetailsRepository.countByUuid(sentOtpRequest.getUuid());
            log.info("testing UUID is present or not {}.", uuidCount);
            if (uuidCount == 0) {
                throw new ResourceNotFoundException("Aadhaar with UUID " + sentOtpRequest.getUuid() + " not registered.");
            }
            String applicantAadhaar = userDetailsRepository.findApplicantAadhaarByUuid(sentOtpRequest.getUuid());

            // Check if dependent Aadhaar is same as applicant Aadhaar
            if (applicantAadhaar != null && applicantAadhaar.equals(decryptedAadhaar)) {
                throw new ResourceAlreadyExists("Relative Aadhaar number cannot be the same as applicant Aadhaar number.");
            }


        } else {
            Long aadhaarCount = userDetailsRepository.countByAadhaarNo(decryptedAadhaar);
            if (aadhaarCount == 0) {
                log.warn("Aadhaar number not found in scheme list: {}", decryptedAadhaar);
                throw new ResourceNotFoundException("हा आधार क्रमांक मुख्यमंत्री माझी लाडकी बहिण योजनेच्या यादीत नाही.");
            }

            Long count = userDetailsRepository.isVerifiedWithinLastYear(decryptedAadhaar);
            boolean isVerified = count != null && count > 0;
            log.info("Aadhaar [{}] verification status: {}", decryptedAadhaar, isVerified);

            if (isVerified) {
                uuid = userDetailsRepository.findUuidByAadhaarNumber(decryptedAadhaar);
                log.info("Aadhaar already verified within last year, uuid={}", uuid);
                return getAadhaarAuthResponseDTO(uuid, null, true);
            }
        }


        Long countByCaptcha = userDetailsRepository.countByCaptcha(decryptedCaptcha);
        log.info("captcha is present or not {}", countByCaptcha);
        if (countByCaptcha == 0) {
            throw new ResourceAlreadyExists("Invalid Captcha " + decryptedCaptcha);
        }

        UserDetails userDetails = userDetailsMapper.toEntity(sentOtpRequest);
        userDetails.setIpAddress(getClientIp(httpServletRequest));
        userDetailsRepository.save(userDetails);

//        extracted(sentOtpRequest);

        try {
            String txnNo;
            if (sentOtpRequest.getIsDependent()) {
                txnNo = sentOtpRequest.getUuid();
            } else {
                String randomNumber = String.valueOf(randomNo.nextInt(999999999));
                String currentTimeStamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
                txnNo = "OTP-Alpha-" + randomNumber + currentTimeStamp;
            }

            log.info("Generated transaction number: {}", txnNo);
            String requestBody = generateTokenService.generateTokenValuesUsingAadhar(decryptedAadhaar, txnNo);

            // ASYNC CALL WITH LOGS
            log.info("Sending async OTP request to AUA...");
            try{
                asyncHttpXmlService.postXmlAsync(
                        auaURlForSendingOtp,
                        requestBody,
                        "AUA SEND OTP"
                );

            } catch (Exception e) {
                log.error("Error sending async OTP request to AUA: {}", e.getMessage());
                throw new ResourceNotFoundException("Unable to process OTP at this moment. Please try again later.");
            }

            if (sentOtpRequest.getIsDependent()) {
                uuid = sentOtpRequest.getUuid();
                userDetailsRepository.setRelativeAadhaarNumber(uuid, decryptedAadhaar);
            } else {
                userDetailsRepository.setTxnAsUuidForAadhaarNumber(txnNo, decryptedAadhaar);
                uuid = txnNo;
            }

            return getAadhaarAuthResponseDTO(uuid, "", false);

        } catch (ResourceAccessException ex) {
            log.error("Timeout or I/O error while calling AUA server for Aadhaar: {}", decryptedAadhaar, ex);
            throw new ResourceNotFoundException("We’re experiencing high traffic. Please try again later.");
        } catch (Exception e) {
            log.error("Unexpected error during AUA call for Aadhaar: {}", decryptedAadhaar, e);
            throw new ResourceNotFoundException("Unable to process OTP at this moment. Please try again later.");
        }
    }

    public String verifyOTPByKUA(VerifyOtpRequest verifyOtpRequest) {

        String decryptedAadhaar = aesUtil.decrypt(verifyOtpRequest.getAadhaar());
        System.err.println(decryptedAadhaar);

        if (!isValidAadhaar(decryptedAadhaar)) {
            log.warn("Invalid Aadhaar number in verify otp: {}. Aadhaar must be a 12-digit number starting with 2-9.", decryptedAadhaar);
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }

        if (verifyOtpRequest.getIsDependent()) {
            if (verifyOtpRequest.getUuid().isBlank())
                throw new ResourceNotFoundException("UUID is required.");

            Long uuidCount = userDetailsRepository.countByUuid(verifyOtpRequest.getUuid());
            log.info("testing UUID is present or not {}.", uuidCount);
            if (uuidCount == 0) {
                throw new ResourceNotFoundException("Aadhaar with UUID " + verifyOtpRequest.getUuid() + " not registered.");
            }
        }

        try {

            String kuaRequestBody = generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(decryptedAadhaar, verifyOtpRequest.getOtp(), verifyOtpRequest.getUuid());
            log.info("Generated KUA Request Body for OTP Verification: {}", kuaRequestBody);
            System.out.println("KuaRequestBody : " + kuaRequestBody);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(kuaRequestBody, headers);
            String kuaXMLResponse = restTemplate.postForObject(kuaURlForOtpVerification, requestEntity, String.class);
            log.info("Received KUA Response: {}", kuaXMLResponse);

            System.out.println("kuaXMLResponse : " + kuaXMLResponse);

            return kuaXMLResponse;
        } catch (org.springframework.web.client.ResourceAccessException ex) {
            log.error("[KUA][Timeout/I-O] Error verifying OTP for Aadhaar: {} | Reason: {}", decryptedAadhaar, ex.getMessage());
            throw new ResourceNotFoundException("KUA verification server is busy. We’re experiencing high traffic. Please try again later.");
        }
//  Handle your existing business logic errors
        catch (ResourceNotFoundException ex) {
            log.warn("[KUA][Business Error] {}", ex.getMessage());
            throw new ResourceNotFoundException(ex.getMessage());
        }
// Generic fallback (any unexpected issue)
        catch (Exception e) {
            log.error("[KUA][Unexpected] Unexpected error during OTP verification for Aadhaar: {}", decryptedAadhaar, e);
            throw new ResourceNotFoundException("Unable to verify OTP at this moment. We’re experiencing high traffic. Please try again later..");
        }
    }


    // return new AadhaarAuthResponseDTO(auaResponse, uuid, husbandExists, relativeName, isRelativeAadhaarVerified, alreadyAadhaarVerified);

    public String storeReferenceNumber(String uid) {
        try {
            String url = "https://kua25.maharashtra.gov.in/kua25/KUA/rest/reqDataVault" +
                    "?id=" + uid + "&operation=STRUID";

            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            String body = response.getBody();
            log.debug("Response body for Store Reference Number: {}", body);
            // <KuaRes ret="1118446kuaXMLResponse770482958336"/>
//            return body.replaceAll(".*ret=\"(\\d+)\".*", "$1");
            assert body != null;
            return body.replaceAll(".*ret=\"([a-zA-Z0-9#\\-_]+)\".*", "$1");


        } catch (Exception e) {
            log.error("Error storing Reference Number: {}", uid, e);
            return null;
        }
    }

    public String getAadhaarFromReference(String referenceNumber) {
        try {
            String url = "https://kua25.maharashtra.gov.in/kua25/KUA/rest/reqDataVault" +
                    "?id=" + referenceNumber + "&operation=GETUID";

            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            String body = response.getBody();
            log.debug("Response body for get Aadhaar From Reference Number: {}", body);

            // <KuaRes ret="840588404141"/>
            assert body != null;
            return body.replaceAll(".*ret=\"(\\d{12})\".*", "$1");

        } catch (Exception e) {
            log.error("Error getting Aadhaar from Reference Number: {}", referenceNumber, e);
            return null;
        }
    }

    public String extractUidFromXml(String xml) {
        try {
            // Example: <UidData uid="1113403268824944640">
            return xml.replaceAll(".*<UidData uid=\"(\\d+)\".*", "$1");
        } catch (Exception e) {
//            e.printStackTrace();
            log.error("Error extracting UID from XML: {}", xml, e);
            return null;
        }
    }

    @Transactional
    public void persistVerificationRelatedProperties(String uuid, boolean isDependent, AadhaarUserInfoDTO aadhaarUserInfoDTO) {
        Timestamp verifiedAt = new Timestamp(System.currentTimeMillis());

        if (isDependent) {
            log.info("Setting Relative Aadhaar Reference Number {} for given individual with UUID {} : at {}", aadhaarUserInfoDTO.getName(), uuid, verifiedAt);
            userDetailsRepository.setRelativeAadhaarUserInfo(uuid, aadhaarUserInfoDTO.getName(), aadhaarUserInfoDTO.getDob(), aadhaarUserInfoDTO.getGender(),
                    aadhaarUserInfoDTO.getDistrict(), aadhaarUserInfoDTO.getPincode(), aadhaarUserInfoDTO.getAddress(), aadhaarUserInfoDTO.getReferenceNumber(), verifiedAt);
        } else {
            log.info("Setting Aadhaar Verified at {} for given individual with UUID {}", verifiedAt, uuid);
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

        return new VerifyOtpResponseDTO(husbandExists, relativeName, isRelativeAadhaarVerified, isCastFormSubmitted);
    }

    private Boolean isValidAadhaar(String aadhaar) {
        String aadhaarRegex = "^[2-9]{1}[0-9]{11}$";
        return aadhaar != null && aadhaar.matches(aadhaarRegex);
    }

    private @NotNull AadhaarAuthResponseDTO getAadhaarAuthResponseDTO(String uuid, String auaResponse, boolean alreadyAadhaarVerified) {
        boolean husbandExists = Boolean.TRUE.equals(userDetailsRepository.doesHusbandExist(uuid));
        String relativeName = Optional.ofNullable(userDetailsRepository.findRelativeNameByUuid(uuid)).orElse("");
        boolean isRelativeAadhaarVerified = userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid) != null;
        String castValue = userDetailsRepository.findCastByUuid(uuid);
        boolean isCastFormSubmitted = castValue != null && !castValue.trim().isEmpty();

        return new AadhaarAuthResponseDTO(
                auaResponse,
                uuid,
                husbandExists,
                relativeName,
                isRelativeAadhaarVerified,
                alreadyAadhaarVerified,
                isCastFormSubmitted
        );
    }

    private String getClientIp(HttpServletRequest request) {
        String remoteAddr = request.getHeader("X-Forwarded-For");
        if (remoteAddr == null || remoteAddr.isEmpty()) {
            remoteAddr = request.getRemoteAddr();
        }
        return remoteAddr;
    }
}
*/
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
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.Random;

@Service
@Slf4j
public class AuthRequestServiceImpl implements AuthRequestService {

    private static final Random RANDOM = new Random();

    private final RestTemplate restTemplate;
    private final AsyncHttpXmlService asyncHttpXmlService;
    private final HttpServletRequest httpServletRequest;
    private final UserDetailsRepository userDetailsRepository;
    private final UserDetailsMapper userDetailsMapper;
    private final AESUtil aesUtil;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;
    private final GenerateTokenValues generateTokenService;

    @Value("${aua.sendOtpUrl}")
    private String auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private String kuaURlForOtpVerification;

    @Value("${kua.xmlStorageURI}")
    private String xmlStorageURI;
    public AuthRequestServiceImpl(
            @Qualifier("restTemplateTwo") RestTemplate restTemplate,
            AsyncHttpXmlService asyncHttpXmlService,
            HttpServletRequest httpServletRequest,
            UserDetailsRepository userDetailsRepository,
            UserDetailsMapper userDetailsMapper,
            AESUtil aesUtil,
            GenerateTokenForVerifyOTP generateTokenForVerifyOTP,
            GenerateTokenValues generateTokenService
    ) {
        this.restTemplate = restTemplate;
        this.asyncHttpXmlService = asyncHttpXmlService;
        this.httpServletRequest = httpServletRequest;
        this.userDetailsRepository = userDetailsRepository;
        this.userDetailsMapper = userDetailsMapper;
        this.aesUtil = aesUtil;
        this.generateTokenForVerifyOTP = generateTokenForVerifyOTP;
        this.generateTokenService = generateTokenService;
    }

    // --------------------------------------------------------------------
    // SEND OTP (AUA)
    // --------------------------------------------------------------------
    @Override
    public AadhaarAuthResponseDTO sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest) {

        String decryptedAadhaar = aesUtil.decrypt(sentOtpRequest.getAadhaar());
        String decryptedCaptcha = aesUtil.decrypt(sentOtpRequest.getCaptcha());

        log.info("Decrypted Aadhaar = {}", decryptedAadhaar);

        validateAadhaar(decryptedAadhaar);
        validateCaptcha(decryptedCaptcha);

        if (sentOtpRequest.getIsDependent()) {
            handleDependentFlow(sentOtpRequest, decryptedAadhaar);
        } else {
            AadhaarAuthResponseDTO response = handleNonDependentFlow(decryptedAadhaar);
            if (response != null) return response;
        }

        UserDetails userDetails = userDetailsMapper.toEntity(sentOtpRequest);
        userDetails.setIpAddress(getClientIp());
        userDetailsRepository.save(userDetails);

        try {
            String txn = generateTxnOrUuid(sentOtpRequest, decryptedAadhaar);
            log.info("Generated transaction number = {}", txn);

            String requestBody = generateTokenService.generateTokenValuesUsingAadhar(decryptedAadhaar, txn);

            asyncHttpXmlService.postXmlAsync(
                    auaURlForSendingOtp,
                    requestBody,
                    "AUA SEND OTP"
            );

            return buildAadhaarResponse(txn, "", sentOtpRequest.getIsDependent());

        } catch (ResourceAccessException ex) {
            log.error("Timeout/I-O error while calling AUA server for Aadhaar {}", decryptedAadhaar, ex);
            throw new ResourceNotFoundException("We’re experiencing high traffic. Please try again later.");
        } catch (Exception e) {
            log.error("Unexpected error during AUA call for Aadhaar {}", decryptedAadhaar, e);
            throw new ResourceNotFoundException("Unable to process OTP at this moment. Please try again later.");
        }
    }


    // --------------------------------------------------------------------
    // VERIFY OTP (KUA)
    // --------------------------------------------------------------------
    @Override
    public String verifyOTPByKUA(VerifyOtpRequest req) {

        String decryptedAadhaar = aesUtil.decrypt(req.getAadhaar());
        validateAadhaar(decryptedAadhaar);

        validateDependentVerification(req);

        try {
            String requestBody = generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(
                    decryptedAadhaar, req.getOtp(), req.getUuid());

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);
            HttpEntity<String> entity = new HttpEntity<>(requestBody, headers);
            log.info("[KUA] Verify OTP request body: {}", requestBody);
            String response = restTemplate.postForObject(kuaURlForOtpVerification, entity, String.class);
            log.info("[KUA] Verify OTP response: {}", response);
            return response;

        } catch (ResourceAccessException ex) {
            log.error("[KUA][Timeout/I-O] OTP verification error. Aadhaar {} | Reason {}", decryptedAadhaar, ex.getMessage());
            throw new ResourceNotFoundException("KUA verification server is busy. Try again later.");
        } catch (ResourceNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("[KUA][Unexpected] OTP verify error Aadhaar {}", decryptedAadhaar, ex);
            throw new ResourceNotFoundException("Unable to verify OTP at this moment. Try again later.");
        }
    }

    // --------------------------------------------------------------------
    // UID & Reference Mapping
    // --------------------------------------------------------------------
    @Override
    public String storeReferenceNumber(String uid) {
        try {
            String url = xmlStorageURI + "?id=" +
                    uid + "&operation=STRUID";

            String response = restTemplate.getForObject(url, String.class);
            return extractXmlValue(response, "([a-zA-Z0-9#\\-_]+)");

        } catch (Exception ex) {
            log.error("Error storing Reference Number: {}", uid, ex);
            return null;
        }
    }

    @Override
    public String getAadhaarFromReference(String referenceNumber) {
        try {
            String url =  xmlStorageURI + "?id=" +
                    referenceNumber + "&operation=GETUID";

            String response = restTemplate.getForObject(url, String.class);
            return extractXmlValue(response, "(\\d{12})");

        } catch (Exception ex) {
            log.error("Error getting Aadhaar from Reference {}", referenceNumber, ex);
            return null;
        }
    }

    @Override
    public String extractUidFromXml(String xml) {
        return extractXmlValue(xml, "(\\d+)");
    }

    // --------------------------------------------------------------------
    // DB UPDATE AFTER VERIFICATION
    // --------------------------------------------------------------------
    @Override
    @Transactional
    public void persistVerificationRelatedProperties(String uuid, boolean isDependent, AadhaarUserInfoDTO dto) {
        Timestamp verifiedAt = new Timestamp(System.currentTimeMillis());

        if (isDependent) {
            userDetailsRepository.setRelativeAadhaarUserInfo(uuid, dto.getName(), dto.getDob(), dto.getGender(),
                    dto.getDistrict(), dto.getPincode(), dto.getAddress(), dto.getReferenceNumber(), verifiedAt);
        } else {
            userDetailsRepository.setAadhaarUserInfo(uuid, dto.getName(), dto.getDob(), dto.getGender(),
                    dto.getDistrict(), dto.getPincode(), dto.getAddress(), dto.getCo(), dto.getReferenceNumber(), verifiedAt);
        }
    }

    @Override
    public VerifyOtpResponseDTO findDetailsForVerifyOtpResponse(String uuid) {
        return new VerifyOtpResponseDTO(
                userDetailsRepository.doesHusbandExist(uuid),
                userDetailsRepository.findRelativeNameByUuid(uuid),
                userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid) != null,
                Optional.ofNullable(userDetailsRepository.findCastByUuid(uuid))
                        .map(v -> !v.trim().isEmpty())
                        .orElse(false)
        );
    }


    // --------------------------------------------------------------------
    // PRIVATE HELPERS
    // --------------------------------------------------------------------
    private void validateAadhaar(String aadhaar) {
        if (aadhaar == null || !aadhaar.matches("^[2-9]{1}[0-9]{11}$")) {
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }
    }

    private void validateCaptcha(String captcha) {
        if (userDetailsRepository.countByCaptcha(captcha) == 0) {
            throw new ResourceAlreadyExists("Invalid Captcha " + captcha);
        }
    }

    private void handleDependentFlow(SentOtpRequest req, String aadhaar) {
        if (req.getUuid() == null || req.getUuid().isBlank())
            throw new ResourceNotFoundException("UUID is required.");

        Long uuidCount = userDetailsRepository.countByUuid(req.getUuid());
        if (uuidCount == 0)
            throw new ResourceNotFoundException("Aadhaar with UUID " + req.getUuid() + " not registered.");

        String applicantAadhaar = userDetailsRepository.findApplicantAadhaarByUuid(req.getUuid());
        if (aadhaar.equals(applicantAadhaar))
            throw new ResourceAlreadyExists("Relative Aadhaar number cannot be the same as applicant Aadhaar number.");
    }

    private AadhaarAuthResponseDTO handleNonDependentFlow(String aadhaar) {
        Long aadhaarCount = userDetailsRepository.countByAadhaarNo(aadhaar);
        if (aadhaarCount == 0)
            throw new ResourceNotFoundException("हा आधार क्रमांक मुख्यमंत्री माझी लाडकी बहिण योजनेच्या यादीत नाही.");

        Long verifiedCount = userDetailsRepository.isVerifiedWithinLastYear(aadhaar);
        boolean alreadyVerified = verifiedCount != null && verifiedCount > 0;

        if (alreadyVerified) {
            String uuid = userDetailsRepository.findUuidByAadhaarNumber(aadhaar);
            log.info("Aadhaar already verified within last year, uuid={}", uuid);
            return buildAadhaarResponse(uuid, null, true);
        }
        return null;
    }

    private void validateDependentVerification(VerifyOtpRequest req) {
        if (!req.getIsDependent()) return;

        if (req.getUuid() == null || req.getUuid().isBlank())
            throw new ResourceNotFoundException("UUID is required.");

        Long uuidCount = userDetailsRepository.countByUuid(req.getUuid());
        if (uuidCount == 0)
            throw new ResourceNotFoundException("Aadhaar with UUID " + req.getUuid() + " not registered.");
    }

    private String generateTxnOrUuid(SentOtpRequest req, String aadhaar) {
        if (req.getIsDependent()) {
            userDetailsRepository.setRelativeAadhaarNumber(req.getUuid(), aadhaar);
            return req.getUuid();
        }

        String randomNumber = String.valueOf(RANDOM.nextInt(999_999_999));
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
        String txn = "OTP-Alpha-" + randomNumber + timestamp;

        userDetailsRepository.setTxnAsUuidForAadhaarNumber(txn, aadhaar);
        return txn;
    }

    private String extractXmlValue(String xml, String regexGroup) {
        if (xml == null) return null;
        return xml.replaceAll(".*ret=\"" + regexGroup + "\".*", "$1")
                .replaceAll(".*uid=\"" + regexGroup + "\".*", "$1");
    }

    private String getClientIp() {
        String ip = httpServletRequest.getHeader("X-Forwarded-For");
        return (ip != null && !ip.isEmpty()) ? ip : httpServletRequest.getRemoteAddr();
    }

    private AadhaarAuthResponseDTO buildAadhaarResponse(String uuid, String auaResponse, boolean alreadyVerified) {
        return new AadhaarAuthResponseDTO(
                auaResponse,
                uuid,
                userDetailsRepository.doesHusbandExist(uuid),
                Optional.ofNullable(userDetailsRepository.findRelativeNameByUuid(uuid)).orElse(""),
                userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid) != null,
                alreadyVerified,
                Optional.ofNullable(userDetailsRepository.findCastByUuid(uuid))
                        .map(v -> !v.trim().isEmpty())
                        .orElse(false)
        );
    }
}
