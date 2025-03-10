package com.aadhar_auth.controller;

import com.aadhar_auth.Util.AESUtil;
import com.aadhar_auth.Util.ErrorCodeUtil;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;
import com.aadhar_auth.repository.UserDetailsRepository;
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.ParsingToJSON;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

    @GetMapping
    public ResponseEntity<String> applicationStatus(){
        return  new ResponseEntity<>("application is running...", HttpStatus.OK);
    }

    @PostMapping("/aadhaar-auth")
    public ResponseEntity<SendOtpResponseDTO> sendOtp(@Valid @RequestBody SentOtpRequest SentOtpRequest) throws Exception {
        String xmlResponse = authRequestService.sendOtpUsingAUAbyAadhaar(SentOtpRequest);
        System.err.println("xml raw send response: "+xmlResponse);
        XmlMapper xmlMapper = new XmlMapper();
        SendOtpResponseDTO sendOtpResponse = xmlMapper.readValue(xmlResponse, SendOtpResponseDTO.class);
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
        String xmlResponse = authRequestService.verifyOTPByKUA(verifyOtpRequest);
        System.err.println("New XML raw verify Response: " + xmlResponse);
        String errorCode = extractErrorCode(xmlResponse);
        String errorRemark = ErrorCodeUtil.getErrorMessage(errorCode);

        if (errorCode != null && !errorCode.isEmpty()) {
            System.err.println("Authentication Failed: " + errorRemark);
            ObjectMapper objectMapper = new ObjectMapper();
            ObjectNode errorResponse = objectMapper.createObjectNode();
            errorResponse.put("status", "Failure");
            errorResponse.put("errorCode", errorCode);
            errorResponse.put("errorMessage", errorRemark);
            return new ResponseEntity<>(objectMapper.writeValueAsString(errorResponse), HttpStatus.BAD_REQUEST);
        }

        String jsonResponse = parsingToJSON.parseToJSON(xmlResponse);

        return new ResponseEntity<>(jsonResponse, HttpStatus.OK);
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
