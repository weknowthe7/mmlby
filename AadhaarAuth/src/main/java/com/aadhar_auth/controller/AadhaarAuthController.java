package com.aadhar_auth.controller;

import com.aadhar_auth.Util.AESUtil;
import com.aadhar_auth.Util.ErrorCodeUtil;
import com.aadhar_auth.model.AadhaarAuthResponseDTO;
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
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;

@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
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
    public ResponseEntity<SendOtpResponseDTO> sendOtp(@Valid @RequestBody SentOtpRequest SentOtpRequest) throws Exception {
        AadhaarAuthResponseDTO aadhaarAuthResponseDTO = authRequestService.sendOtpUsingAUAbyAadhaar(SentOtpRequest);
        System.err.println("xml raw send response: "+aadhaarAuthResponseDTO.getXmlResponse());
        XmlMapper xmlMapper = new XmlMapper();
        SendOtpResponseDTO sendOtpResponse = xmlMapper.readValue(aadhaarAuthResponseDTO.getXmlResponse(), SendOtpResponseDTO.class);
        sendOtpResponse.setUuid(aadhaarAuthResponseDTO.getUuid());
        return new ResponseEntity<>(sendOtpResponse,
                HttpStatus.OK);
    }



//    @PostMapping("/aadhaar-verify")
//    public ResponseEntity<String> verifyOtp(@Valid @RequestBody VerifyOtpRequest verifyOtpRequest) throws Exception {
//        String xmlResponse = authRequestService.verifyOTPByKUA(verifyOtpRequest);
//        System.err.println("xml raw verify Response: "+xmlResponse);
//        return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
//    }


   @PostMapping("/aadhaar-verify")
    public ResponseEntity<String> verifyOtp(@Valid @RequestBody VerifyOtpRequest verifyOtpRequest) throws Exception {
    // 1. OTP Verification
    String xmlResponse = authRequestService.verifyOTPByKUA(verifyOtpRequest);
    System.err.println("OTP Verification XML Response: " + xmlResponse);

    // 2. Check for error
    String errorCode = extractErrorCode(xmlResponse);
    String errorRemark = ErrorCodeUtil.getErrorMessage(errorCode);

    if (!errorCode.isBlank()) {
        ObjectMapper objectMapper = new ObjectMapper();
        ObjectNode errorResponse = objectMapper.createObjectNode();
        errorResponse.put("errorCode", errorCode);
//        errorResponse.put("errorMessage", errorRemark);
        errorResponse.put("errorMessage", "OTP verification failed: Invalid OTP or expired.");
        errorResponse.put("status", "Failure");
        return new ResponseEntity<>(objectMapper.writeValueAsString(errorResponse), HttpStatus.BAD_REQUEST);
    }

    // 3. Extract UID (reference number) from <UidData uid="...">
       String referenceUid = authRequestService.extractUidFromXml(xmlResponse); //  CORRECT


    if (referenceUid == null || referenceUid.isEmpty()) {
        return ResponseEntity.badRequest().body("Reference UID not found in response.");
    }

    // 4. Store using STRUID
    String storedRefNumber = authRequestService.storeReferenceNumber(referenceUid);
    if (storedRefNumber == null) {
        return ResponseEntity.internalServerError().body("Failed to store UID using STRUID");
    }



       logger.debug("Received KUA Response: {}", storedRefNumber);

       System.out.println("kuaXMLResponse : " + storedRefNumber);


    // 5. Get actual Aadhaar using GETUID
    String aadhaarNumber = authRequestService.getAadhaarFromReference(storedRefNumber);
    if (aadhaarNumber == null) {
        return ResponseEntity.internalServerError().body("Failed to get Aadhaar using GETUID");
    }

    // 6. Persist verification related properties
    authRequestService.persistVerificationRelatedProperties(verifyOtpRequest.getUuid(), verifyOtpRequest.getIsDependent(), storedRefNumber);

    // 6. Find is Husband exists
    Boolean husbandExists = authRequestService.findIfHusbandExists(verifyOtpRequest.getUuid());

    // 7. Return Aadhaar number
    ObjectMapper objectMapper = new ObjectMapper();
    ObjectNode success = objectMapper.createObjectNode();
    success.put("aadhaar", aadhaarNumber);
    success.put("status", "Success");
    success.put("uuid",verifyOtpRequest.getUuid());
    success.put("doesHusbandExist",husbandExists);
    return ResponseEntity.ok(objectMapper.writeValueAsString(success));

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


}
