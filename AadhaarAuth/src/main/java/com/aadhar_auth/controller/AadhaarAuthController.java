package com.aadhar_auth.controller;

import com.aadhar_auth.Util.AESUtil;
import com.aadhar_auth.Util.ErrorCodeUtil;
import com.aadhar_auth.model.AadhaarAuthResponseDTO;
import com.aadhar_auth.model.AadhaarUserInfoDTO;
import com.aadhar_auth.model.VerifyOtpResponseDTO;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;
import com.aadhar_auth.repository.UserDetailsRepository;
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.ParsingToJSON;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import com.aadhar_auth.service.serviceimpl.AuthRequestServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.util.concurrent.TimeUnit;

@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Slf4j
public class AadhaarAuthController {

    private final AuthRequestService authRequestService;
    private final ParsingToJSON parsingToJSON;
    private final AESUtil aesUtil;
    private final UserDetailsRepository userDetailsRepository;

    private static final Logger logger = LoggerFactory.getLogger(AuthRequestServiceImpl.class);

    @GetMapping
    public ResponseEntity<String> applicationStatus(){
        return  new ResponseEntity<>("application is running...", HttpStatus.OK);
    }


    @PostMapping("/aadhaar-auth")
    public DeferredResult<ResponseEntity<SendOtpResponseDTO>> sendOtp(
            @Valid @RequestBody SentOtpRequest sentOtpRequest,
            HttpServletRequest servletRequest) throws Exception {

        // Timeout after 15 seconds
        DeferredResult<ResponseEntity<SendOtpResponseDTO>> output = new DeferredResult<>(30000L);

        // Capture servlet-bound data before async execution
        String clientIp = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");

        log.info("[SEND OTP] Async request received from IP={}, UA={}", clientIp, userAgent);

        //  Pass IP + UA to service (avoid servlet in async)
        authRequestService.sendOtpUsingAUAbyAadhaar(sentOtpRequest, clientIp, userAgent)
                .orTimeout(10, TimeUnit.SECONDS)
                .thenAccept(aadhaarAuthResponseDTO -> {
                    SendOtpResponseDTO sendOtpResponse = new SendOtpResponseDTO();

                    if (aadhaarAuthResponseDTO.isAlreadyVerified()) {
                        sendOtpResponse.setDoesHusbandExist(aadhaarAuthResponseDTO.getHusband());
                        sendOtpResponse.setRelativeName(aadhaarAuthResponseDTO.getRelativeName());
                        sendOtpResponse.setIsRelativeAadhaarVerified(aadhaarAuthResponseDTO.getIsRelativeAadhaarVerified());
                        sendOtpResponse.setUuid(aadhaarAuthResponseDTO.getUuid());
                        sendOtpResponse.setIsCastFormSubmitted(aadhaarAuthResponseDTO.getIsCastFormSubmitted());
                    } else {
                        log.info("xml raw send response: {}", aadhaarAuthResponseDTO.getXmlResponse());
                        sendOtpResponse.setUuid(aadhaarAuthResponseDTO.getUuid());
                        sendOtpResponse.setOtpRet("y");
                    }

                    output.setResult(ResponseEntity.ok(sendOtpResponse));
                })
                .exceptionally(ex -> {
                    String msg = ex.getMessage();
                    log.error("[ASYNC SEND OTP] Failed: {}", msg, ex);
                    SendOtpResponseDTO dto = new SendOtpResponseDTO();
                    dto.setResponseMsg("Failed: " + msg);
                    output.setErrorResult(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(dto));
                    return null;
                });

        return output;
    }


