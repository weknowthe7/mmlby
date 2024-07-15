package com.aadhar_auth.controller;

import com.aadhar_auth.service.AuthRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AadhaarAuthController {

    private final AuthRequestService authRequestService;

    @PostMapping("/aadhaar-auth")
    public ResponseEntity<String> sendOtp(@RequestParam String aadhaar) throws Exception {
        return new ResponseEntity<>(authRequestService.sendOtpUsingAUAbyAadhaar(aadhaar),
                HttpStatus.OK);
    }

    @PostMapping("aadhaar-verify")
    public ResponseEntity<String> verifyOtp(@RequestParam String aadhaar, @RequestParam String otp) throws Exception {
        return new ResponseEntity<>(authRequestService.verifyOTPByKUA(aadhaar, otp),HttpStatus.OK);
    }


}
