package com.aadhar_auth.controller;

import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.ParsingToJSON;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.fasterxml.jackson.databind.JsonNode;

import com.fasterxml.jackson.databind.node.ObjectNode;


import java.util.Iterator;
import java.util.Map;






@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class AadhaarAuthController {

    private final AuthRequestService authRequestService;
    private final ParsingToJSON parsingToJSON;

    @PostMapping("/aadhaar-auth")
    public ResponseEntity<SendOtpResponseDTO> sendOtp(@RequestParam String aadhaar,
                                                  @RequestParam String captcha,
                                                  @RequestParam String userAgent) throws Exception {

            String xmlResponse = authRequestService.sendOtpUsingAUAbyAadhaar(aadhaar, captcha, userAgent);

            // XmlMapper xmlMapper = new XmlMapper();
            // ObjectNode rootNode = (ObjectNode) xmlMapper.readTree(xmlResponse);

            // // Extract the xmlns:* attribute
            // String xmlnsValue = null;
            // Iterator<Map.Entry<String, JsonNode>> fields = rootNode.fields();
            // while (fields.hasNext()) {
            //     Map.Entry<String, JsonNode> entry = fields.next();
            //     if (entry.getKey().startsWith("xmlns:")) {
            //         xmlnsValue = entry.getValue().asText();
            //         break;
            //     }
            // }

            // // Convert XML to SendOtpResponseDTO
            // SendOtpResponseDTO sendOtpResponse = xmlMapper.treeToValue(rootNode, SendOtpResponseDTO.class);

            // // Set the extracted namespace value
            // sendOtpResponse.setXmlns(xmlnsValue);

            return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
    }

    @PostMapping("aadhaar-verify")
    public ResponseEntity<String> verifyOtp(@RequestParam String aadhaar, @RequestParam String otp, @RequestParam String xmlns) throws Exception {

        String xmlResponse = authRequestService.verifyOTPByKUA(aadhaar, otp,xmlns);

        return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
    }


}
