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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AuthRequestServiceImpl implements AuthRequestService {

    private static final Logger log = LoggerFactory.getLogger(AuthRequestServiceImpl.class);

    // precompiled to avoid per-call regex compilation
    private static final Pattern AADHAAR_RE = Pattern.compile("^[2-9]{1}[0-9]{11}$");
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;
    private final AESUtil aesUtil;
    private final UserDetailsMapper userDetailsMapper;
    private final UserDetailsRepository userDetailsRepository;
    private final HttpServletRequest httpServletRequest;
    private final AsyncHttpXmlService asyncHttpXmlService;
    private final WebClient webClient;

//    @Qualifier("restTemplateTwo")
//    private final RestTemplate restTemplate;

    @Value("${aua.sendOtpUrl}")
    private String auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private String kuaURlForOtpVerification;

    // ==================== Public API ====================

    @Override
    @Transactional
    public AadhaarAuthResponseDTO sendOtpUsingAUAbyAadhaar(SentOtpRequest req) throws Exception {
        // 1) Decrypt
        final String aadhaar = aesUtil.decrypt(req.getAadhaar());
        final String captcha = aesUtil.decrypt(req.getCaptcha());

        // 2) Validate
        validateAadhaarOrThrow(aadhaar);
        if (isDependent(req)) {
            validateDependentOrThrow(req, aadhaar);
        } else {
            final String verifiedUuid = applicantVerifiedUuidIfAny(aadhaar);
            if (verifiedUuid != null) {
                // already verified ≤ 1 year — early return
                return buildSendOtpResponse(verifiedUuid, true);
            }
        }
        validateCaptchaOrThrow(captcha);

        // 3) Persist request (single write)
        persistUserDetails(req);

        // 4) Build txn + request body
        final String txnNo = isDependent(req) ? req.getUuid() : newTxnNo();
        final String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(aadhaar, txnNo);
        log.info("sendOtp txn={} for Aadhaar {}", txnNo, maskAadhaar(aadhaar));

        // 5) Fire the async AUA call (non-blocking)
        startAuaOtpAsync(txnNo, aadhaar, requestBody);

        // 6) Update references synchronously (small writes)
        final String uuid = updateReferencesAfterSendOtp(req, txnNo, aadhaar);

        // 7) Respond quickly; detailed AUA outcome tracked async
        return buildSendOtpResponse(uuid, false);
    }

    @Override
    public String verifyOTPByKUA(VerifyOtpRequest req) throws Exception {
        final String aadhaar = aesUtil.decrypt(req.getAadhaar());
        validateAadhaarOrThrow(aadhaar);
        if (isDependent(req)) validateDependentUuidExistsOrThrow(req.getUuid());

        final String body = generateTokenForVerifyOTP
                .generateTknReqBodyForOtpVerification(aadhaar, req.getOtp(), req.getUuid());

        try {
            return webClient.post()
                    .uri(kuaURlForOtpVerification)
                    .contentType(MediaType.APPLICATION_XML)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(12))
                    .retryWhen(Retry.backoff(2, Duration.ofMillis(500))
                            .filter(ex -> ex instanceof java.util.concurrent.TimeoutException
                                    || ex instanceof io.netty.handler.timeout.TimeoutException
                                    || ex instanceof WebClientRequestException))
                    .block(); // ok to block here if your controller is MVC; still benefits from non-blocking I/O
        } catch (Exception ex) {
            log.error("KUA verify failed for {}", maskAadhaar(aadhaar), ex);
            throw new ResourceNotFoundException("Verification failed. Please try again.");
        }
    }

    @Override
    public String storeReferenceNumber(String uid) {
        final String url = "https://kua25.maharashtra.gov.in/kua25/KUA/rest/reqDataVault?id=" + uid + "&operation=STRUID";
        try {
            return webClient.get()
                    .uri(url)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(10))
                    .retryWhen(Retry.backoff(3, Duration.ofMillis(500))
                            .filter(ex -> ex instanceof TimeoutException || ex instanceof WebClientRequestException)
                            .doBeforeRetry(signal ->
                                    log.warn("[KUA][STRUID] Retrying for uid={} attempt={}", maskAadhaar(uid), signal.totalRetries() + 1)))
                    .mapNotNull(body -> {
                        log.debug("[KUA][STRUID] Response body: {}", body);
                        return body != null
                                ? body.replaceAll(".*ret=\"([a-zA-Z0-9#\\-_]+)\".*", "$1")
                                : null;
                    })
                    .doOnError(err -> log.error("[KUA][STRUID] failed for uid={}", maskAadhaar(uid), err))
                    .block();
        } catch (Exception e) {
            log.error("storeReferenceNumber failed for uid={}", maskAadhaar(uid), e);
            return null;
        }
    }

    @Override
    public String getAadhaarFromReference(String referenceNumber) {
        final String url = "https://kua25.maharashtra.gov.in/kua25/KUA/rest/reqDataVault?id=" + referenceNumber + "&operation=GETUID";
        try {
            return webClient.get()
                    .uri(url)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(10))
                    .retryWhen(Retry.backoff(3, Duration.ofMillis(500))
                            .filter(ex -> ex instanceof TimeoutException || ex instanceof WebClientRequestException)
                            .doBeforeRetry(signal ->
                                    log.warn("[KUA][GETUID] Retrying for ref={} attempt={}", referenceNumber, signal.totalRetries() + 1)))
                    .mapNotNull(body -> {
                        log.debug("[KUA][GETUID] Response body: {}", body);
                        return body != null
                                ? body.replaceAll(".*ret=\"(\\d{12})\".*", "$1")
                                : null;
                    })
                    .doOnError(err -> log.error("[KUA][GETUID] failed for ref={}", referenceNumber, err))
                    .block();
        } catch (Exception e) {
            log.error("getAadhaarFromReference failed ref={}", referenceNumber, e);
            return null;
        }
    }

    // ==================== Interface helpers ====================

    @Override
    public String extractUidFromXml(String xml) {
        try {
            return (xml == null) ? null : xml.replaceAll(".*<UidData uid=\"(\\d+)\".*", "$1");
        } catch (Exception e) {
            log.error("extractUidFromXml failed", e);
            return null;
        }
    }

    @Override
    @Transactional
    public void persistVerificationRelatedProperties(String uuid, boolean isDependent, AadhaarUserInfoDTO dto) {
        final Timestamp verifiedAt = new Timestamp(System.currentTimeMillis());
        if (isDependent) {
            userDetailsRepository.setRelativeAadhaarUserInfo(
                    uuid, dto.getName(), dto.getDob(), dto.getGender(),
                    dto.getDistrict(), dto.getPincode(), dto.getAddress(),
                    dto.getReferenceNumber(), verifiedAt
            );
        } else {
            userDetailsRepository.setAadhaarUserInfo(
                    uuid, dto.getName(), dto.getDob(), dto.getGender(),
                    dto.getDistrict(), dto.getPincode(), dto.getAddress(),
                    dto.getCo(), dto.getReferenceNumber(), verifiedAt
            );
        }
    }

    @Override
    public VerifyOtpResponseDTO findDetailsForVerifyOtpResponse(String uuid) {
        final Boolean husbandExists = userDetailsRepository.doesHusbandExist(uuid);
        final String relativeName = userDetailsRepository.findRelativeNameByUuid(uuid);
        final boolean isRelativeAadhaarVerified = userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid) != null;
        final String castValue = userDetailsRepository.findCastByUuid(uuid);
        final boolean isCastFormSubmitted = castValue != null && !castValue.trim().isEmpty();
        return new VerifyOtpResponseDTO(husbandExists, relativeName, isRelativeAadhaarVerified, isCastFormSubmitted);
    }

    // ==================== Private helpers ====================

    // ---- validation (read-only) ----

    private static boolean isDependent(VerifyOtpRequest req) {
        return Boolean.TRUE.equals(req.getIsDependent());
    }

    private void validateAadhaarOrThrow(String aadhaar) {
        if (aadhaar == null || !AADHAAR_RE.matcher(aadhaar).matches()) {
            throw new ResourceNotFoundException("Invalid Aadhaar Number.");
        }
    }

    private static boolean isDependent(SentOtpRequest req) {
        return Boolean.TRUE.equals(req.getIsDependent());
    }

    @Transactional(readOnly = true)
    protected void validateDependentOrThrow(SentOtpRequest req, String decryptedAadhaar) {
        validateDependentUuidExistsOrThrow(req.getUuid());
        final String applicantAadhaar = userDetailsRepository.findApplicantAadhaarByUuid(req.getUuid());
        if (applicantAadhaar != null && applicantAadhaar.equals(decryptedAadhaar)) {
            throw new ResourceAlreadyExists("Relative Aadhaar number cannot be the same as applicant Aadhaar number.");
        }
    }

    /**
     * For applicants: returns UUID if already verified within last year; otherwise null.
     */
    @Transactional(readOnly = true)
    protected String applicantVerifiedUuidIfAny(String aadhaar) {
        final Long aadhaarCount = userDetailsRepository.countByAadhaarNo(aadhaar);
        if (aadhaarCount == 0) {
            throw new ResourceNotFoundException("हा आधार क्रमांक मुख्यमंत्री माझी लाडकी बहिण योजनेच्या यादीत नाही.");
        }
        final Long count = userDetailsRepository.isVerifiedWithinLastYear(aadhaar);
        if (count != null && count > 0) {
            return userDetailsRepository.findUuidByAadhaarNumber(aadhaar);
        }
        return null;
    }

    // ---- db / mapping ----

    // ---- response builder ----
    private @NotNull AadhaarAuthResponseDTO buildSendOtpResponse(String uuid, boolean alreadyAadhaarVerified) {
        boolean husbandExists = Boolean.TRUE.equals(userDetailsRepository.doesHusbandExist(uuid));
        String relativeName = Optional.ofNullable(userDetailsRepository.findRelativeNameByUuid(uuid)).orElse("");
        boolean isRelativeAadhaarVerified = userDetailsRepository.findRelativeAadhaarVerifiedAt(uuid) != null;
        String castValue = userDetailsRepository.findCastByUuid(uuid);
        boolean isCastFormSubmitted = castValue != null && !castValue.trim().isEmpty();

        return new AadhaarAuthResponseDTO(
                /* auaResponse */ null,
                uuid,
                husbandExists,
                relativeName,
                isRelativeAadhaarVerified,
                alreadyAadhaarVerified,
                isCastFormSubmitted
        );
    }

    @Transactional(readOnly = true)
    protected void validateCaptchaOrThrow(String captcha) {
        final Long countByCaptcha = userDetailsRepository.countByCaptcha(captcha);
        if (countByCaptcha == 0) {
            throw new ResourceAlreadyExists("Invalid Captcha " + captcha);
        }
    }

    // ---- async HTTP kickoff ----

    @Transactional
    protected void persistUserDetails(SentOtpRequest req) {
        final UserDetails userDetails = userDetailsMapper.toEntity(req);
        userDetails.setIpAddress(clientIp(httpServletRequest));
        userDetailsRepository.save(userDetails);
    }

    // ---- small utils ----

    private String newTxnNo() {
        final String ts = LocalDateTime.now().format(TS_FMT);
        return "OTP-Alpha-" + UUID.randomUUID() + "-" + ts;
    }

    private static String maskAadhaar(String a) {
        if (a == null || a.length() < 4) return "****";
        return "XXXX-XXXX-" + a.substring(a.length() - 4);
    }

    private void startAuaOtpAsync(String txnNo, String aadhaar, String requestBody) {
        final Mono<String> call = asyncHttpXmlService
                .postXml(auaURlForSendingOtp, requestBody, "AUA SEND OTP")
                .doOnSubscribe(s -> log.info("[AUA][OTP] dispatching txn={} aadhaar={}", txnNo, maskAadhaar(aadhaar)))
                .doOnSuccess(resp -> {
                    log.info("[AUA][OTP] dispatched txn={} aadhaar={}", txnNo, maskAadhaar(aadhaar));
                    // userDetailsRepository.markOtpDispatched(txnNo);
                })
                .doOnError(err -> {
                    log.warn("[AUA][OTP] failed txn={} reason={}", txnNo, err.toString());
                    // userDetailsRepository.markOtpDispatchFailed(txnNo);
                });

        // IMPORTANT: provide success + error consumers to avoid onErrorDropped
        call.subscribe(
                r -> { /* no-op */ },
                e -> log.warn("[AUA][OTP] subscriber caught error txn={} reason={}", txnNo, e.toString())
        );
    }

    /**
     * Link txn/uuid to aadhaar depending on applicant/dependent.
     * Returns uuid that the client should continue with.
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

    @Transactional(readOnly = true)
    protected void validateDependentUuidExistsOrThrow(String uuid) {
        if (uuid == null || uuid.isBlank()) {
            throw new ResourceNotFoundException("UUID is required.");
        }
        final Long uuidCount = userDetailsRepository.countByUuid(uuid);
        if (uuidCount == 0) {
            throw new ResourceNotFoundException("Aadhaar with UUID " + uuid + " not registered.");
        }
    }

    private String clientIp(HttpServletRequest request) {
        final String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) return xf.split(",")[0].trim();
        final String xr = request.getHeader("X-Real-IP");
        return (xr != null && !xr.isBlank()) ? xr : request.getRemoteAddr();
    }

}
