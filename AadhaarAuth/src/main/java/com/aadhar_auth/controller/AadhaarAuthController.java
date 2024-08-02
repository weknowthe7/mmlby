package com.aadhar_auth.controller;

import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.ParsingToJSON;
import com.aadhar_auth.service.response.ApiResponse;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class AadhaarAuthController {

    private final AuthRequestService authRequestService;
    private final ParsingToJSON parsingToJSON;

    // To manage Server load Balancer
    @GetMapping("/")
    public ResponseEntity<ApiResponse> rootEndpoint() {

        String message = "Server is running -- " + LocalDateTime.now();
        ApiResponse response = new ApiResponse();
        response.setMessage(message);
        response.setStatus(HttpStatus.OK);
        response.setSuccess(true);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(response);
    }

    @PostMapping("/aadhaar-auth")
    public ResponseEntity<SendOtpResponseDTO> sendOtp(@RequestParam String aadhaar,
                                                      @RequestParam String captcha,
                                                      @RequestParam String userAgent) throws Exception {

        String xmlResponse = authRequestService.sendOtpUsingAUAbyAadhaar(aadhaar,captcha,userAgent);

        XmlMapper xmlMapper = new XmlMapper();
        SendOtpResponseDTO sendOtpResponse = xmlMapper.readValue(xmlResponse, SendOtpResponseDTO.class);

        return new ResponseEntity<>(sendOtpResponse,
                HttpStatus.OK);
    }

    @PostMapping("/aadhaar-verify")
    public ResponseEntity<String> verifyOtp(@RequestParam String aadhaar, @RequestParam String otp) throws Exception {

        String xmlResponse = authRequestService.verifyOTPByKUA(aadhaar, otp);

        return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
    }


}
