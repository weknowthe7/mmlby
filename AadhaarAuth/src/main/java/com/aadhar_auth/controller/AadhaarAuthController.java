package com.aadhar_auth.controller;

import com.aadhar_auth.exceptions.ResourceNotFound;
import com.aadhar_auth.exceptions.TooManyRequestsException;
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.ParsingToJSON;
import com.aadhar_auth.service.response.ApiResponse;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.time.LocalDateTime;

@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Slf4j
public class AadhaarAuthController {

    private final AuthRequestService authRequestService;
    private final ParsingToJSON parsingToJSON;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private RateLimiter globalRateLimiter;

    @GetMapping("/welcome")
    public String get(){
        // Use the rate limiter to check if the request is permitted
        if (globalRateLimiter.acquirePermission()) {
            return "welcome home";
        } else {
            throw new TooManyRequestsException("Too many requests. Please try again later");
        }
    }

    // To manage Server load Balancer
    @GetMapping("/")
    public ResponseEntity<ApiResponse> rootEndpoint() {

        String message = "Server is running -- " + LocalDateTime.now();
        ApiResponse response = new ApiResponse();
        response.setMessage(message);
        response.setStatus(1);
        response.setSuccess(true);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(response);
    }

    @PostMapping("/aadhaar-auth")
    public ResponseEntity<?> sendOtp(@RequestParam String aadhaar,
                                     @RequestParam String captcha,
                                     @RequestParam String userAgent) {
        log.info("Entered in sendOtp() with aadhaar: {}, captcha: {}, userAgent: {}", aadhaar, captcha, userAgent);

        // Rate Limiter check
        if (!globalRateLimiter.acquirePermission()) {
            throw new TooManyRequestsException("Too many requests. Please try again later.");
        }

        try {
            String jsonResponse = authRequestService.sendOtpUsingAUAbyAadhaar(aadhaar, captcha, userAgent);

            JsonNode jsonNode = objectMapper.readTree(jsonResponse);
            int status = jsonNode.get("status").asInt();

            if (status == 0) {
                ApiResponse response = new ApiResponse();
                response.setData(null);
                response.setStatus(0);
                response.setMessage(jsonNode.get("message").asText());
                return new ResponseEntity<>(response, HttpStatus.OK);
            }

            String data = jsonNode.get("data").asText();

            // Convert XML to SendOtpResponseDTO
            XmlMapper xmlMapper = new XmlMapper();
            SendOtpResponseDTO sendOtpResponse = xmlMapper.readValue(data, SendOtpResponseDTO.class);
            sendOtpResponse.setTranNo(jsonNode.get("tranNo").asText());

            // Extract the xmlns:ns2 attribute
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document document = builder.parse(new InputSource(new StringReader(data)));
            String xmlnsValue = document.getDocumentElement().getAttribute("xmlns:ns2");
            sendOtpResponse.setXmlns(xmlnsValue);

            // Return success response
            ApiResponse response = new ApiResponse();
            if (sendOtpResponse.getOtpRet().equalsIgnoreCase("y")){
                response.setMessage("Success");
            }else{
                response.setMessage("Unable to send OTP");
            }
            response.setStatus(1);
            response.setSuccess(true);
            response.setData(sendOtpResponse);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (ResourceNotFound ex) {
            ApiResponse response = new ApiResponse();
            response.setMessage(ex.getMessage());
            response.setStatus(0);
            response.setSuccess(false);

            return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
        } catch (Exception ex) {
            ApiResponse response = new ApiResponse();
            response.setMessage("An error occurred while processing the request.");
            response.setStatus(0);
            response.setSuccess(false);

            return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping("/aadhaar-verify")
    public ResponseEntity<?> verifyOtp(@RequestParam String aadhaar,
                                       @RequestParam String otp,
                                       @RequestParam String xmlns,
                                       @RequestParam String tranNo) {
        log.info("Entered in verifyOtp() with aadhaar: {}, otp: {}, xmlns: {}, tranNo: {}", aadhaar, otp, xmlns, tranNo);

        // Rate Limiter check
        if (!globalRateLimiter.acquirePermission()) {
            throw new TooManyRequestsException("Too many requests. Please try again later.");
        }

        try {
            String xmlResponse = authRequestService.verifyOTPByKUA(aadhaar, otp, xmlns, tranNo);
            String jsonResponse = parsingToJSON.parseToJSON(xmlResponse);

            System.out.println("jsonResponse--->"+ jsonResponse);
            JsonNode jsonNode = objectMapper.readTree(jsonResponse);
            int status = jsonNode.get("status").asInt();
            System.out.println("jsonResponse--->1->");
            if (status == 0) {
                String message = jsonNode.get("message").asText();
                ApiResponse response = new ApiResponse();
                response.setMessage(message);
                response.setStatus(0);
                response.setSuccess(false);
                System.out.println("jsonResponse--->2->");
                return new ResponseEntity<>(response, HttpStatus.CONFLICT);
            }
            System.out.println("jsonResponse--->3->");
            // Return success response
            ApiResponse response = new ApiResponse();
            response.setMessage("OTP verified successfully.");
            response.setStatus(1);
            response.setSuccess(true);
            response.setData(jsonNode);
            System.out.println("jsonResponse--->4->");
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (ResourceNotFound ex) {
            System.out.println("jsonResponse--->5->");
            ApiResponse response = new ApiResponse();
            response.setMessage(ex.getMessage());
            response.setStatus(0);
            response.setSuccess(false);

            return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
        } catch (Exception ex) {
            System.out.println("jsonResponse--->6->");
            ApiResponse response = new ApiResponse();
            response.setMessage("An error occurred while processing the request.");
            response.setStatus(0);
            response.setSuccess(false);

            return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
