package com.aadhar_auth.controller;
import com.aadhar_auth.service.response.ApiResponse; 
import com.aadhar_auth.exceptions.ResourceNotFound;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import org.springframework.http.MediaType;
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
import org.w3c.dom.Document;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import org.xml.sax.InputSource;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;

@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class AadhaarAuthController {

    private final AuthRequestService authRequestService;
    private final ParsingToJSON parsingToJSON;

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
    public ResponseEntity<?> sendOtp(@RequestParam String aadhaar,
                                     @RequestParam String captcha,
                                     @RequestParam String userAgent) {
        try {
            String xmlResponse = authRequestService.sendOtpUsingAUAbyAadhaar(aadhaar, captcha, userAgent);

            // Extract the xmlns:ns2 attribute
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document document = builder.parse(new InputSource(new StringReader(xmlResponse)));

            String xmlnsValue = document.getDocumentElement().getAttribute("xmlns:ns2");

            // Convert XML to SendOtpResponseDTO
            XmlMapper xmlMapper = new XmlMapper();
            SendOtpResponseDTO sendOtpResponse = xmlMapper.readValue(xmlResponse, SendOtpResponseDTO.class);

            // Set the extracted namespace value
            sendOtpResponse.setXmlns(xmlnsValue);

            return new ResponseEntity<>(sendOtpResponse, HttpStatus.OK);
        } catch (ResourceNotFound ex) {
            ApiResponse response = new ApiResponse();
            response.setMessage(ex.getMessage());
            response.setStatus(HttpStatus.NOT_FOUND);
            response.setSuccess(false);

            return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
        } catch (Exception ex) {
            ApiResponse response = new ApiResponse();
            response.setMessage("An error occurred while processing the request.");
            response.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
            response.setSuccess(false);

            return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping("/aadhaar-verify")
    public ResponseEntity<?> verifyOtp(@RequestParam String aadhaar,
                                       @RequestParam String otp,
                                       @RequestParam String xmlns) {
        try {
            String xmlResponse = authRequestService.verifyOTPByKUA(aadhaar, otp, xmlns);
            return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
        } catch (ResourceNotFound ex) {
            ApiResponse response = new ApiResponse();
            response.setMessage(ex.getMessage());
            response.setStatus(HttpStatus.NOT_FOUND);
            response.setSuccess(false);

            return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
        } catch (Exception ex) {
            ApiResponse response = new ApiResponse();
            response.setMessage("An error occurred while processing the request.");
            response.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
            response.setSuccess(false);

            return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}

