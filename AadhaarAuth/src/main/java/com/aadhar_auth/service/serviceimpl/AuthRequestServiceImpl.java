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
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import reactor.core.publisher.Mono;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthRequestServiceImpl implements AuthRequestService {

    private static final Logger log = LoggerFactory.getLogger(AuthRequestServiceImpl.class);

    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;
    private final AESUtil aesUtil;
    private final UserDetailsMapper userDetailsMapper;
    private final UserDetailsRepository userDetailsRepository;
    private final HttpServletRequest httpServletRequest;
    private final AsyncHttpXmlService asyncHttpXmlService;

    @Qualifier("restTemplateTwo")
    private final RestTemplate restTemplate;

    @Value("${aua.sendOtpUrl}")
    private String auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private String kuaURlForOtpVerification;

    // ========= Public API (now short & readable) =========

    @Transactional
    public AadhaarAuthResponseDTO sendOtpUsingAUAbyAadhaar(SentOtpRequest req) throws Exception {
        // Decrypt
        final String aadhaar = aesUtil.decrypt(req.getAadhaar());
        final String captcha = aesUtil.decrypt(req.getCaptcha());

        // Validate
        validateAadhaarOrThrow(aadhaar);
        if (isDependent(req)) {
            validateDependentOrThrow(req, aadhaar);
        } else {
            String alreadyVerifiedUuid = validateApplicantOrReturnUuidIfAlreadyVerified(aadhaar);
            if (alreadyVerifiedUuid != null) {
                return buildSendOtpResponse(alreadyVerifiedUuid, true);
            }
        }
        validateCaptchaOrThrow(captcha);

        // DB: persist request once
        persistUserDetails(req);

        // Build txn and payload
        final String txnNo = isDependent(req) ? req.getUuid() : newTxnNo();
        final String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(aadhaar, txnNo);
        log.info("sendOtp txnNo={} for Aadhaar {}", txnNo, maskAadhaar(aadhaar));

        // Kick off concurrent HTTP (non-blocking)
        startAuaOtpAsync(txnNo, aadhaar, requestBody);

        // Update references synchronously
        final String uuid = updateReferencesAfterSendOtp(req, txnNo, aadhaar);

        // Return lightweight response; AUA outcome tracked asynchronously
        return buildSendOtpResponse(uuid, false);
    }

    public String verifyOTPByKUA(VerifyOtpRequest req) throws Exception {
        final String aadhaar = aesUtil.decrypt(req.getAadhaar());

        validateAadhaarOrThrow(aadhaar);
        if (isDependent(req)) validateDependentUuidExistsOrThrow(req.getUuid());

        try {
            HttpEntity<String> entity = buildKuaRequestEntity(
                    generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(
                            aadhaar, req.getOtp(), req.getUuid()));

            String xml = restTemplate.postForObject(kuaURlForOtpVerification, entity, String.class);
            log.info("KUA verify OK for {}", maskAadhaar(aadhaar));
            return xml;
        } catch (ResourceAccessException ex) {
            log.error("KUA verify timeout/IO for {}", maskAadhaar(aadhaar), ex);
            throw new ResourceNotFoundException("Verification service timeout. Try again.");
        }
    }

    @Transactional
    public void persistVerificationRelatedProperties(String uuid, boolean isDependent, AadhaarUserInfoDTO dto) {
        Timestamp verifiedAt = new Timestamp(System.currentTimeMillis());
        if (isDependent) {
            userDetailsRepository.setRelativeAadhaarUserInfo(
                    uuid, dto.getName(), dto.getDob(), dto.getGender(),
                    dto.getDistrict(), dto.getPincode(), dto.getAddress(), dto.getReferenceNumber(), verifiedAt
            );
        } else {
            userDetailsRepository.setAadhaarUserInfo(
                    uuid, dto.getName(), dto.getDob(), dto.getGender(),
                    dto.getDistrict(), dto.getPincode(), dto.getAddress(), dto.getCo(), dto.getReferenceNumber(), verifiedAt
            );
        }
    }

    @Override
    public VerifyOtpResponseDTO findDetailsForVerifyOtpResponse(String uuid) {
        Boolean husbandExists = userDetailsRepository.doesHusbandExist(uuid);
        String relativeName = userDetailsRepository.findRelativeNameByUuid(uuid);
        boolean isRelativeAadhaarVerified = userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid) != null;
        String castValue = userDetailsRepository.findCastByUuid(uuid);
        boolean isCastFormSubmitted = castValue != null && !castValue.trim().isEmpty();
        return new VerifyOtpResponseDTO(husbandExists, relativeName, isRelativeAadhaarVerified, isCastFormSubmitted);
    }

    // ========= Interface helper methods (simple network + XML) =========

    @Override
    public String storeReferenceNumber(String uid) {
        try {
            String url = "https://kua25.maharashtra.gov.in/kua25/KUA/rest/reqDataVault"
                    + "?id=" + uid + "&operation=STRUID";
            ResponseEntity<String> res = restTemplate.getForEntity(url, String.class);
            String body = res.getBody();
            log.debug("StoreReference response body: {}", body);
            return body != null ? body.replaceAll(".*ret=\"([a-zA-Z0-9#\\-_]+)\".*", "$1") : null;
        } catch (Exception e) {
            log.error("Error in storeReferenceNumber for uid={}", uid, e);
            return null;
        }
    }

    @Override
    public String getAadhaarFromReference(String referenceNumber) {
        try {
            String url = "https://kua25.maharashtra.gov.in/kua25/KUA/rest/reqDataVault"
                    + "?id=" + referenceNumber + "&operation=GETUID";
            ResponseEntity<String> res = restTemplate.getForEntity(url, String.class);
            String body = res.getBody();
            log.debug("getAadhaarFromReference body: {}", body);
            return body != null ? body.replaceAll(".*ret=\"(\\d{12})\".*", "$1") : null;
        } catch (Exception e) {
            log.error("Error in getAadhaarFromReference for ref={}", referenceNumber, e);
            return null;
        }
    }

    @Override
    public String extractUidFromXml(String xml) {
        try {
            // safer XML extraction using regex (you could upgrade to DOM parsing later)
            return xml != null ? xml.replaceAll(".*<UidData uid=\"(\\d+)\".*", "$1") : null;
        } catch (Exception e) {
            log.error("Error extracting UID from XML", e);
            return null;
        }
    }

    // ========= Private “commoned-out” helpers =========

    // ---- validations ----

    private void validateAadhaarOrThrow(String aadhaar) {
        if (!isValidAadhaar(aadhaar)) {
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }
    }

    private void validateDependentOrThrow(SentOtpRequest req, String decryptedAadhaar) {
        validateDependentUuidExistsOrThrow(req.getUuid());
        String applicantAadhaar = userDetailsRepository.findApplicantAadhaarByUuid(req.getUuid());
        if (applicantAadhaar != null && applicantAadhaar.equals(decryptedAadhaar)) {
            throw new ResourceAlreadyExists("Relative Aadhaar number cannot be the same as applicant Aadhaar number.");
        }
    }

    private void validateDependentUuidExistsOrThrow(String uuid) {
        if (uuid == null || uuid.isBlank()) {
            throw new ResourceNotFoundException("UUID is required.");
        }
        Long uuidCount = userDetailsRepository.countByUuid(uuid);
        if (uuidCount == 0) {
            throw new ResourceNotFoundException("Aadhaar with UUID " + uuid + " not registered.");
        }
    }

    /**
     * Returns UUID if already verified within last year; null otherwise.
     */
    private String validateApplicantOrReturnUuidIfAlreadyVerified(String aadhaar) {
        Long aadhaarCount = userDetailsRepository.countByAadhaarNo(aadhaar);
        if (aadhaarCount == 0) {
            throw new ResourceNotFoundException("हा आधार क्रमांक मुख्यमंत्री माझी लाडकी बहिण योजनेच्या यादीत नाही.");
        }
        Long count = userDetailsRepository.isVerifiedWithinLastYear(aadhaar);
        if (count != null && count > 0) {
            return userDetailsRepository.findUuidByAadhaarNumber(aadhaar);
        }
        return null;
    }

    private void validateCaptchaOrThrow(String captcha) {
        Long countByCaptcha = userDetailsRepository.countByCaptcha(captcha);
        if (countByCaptcha == 0) {
            throw new ResourceAlreadyExists("Invalid Captcha " + captcha);
        }
    }

    // ---- db / mapping ----

    @Transactional
    protected void persistUserDetails(SentOtpRequest req) {
        UserDetails userDetails = userDetailsMapper.toEntity(req);
        userDetails.setIpAddress(clientIp(httpServletRequest));
        userDetailsRepository.save(userDetails);
    }

    /**
     * Returns uuid that the client should use after OTP send.
     */
    @Transactional
    protected String updateReferencesAfterSendOtp(SentOtpRequest req, String txnNo, String aadhaar) {
        if (isDependent(req)) {
            userDetailsRepository.setRelativeAadhaarNumber(req.getUuid(), aadhaar);
            return req.getUuid();
        } else {
            userDetailsRepository.setTxnAsUuidForAadhaarNumber(txnNo, aadhaar);
            return txnNo;
        }
    }

    // ---- http kickoff (concurrent) ----

    private void startAuaOtpAsync(String txnNo, String aadhaar, String requestBody) {
        Mono<String> call = asyncHttpXmlService
                .postXml(auaURlForSendingOtp, requestBody, "AUA SEND OTP")
                .doOnSuccess(resp -> {
                    log.info("[AUA][OTP] dispatched txn={} aadhaar={}", txnNo, maskAadhaar(aadhaar));
                    // Optional: if you maintain status, call repo methods here:
                    // userDetailsRepository.markOtpDispatched(txnNo);
                })
                .doOnError(err -> {
                    log.error("[AUA][OTP] FAILED txn={} reason={}", txnNo, err.toString());
                    // userDetailsRepository.markOtpDispatchFailed(txnNo);
                });

        // Fire-and-forget (non-blocking). No .block()/.toFuture().get() here.
        call.subscribe();
    }

    // ---- verify helpers ----

    private HttpEntity<String> buildKuaRequestEntity(String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_XML);
        return new HttpEntity<>(body, headers);
    }

    // ---- small utils ----

    private static boolean isDependent(SentOtpRequest req) {
        return Boolean.TRUE.equals(req.getIsDependent());
    }
    private static boolean isDependent(VerifyOtpRequest req) {
        return Boolean.TRUE.equals(req.getIsDependent());
    }

    private String newTxnNo() {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
        return "OTP-Alpha-" + UUID.randomUUID() + "-" + ts;
    }

    private static String maskAadhaar(String a) {
        if (a == null || a.length() < 4) return "****";
        return "XXXX-XXXX-" + a.substring(a.length() - 4);
    }

    private String clientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) return xf.split(",")[0].trim();
        String xr = request.getHeader("X-Real-IP");
        return (xr != null && !xr.isBlank()) ? xr : request.getRemoteAddr();
    }

    private Boolean isValidAadhaar(String aadhaar) {
        String aadhaarRegex = "^[2-9]{1}[0-9]{11}$";
        return aadhaar != null && aadhaar.matches(aadhaarRegex);
    }

    // ---- unchanged: response builder ----

    private @NotNull AadhaarAuthResponseDTO buildSendOtpResponse(String uuid, boolean alreadyAadhaarVerified) {
        boolean husbandExists = Boolean.TRUE.equals(userDetailsRepository.doesHusbandExist(uuid));
        String relativeName = Optional.ofNullable(userDetailsRepository.findRelativeNameByUuid(uuid)).orElse("");
        boolean isRelativeAadhaarVerified = userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid) != null;
        String castValue = userDetailsRepository.findCastByUuid(uuid);
        boolean isCastFormSubmitted = castValue != null && !castValue.trim().isEmpty();

        return new AadhaarAuthResponseDTO(
                /*auaResponse*/ null,
                uuid,
                husbandExists,
                relativeName,
                isRelativeAadhaarVerified,
                alreadyAadhaarVerified,
                isCastFormSubmitted
        );
    }
}