 /*   @PostMapping("/aadhaar-auth")
    public ResponseEntity<SendOtpResponseDTO> sendOtp(@Valid @RequestBody SentOtpRequest SentOtpRequest) throws Exception {
        AadhaarAuthResponseDTO aadhaarAuthResponseDTO = authRequestService.sendOtpUsingAUAbyAadhaar(SentOtpRequest);
        SendOtpResponseDTO sendOtpResponse;
        if (aadhaarAuthResponseDTO.isAlreadyVerified()) {
            sendOtpResponse = new SendOtpResponseDTO();
            sendOtpResponse.setDoesHusbandExist(aadhaarAuthResponseDTO.getHusband());
            sendOtpResponse.setRelativeName(aadhaarAuthResponseDTO.getRelativeName());
            sendOtpResponse.setIsRelativeAadhaarVerified(aadhaarAuthResponseDTO.getIsRelativeAadhaarVerified());//isRelativeAadhaarVerified;
            sendOtpResponse.setUuid(aadhaarAuthResponseDTO.getUuid());
            sendOtpResponse.setIsCastFormSubmitted(aadhaarAuthResponseDTO.getIsCastFormSubmitted());
        } else {
            System.err.println("xml raw send response: " + aadhaarAuthResponseDTO.getXmlResponse());
            sendOtpResponse = new SendOtpResponseDTO();
//            sendOtpResponse = xmlMapper.readValue(aadhaarAuthResponseDTO.getXmlResponse(), SendOtpResponseDTO.class);
            sendOtpResponse.setUuid(aadhaarAuthResponseDTO.getUuid());
            sendOtpResponse.setOtpRet("y");
        }
        return new ResponseEntity<>(sendOtpResponse, HttpStatus.OK);
    }*/



//    @PostMapping("/aadhaar-verify")
//    public ResponseEntity<String> verifyOtp(@Valid @RequestBody VerifyOtpRequest verifyOtpRequest) throws Exception {
//        String xmlResponse = authRequestService.verifyOTPByKUA(verifyOtpRequest);
//        System.err.println("xml raw verify Response: "+xmlResponse);
//        return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
//    }


    @PostMapping("/aadhaar-verify")
    public DeferredResult<ResponseEntity<String>> verifyOtp(@Valid @RequestBody VerifyOtpRequest verifyOtpRequest) throws Exception {

        DeferredResult<ResponseEntity<String>> output = new DeferredResult<>(15000L);

        authRequestService.verifyOTPByKUA(verifyOtpRequest)
                .thenAccept(xmlResponse -> {

                    System.err.println("OTP Verification XML Response: " + xmlResponse);

                    String errorCode = extractErrorCode(xmlResponse);
                    String errorRemark = ErrorCodeUtil.getErrorMessage(errorCode);

                    if (!errorCode.isBlank()) {
                        ObjectMapper objectMapper = new ObjectMapper();
                        ObjectNode errorResponse = objectMapper.createObjectNode();
                        errorResponse.put("errorCode", errorCode);
                        errorResponse.put("errorMessage", "OTP verification failed: Invalid OTP or expired.");
                        errorResponse.put("status", "Failure");

                        output.setResult(ResponseEntity
                                .badRequest()
                                .body(errorResponse.toString()));
                        return;
                    }

                    String referenceUid = authRequestService.extractUidFromXml(xmlResponse);
                    if (referenceUid == null || referenceUid.isEmpty()) {
                        output.setResult(ResponseEntity.badRequest().body("Reference UID not found in response."));
                        return;
                    }

                    String decryptedAadhaarNumber = aesUtil.decrypt(verifyOtpRequest.getAadhaar());
                    String storedRefNumber = authRequestService.storeReferenceNumber(decryptedAadhaarNumber);
                    if (storedRefNumber == null) {
                        output.setResult(ResponseEntity.internalServerError().body("Failed to store UID using STRUID"));
                        return;
                    }

                    String aadhaarNumber = authRequestService.getAadhaarFromReference(storedRefNumber);
                    if (aadhaarNumber == null) {
                        output.setResult(ResponseEntity.internalServerError().body("Failed to get Aadhaar using GETUID"));
                        return;
                    }

                    AadhaarUserInfoDTO aadhaarUserInfoDTO = null;
                    try {
                        aadhaarUserInfoDTO = extractAadhaarUserInfo(
                                xmlResponse,
                                verifyOtpRequest.getIsDependent(),
                                storedRefNumber
                        );
                    } catch (ParserConfigurationException e) {
                        throw new RuntimeException(e);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    } catch (SAXException e) {
                        throw new RuntimeException(e);
                    }

                    authRequestService.persistVerificationRelatedProperties(
                            verifyOtpRequest.getUuid(),
                            verifyOtpRequest.getIsDependent(),
                            aadhaarUserInfoDTO
                    );

                    VerifyOtpResponseDTO verifyOtpResponseDTO =
                            authRequestService.findDetailsForVerifyOtpResponse(verifyOtpRequest.getUuid());

                    ObjectMapper objectMapper = new ObjectMapper();
                    ObjectNode success = objectMapper.createObjectNode();
                    success.put("aadhaar", aadhaarNumber);
                    success.put("status", "Success");
                    success.put("uuid", verifyOtpRequest.getUuid());
                    success.put("doesHusbandExist", verifyOtpResponseDTO.getHusband());
                    success.put("relativeName", verifyOtpResponseDTO.getRelativeName());
                    success.put("isRelativeAadhaarVerified", verifyOtpResponseDTO.getIsRelativeAadhaarVerified());
                    success.put("isCastFormSubmitted", verifyOtpResponseDTO.getIsCastFormSubmitted());

                    output.setResult(ResponseEntity.ok(success.toString()));
                })
                .exceptionally(ex -> {
                    output.setErrorResult(
                            ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                    .body("Failed: " + ex.getMessage())
                    );
                    return null;
                });

        return output;
    }


