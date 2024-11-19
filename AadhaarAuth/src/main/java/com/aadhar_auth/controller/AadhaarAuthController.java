package com.aadhar_auth.controller;

import com.aadhar_auth.Util.AESUtil;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;
import com.aadhar_auth.repository.UserDetailsRepository;
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.ParsingToJSON;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
        XmlMapper xmlMapper = new XmlMapper();
        SendOtpResponseDTO sendOtpResponse = xmlMapper.readValue(xmlResponse, SendOtpResponseDTO.class);
        return new ResponseEntity<>(sendOtpResponse,
                HttpStatus.OK);
    }

    @PostMapping("/aadhaar-verify")
    public ResponseEntity<String> verifyOtp(@Valid @RequestBody VerifyOtpRequest verifyOtpRequest) throws Exception {
        String xmlResponse = authRequestService.verifyOTPByKUA(verifyOtpRequest);
        return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
    }

    @GetMapping("/encrypt")
    public ResponseEntity<String> encrypt(@RequestParam String data){
        return new ResponseEntity<>(aesUtil.encrypt(data),HttpStatus.OK);
    }

    @GetMapping("/decrypt")
    public ResponseEntity<String> decrypt(@RequestParam String data){
        return new ResponseEntity<>(aesUtil.decrypt(data),HttpStatus.OK);
    }
}
