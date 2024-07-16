package com.aadhar_auth.controller;

import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.ParsingToJSON;
import com.aadhar_auth.service.response.KuaRes;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import com.aadhar_auth.service.response.UidDataResponseDTO;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class AadhaarAuthController {

    private final AuthRequestService authRequestService;
    private final ParsingToJSON parsingToJSON;

    @PostMapping("/aadhaar-auth")
    public ResponseEntity<SendOtpResponseDTO> sendOtp(@RequestParam String aadhaar) throws Exception {

        String xmlResponse = authRequestService.sendOtpUsingAUAbyAadhaar(aadhaar);

        XmlMapper xmlMapper = new XmlMapper();
        SendOtpResponseDTO sendOtpResponse = xmlMapper.readValue(xmlResponse, SendOtpResponseDTO.class);

        return new ResponseEntity<>(sendOtpResponse,
                HttpStatus.OK);
    }

    @PostMapping("aadhaar-verify")
    public ResponseEntity<String> verifyOtp(@RequestParam String aadhaar, @RequestParam String otp) throws Exception {

//        String xmlResponse = authRequestService.verifyOTPByKUA(aadhaar, otp);

//        XmlMapper xmlMapper = new XmlMapper();
//        KuaRes verifyOtpResponse = xmlMapper.readValue(xmlResponse, KuaRes.class);

//        return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
        return new ResponseEntity<>(authRequestService.verifyOTPByKUA(aadhaar, otp), HttpStatus.OK);
    }


}
