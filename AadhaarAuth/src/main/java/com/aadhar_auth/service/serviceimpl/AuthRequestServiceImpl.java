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
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.GenerateTokenForVerifyOTP;
import com.aadhar_auth.service.GenerateTokenValues;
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
import java.util.Random;

@Service
@RequiredArgsConstructor
public class AuthRequestServiceImpl implements AuthRequestService {

    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;

    @Autowired
    @Qualifier("restTemplateTwo")
    RestTemplate restTemplate;

    private final AESUtil aesUtil;
    private final UserDetailsMapper userDetailsMapper;
    private final UserDetailsRepository userDetailsRepository;
    private final HttpServletRequest httpServletRequest;

    private static final Logger logger = LoggerFactory.getLogger(AuthRequestServiceImpl.class);
    private static Random randomNo = new Random();

    @Value("${aua.sendOtpUrl}")
    private String auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private String kuaURlForOtpVerification;

    @Value("${decryptionURl}")
    private String decryptionURl;


    public AadhaarAuthResponseDTO sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest) throws Exception {

        // Validations
        String decryptedAadhaar = aesUtil.decrypt(sentOtpRequest.getAadhaar());
        String decryptedCaptcha = aesUtil.decrypt(sentOtpRequest.getCaptcha());
        logger.info("decrypted aadhaar: {}.", decryptedAadhaar);

        if (!isValidAadhaar(decryptedAadhaar)) {
            logger.warn("Invalid Aadhaar number in sent otp: {}. Aadhaar must be a 12-digit number starting with 2-9.", decryptedAadhaar);
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }

        logger.info("Send OTP request for dependent: {}", sentOtpRequest.getIsDependent());
        String uuid;
        if (sentOtpRequest.getIsDependent()) {

            if (sentOtpRequest.getUuid() == null || sentOtpRequest.getUuid().isBlank())
                throw new ResourceNotFoundException("UUID is required.");

            Long uuidCount = userDetailsRepository.countByUuid(sentOtpRequest.getUuid());
            logger.info("testing UUID is present or not {}.", uuidCount);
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
            logger.info("testing aadhaar is present or not {}.", aadhaarCount);
            if (aadhaarCount == 0) {
                throw new ResourceNotFoundException("हा आधार क्रमांक मुख्यमंत्री माझी लाडकी बहिण योजनेच्या यादीत नाही.");
            }

            Long count = userDetailsRepository.isVerifiedWithinLastYear(decryptedAadhaar);
            Boolean isVerified = count > 0;
            logger.info("aadhaar number verification status: {} for aadhaar number: {}", isVerified, decryptedAadhaar);
            if (isVerified) {
//                throw new ResourceAlreadyExists("Aadhaar already verified for the current year.");
                uuid = userDetailsRepository.findUuidByAadhaarNumber(decryptedAadhaar);
                return getAadhaarAuthResponseDTO(uuid, null, true);
            }
        }

        Long countByCaptcha = userDetailsRepository.countByCaptcha(decryptedCaptcha);
        logger.info("captcha is present or not {}", countByCaptcha);
        if (countByCaptcha == 0) {
            throw new ResourceAlreadyExists("Invalid Captcha " + decryptedCaptcha);
        }

        extracted(sentOtpRequest);
        try {
            String txnNo;
            if (sentOtpRequest.getIsDependent()) {
                txnNo = sentOtpRequest.getUuid();
            } else {
                String randomNumber = String.valueOf(randomNo.nextInt(999999999));
                // Format the current date and time using the defined formatter.
                String currentTimeStamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
                txnNo = "OTP-Alpha-" + randomNumber + currentTimeStamp;
            }
            String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(decryptedAadhaar, txnNo);
            logger.info("AuaRequestBody : {}", requestBody);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(requestBody, headers);
            String auaResponse = restTemplate.postForObject(auaURlForSendingOtp, requestEntity, String.class);
            logger.info("auaXMLResponse {}", auaResponse);

            if (sentOtpRequest.getIsDependent()) {
                uuid = sentOtpRequest.getUuid();
                logger.info("updating relative Aadhaar Number of individual with Aadhaar UUID {} with {}", uuid, decryptedAadhaar);
                userDetailsRepository.setRelativeAadhaarNumber(uuid, decryptedAadhaar);
            } else {
                userDetailsRepository.setTxnAsUuidForAadhaarNumber(txnNo, decryptedAadhaar);
                uuid = txnNo;
            }

            return getAadhaarAuthResponseDTO(uuid, auaResponse, false);

        } catch (ResourceAccessException ex) {
            logger.error("Timeout or I/O error while calling AUA server: {}", ex.getMessage(), ex);

            if (ex.getCause() instanceof java.net.SocketTimeoutException) {
                throw new ResourceNotFoundException("AUA server is taking longer to respond. Please try again after some time.");
            } else {
                throw new ResourceNotFoundException("We’re experiencing high traffic. Please try again later.");
            }
        }
    }

    @Transactional
    private void extracted(SentOtpRequest sentOtpRequest) {
        UserDetails userDetails = userDetailsMapper.toEntity(sentOtpRequest);
        userDetails.setIpAddress(getClientIp(httpServletRequest));
        userDetailsRepository.save(userDetails);
    }

    private @NotNull AadhaarAuthResponseDTO getAadhaarAuthResponseDTO(String uuid, String auaResponse, boolean alreadyAadhaarVerified) {
        Boolean husbandExists = userDetailsRepository.doesHusbandExist(uuid);
        String relativeName = userDetailsRepository.findRelativeNameByUuid(uuid);
        boolean isRelativeAadhaarVerified = false;
        Timestamp relativeAadhaarVerifiedAt = userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid);
        if (relativeAadhaarVerifiedAt != null)
            isRelativeAadhaarVerified = true;

        String castValue = userDetailsRepository.findCastByUuid(uuid);
        Boolean isCastFormSubmitted = castValue != null && !castValue.trim().isEmpty();

        AadhaarAuthResponseDTO dto = new AadhaarAuthResponseDTO(auaResponse, uuid, husbandExists, relativeName, isRelativeAadhaarVerified, alreadyAadhaarVerified, isCastFormSubmitted);
        return dto;

    }


       // return new AadhaarAuthResponseDTO(auaResponse, uuid, husbandExists, relativeName, isRelativeAadhaarVerified, alreadyAadhaarVerified);


    public String verifyOTPByKUA(VerifyOtpRequest verifyOtpRequest) throws Exception {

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

        try {

            String kuaRequestBody = generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(decryptedAadhaar, verifyOtpRequest.getOtp(), verifyOtpRequest.getUuid());
            logger.info("Generated KUA Request Body for OTP Verification: {}", kuaRequestBody);
            System.out.println("KuaRequestBody : " + kuaRequestBody);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(kuaRequestBody, headers);
            String kuaXMLResponse = restTemplate.postForObject(kuaURlForOtpVerification, requestEntity, String.class);
            logger.info("Received KUA Response: {}", kuaXMLResponse);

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