    @GetMapping("/encrypt")
    public ResponseEntity<String> encrypt(@RequestParam String data){
        return new ResponseEntity<>(aesUtil.encrypt(data),HttpStatus.OK);
    }



    @GetMapping("/decrypt")
    public ResponseEntity<String> decrypt(@RequestParam String data){
        return new ResponseEntity<>(aesUtil.decrypt(data),HttpStatus.OK);
    }

    private String extractErrorCode(String xmlResponse) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            InputSource is = new InputSource(new StringReader(xmlResponse));
            Document document = builder.parse(is);
            Element rootElement = document.getDocumentElement();
            return rootElement.getAttribute("err");
        } catch (Exception e) {
            e.printStackTrace();
        }
        return "999";
    }

    private static AadhaarUserInfoDTO extractAadhaarUserInfo(String xmlResponse, boolean isDependent, String referenceNumber) throws ParserConfigurationException, IOException, SAXException {

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(new InputSource(new StringReader(xmlResponse)));
        Element root = doc.getDocumentElement(); // This will be <KuaRes>
        NodeList uidDataList = root.getElementsByTagNameNS(null, "UidData");
        AadhaarUserInfoDTO aadhaarUserInfoDTO = new AadhaarUserInfoDTO();
        aadhaarUserInfoDTO.setReferenceNumber(referenceNumber);
        if (uidDataList.getLength() > 0) {
            Element uidDataElement = (Element) uidDataList.item(0);

            // Get the Poi element within UidData
            NodeList poiList = uidDataElement.getElementsByTagNameNS(null, "Poi");

            if (poiList.getLength() > 0) {
                Element poiElement = (Element) poiList.item(0);
                String name = poiElement.getAttribute("name");
                String dob = poiElement.getAttribute("dob");
                String gender = poiElement.getAttribute("gender");
                logger.info("name: {}", name);
                logger.info("dob: {}", dob);
                logger.info("gender: {}", gender);
                aadhaarUserInfoDTO.setName(name);
                aadhaarUserInfoDTO.setDob(dob);
                aadhaarUserInfoDTO.setGender(gender);
            }

            // Get the Poa element within UidData
            NodeList poaList = uidDataElement.getElementsByTagNameNS(null, "Poa");

            if (poaList.getLength() > 0) {
                Element poaElement = (Element) poaList.item(0);
                String pc = poaElement.getAttribute("pc");
                String house = poaElement.getAttribute("house");
                String street = poaElement.getAttribute("street");
                String vtc = poaElement.getAttribute("vtc");
                String dist = poaElement.getAttribute("dist");
                String state = poaElement.getAttribute("state");
                // Concatenate only non-empty fields with ", "
                String address = String.join(", ",
                        java.util.stream.Stream.of(house, street, vtc, dist, state)
                                .filter(s -> s != null && !s.trim().isEmpty())
                                .toArray(String[]::new)
                );
                logger.info("pc: {}", pc);
                logger.info("house: {}", house);
                logger.info("street: {}", street);
                logger.info("vtc: {}", vtc);
                logger.info("dist: {}", dist);
                logger.info("state: {}", state);
                logger.info("address: {}", address);
                aadhaarUserInfoDTO.setDistrict(dist);                
                aadhaarUserInfoDTO.setPincode(pc);
                aadhaarUserInfoDTO.setAddress(address);
                if (!isDependent) {
                    String co = poaElement.getAttribute("co");
                    logger.info("co: {}", co);
                    aadhaarUserInfoDTO.setCo(co);
                }
            }
        }
        return aadhaarUserInfoDTO;
    }
}
