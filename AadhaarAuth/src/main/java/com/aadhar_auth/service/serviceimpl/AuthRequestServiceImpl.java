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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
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
    public CompletableFuture<AadhaarAuthResponseDTO> sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest) {

        return CompletableFuture.supplyAsync(() -> {
            try {
                // --- decrypt + validate ---
                String decryptedAadhaar = aesUtil.decrypt(sentOtpRequest.getAadhaar());
                String decryptedCaptcha = aesUtil.decrypt(sentOtpRequest.getCaptcha());
                log.info("decrypted aadhaar: {}", decryptedAadhaar);

                validateAadhaarAndCaptcha(sentOtpRequest, decryptedAadhaar, decryptedCaptcha);

                // --- persist user info ---
                UserDetails userDetails = userDetailsMapper.toEntity(sentOtpRequest);
                userDetails.setIpAddress(getClientIp(httpServletRequest));
                userDetailsRepository.save(userDetails);

                // --- generate txn ---
                String txnNo = generateTxn(sentOtpRequest);
                log.info("Generated transaction number: {}", txnNo);

                String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(decryptedAadhaar, txnNo);

                // --- async HTTP call ---
                log.info("Sending async OTP request to AUA...");
                String response = asyncHttpXmlService.postXmlAsync(
                        auaURlForSendingOtp, requestBody, "AUA SEND OTP"
                ).join();  // wait in worker thread (non-blocking for Tomcat)

                // --- update DB ---
                updateUserDetails(sentOtpRequest, decryptedAadhaar, txnNo);

                return getAadhaarAuthResponseDTO(txnNo, response, false);

            } catch (Exception e) {
                throw new CompletionException(e);
            }
        });
    }

    // helper methods (simplified)
    private void validateAadhaarAndCaptcha(SentOtpRequest req, String aadhaar, String captcha) {
        if (!isValidAadhaar(aadhaar)) throw new ResourceNotFoundException("Invalid Aadhaar Number.");

        Long countByCaptcha = userDetailsRepository.countByCaptcha(captcha);
        if (countByCaptcha == 0) throw new ResourceAlreadyExists("Invalid Captcha " + captcha);
    }

    private String generateTxn(SentOtpRequest req) {
        if (req.getIsDependent()) return req.getUuid();
        String randomNumber = String.valueOf(randomNo.nextInt(999999999));
        String timeStamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
        return "OTP-Alpha-" + randomNumber + timeStamp;
    }

    private void updateUserDetails(SentOtpRequest req, String aadhaar, String txnNo) {
        if (req.getIsDependent())
            userDetailsRepository.setRelativeAadhaarNumber(req.getUuid(), aadhaar);
        else
            userDetailsRepository.setTxnAsUuidForAadhaarNumber(txnNo, aadhaar);
    }

    /*private String getClientIp(HttpServletRequest request) {
        return Optional.ofNullable(request.getHeader("X-FORWARDED-FOR"))
                .orElse(request.getRemoteAddr());
    }*/

   /* public AadhaarAuthResponseDTO sendOtpUsingAUAbyAadhaar(SentOtpRequest sentOtpRequest) throws Exception {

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



        }
        else {
            Long aadhaarCount = userDetailsRepository.countByAadhaarNo(decryptedAadhaar);
            if (aadhaarCount == 0) {
                logger.warn("Aadhaar number not found in scheme list: {}", decryptedAadhaar);
                throw new ResourceNotFoundException("हा आधार क्रमांक मुख्यमंत्री माझी लाडकी बहिण योजनेच्या यादीत नाही.");
            }

            Long count = userDetailsRepository.isVerifiedWithinLastYear(decryptedAadhaar);
            boolean isVerified = count != null && count > 0;
            logger.info("Aadhaar [{}] verification status: {}", decryptedAadhaar, isVerified);

            if (isVerified) {
                uuid = userDetailsRepository.findUuidByAadhaarNumber(decryptedAadhaar);
                logger.info("Aadhaar already verified within last year, uuid={}", uuid);
                return getAadhaarAuthResponseDTO(uuid, null, true);
            }
        }


        Long countByCaptcha = userDetailsRepository.countByCaptcha(decryptedCaptcha);
        logger.info("captcha is present or not {}", countByCaptcha);
        if (countByCaptcha == 0) {
            throw new ResourceAlreadyExists("Invalid Captcha " + decryptedCaptcha);
        }

        UserDetails userDetails = userDetailsMapper.toEntity(sentOtpRequest);
        userDetails.setIpAddress(getClientIp(httpServletRequest));
        userDetailsRepository.save(userDetails);

        extracted(sentOtpRequest);

        try {
            String txnNo;
            if (sentOtpRequest.getIsDependent()) {
                txnNo = sentOtpRequest.getUuid();
            } else {
                String randomNumber = String.valueOf(randomNo.nextInt(999999999));
                String currentTimeStamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
                txnNo = "OTP-Alpha-" + randomNumber + currentTimeStamp;
            }

            logger.info("Generated transaction number: {}", txnNo);
            String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(decryptedAadhaar, txnNo);

            // ASYNC CALL WITH LOGS
            logger.info("Sending async OTP request to AUA...");
            asyncHttpXmlService.postXmlAsync(
                    auaURlForSendingOtp,
                    requestBody,
                    "AUA SEND OTP"
            );

            *//*future.whenComplete((resp, error) -> {
                if (error != null) {
                    logger.error("[ASYNC] AUA OTP request failed: {}", error.getMessage(), error);
                } else {
                    logger.info("[ASYNC] AUA OTP response received: {}", resp);
                    // You can update DB or log the status here
                }
            });*//*

            if (sentOtpRequest.getIsDependent()) {
                uuid = sentOtpRequest.getUuid();
                userDetailsRepository.setRelativeAadhaarNumber(uuid, decryptedAadhaar);
            } else {
                userDetailsRepository.setTxnAsUuidForAadhaarNumber(txnNo, decryptedAadhaar);
                uuid = txnNo;
            }

            return getAadhaarAuthResponseDTO(uuid, "", false);

        }
        catch (java.util.concurrent.TimeoutException e) {
            logger.error("AUA server timeout after 30 seconds for Aadhaar: {}", decryptedAadhaar);
            throw new ResourceNotFoundException("AUA server is taking longer to respond. Please try again later.");
        } catch (ResourceAccessException ex) {
            logger.error("Timeout or I/O error while calling AUA server for Aadhaar: {}", decryptedAadhaar, ex);
            throw new ResourceNotFoundException("We’re experiencing high traffic. Please try again later.");
        } catch (Exception e) {
            logger.error("Unexpected error during AUA call for Aadhaar: {}", decryptedAadhaar, e);
            throw new ResourceNotFoundException("Unable to process OTP at this moment. Please try again later.");
        }
    }

    @Transactional
    private void extracted(SentOtpRequest sentOtpRequest) {
        UserDetails userDetails = userDetailsMapper.toEntity(sentOtpRequest);
        userDetails.setIpAddress(getClientIp(httpServletRequest));
        userDetailsRepository.save(userDetails);
    }*/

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
