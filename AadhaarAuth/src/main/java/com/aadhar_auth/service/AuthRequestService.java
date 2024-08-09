package com.aadhar_auth.service;

import com.aadhar_auth.exceptions.ResourceNotFound;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import java.io.StringReader;
import java.io.StringWriter;
import org.xml.sax.InputSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthRequestService {

    private final GenerateTokenValues generateTokenService;
    private final GenerateTokenForVerifyOTP generateTokenForVerifyOTP;
    private final Random random = new Random();

    @Value("${aua.sendOtpUrl}")
    private List<String> auaURlForSendingOtp;

    @Value("${kua.verifyOTP}")
    private List<String> kuaURlForOtpVerification;

    @Value("${decryptionURl}")
    private String decryptionURl;

    RestTemplate restTemplate = new RestTemplate();

    public String sendOtpUsingAUAbyAadhaar(String aadhaar, String captcha, String userAgent) throws Exception {
        try {
            String sauCodeString;

            String randomUrlToSendOtp = getRandomUrlToSendOTP();
            System.out.println("Random URL to send OTP: " + randomUrlToSendOtp);

            // if ("https://auaqa.maharashtra.gov.in/aua/rest/authreqv2".equals(randomUrlToSendOtp)) {
            //     sauCodeString = "SAUAGOM001";
            // } else {
                sauCodeString = "0000150000";
            // }

            HttpHeaders jsonHeaders = new HttpHeaders();
            jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

            // JSON request body
            String encryptRequestBody = "{"
                    + "\"aadhaar\": \"" + aadhaar + "\", "
                    + "\"captchaCode\": \"" + captcha + "\", "
                    + "\"userAgent\": \"" + userAgent + "\", "
                    + "\"validateAadhaar\": " + true
                    + "}";

            System.out.println("encryptRequestBody: " + encryptRequestBody);

            HttpEntity<String> encryptRequestEntity = new HttpEntity<>(encryptRequestBody, jsonHeaders);
            System.out.println("encryptRequestEntity: " + encryptRequestEntity);

            ResponseEntity<String> decryptedAadhaar = restTemplate.exchange(decryptionURl, HttpMethod.POST, encryptRequestEntity, String.class);

            if (decryptedAadhaar.getStatusCode() != HttpStatus.OK) {
                throw new ResourceNotFound("Failed to decrypt Aadhaar number. Status code: " + decryptedAadhaar.getStatusCode());
            }

            JSONObject jsonObject = new JSONObject(decryptedAadhaar.getBody());
            System.out.println("jsonObject: " + decryptedAadhaar.getBody());

            int statusValue = jsonObject.getInt("status");
            System.out.println("statusValue: " + statusValue);

            if (statusValue == 0) {
                JSONObject jsonObjectError = new JSONObject(decryptedAadhaar.getBody());
                jsonObjectError.put("status", 0);
                jsonObjectError.put("data", JSONObject.NULL); // Represents 'null' in JSON
                jsonObjectError.put("message", jsonObject.getString("message"));
                return jsonObjectError.toString();
            }

            JSONObject data = jsonObject.getJSONObject("data");
            String aadhaarValue = data.getString("aadhaar");
            System.out.println("Aadhaar value: " + aadhaarValue);

            JSONObject requestBodyObject = generateTokenService.GenerateTokenValuesUsignAadhar(aadhaarValue, sauCodeString);

            String requestBody = requestBodyObject.getString("xmlRequest");
            String transActionId = requestBodyObject.getString("txn");
            System.out.println("AuaRequestBody: " + requestBody);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(requestBody, headers);
            String auaResponse = restTemplate.postForObject(randomUrlToSendOtp, requestEntity, String.class);

            System.out.println("auaXMLResponse: " + auaResponse);

            // Add the URL parameter to the XML response
//            String modifiedAuaResponse = addUrlParameterToAuaResponse(auaResponse, "url", randomUrlToSendOtp);
            JSONObject jsonObjectResponse = new JSONObject();
            jsonObjectResponse.put("status", 1);
            jsonObjectResponse.put("data", auaResponse); // Represents 'null' in JSON
            jsonObjectResponse.put("message", "");
            jsonObjectResponse.put("tranNo", transActionId);
            return jsonObjectResponse.toString();
        } catch (ResourceNotFound ex) {
            throw new ResourceNotFound(ex.getMessage());
        } catch (Exception ex) {
            throw new RuntimeException("An error occurred while sending OTP: " + ex.getMessage(), ex);
        }
    }

    public String verifyOTPByKUA(String aadhaar, String otp, String xmlns, String tranNo) throws Exception {
        try {
            String randomUrlToVerifyOtp;
            String ranCode;

            // if ("https://auaqa.maharashtra.gov.in/aua/rest/authreqv2".equals(xmlns)) {
            //     randomUrlToVerifyOtp = specidicURlToVerify();
            //     ranCode = "SAUAGOM001";
            // } else {
                randomUrlToVerifyOtp = getRandomUrlToVerifyOTP();
                ranCode = "0000150000";
            // }

            System.out.println("Random URL to verify OTP: " + randomUrlToVerifyOtp);

            HttpHeaders jsonHeaders = new HttpHeaders();
            jsonHeaders.setContentType(MediaType.APPLICATION_JSON);

            // JSON request body
            String encryptRequestBody = "{"
                    + "\"aadhaar\": \"" + aadhaar + "\", "
                    + "\"validateAadhaar\": " + false
                    + "}";
            System.out.println("encryptRequestBody - otp: " + encryptRequestBody);

            HttpEntity<String> encryptRequestEntity = new HttpEntity<>(encryptRequestBody, jsonHeaders);
            System.out.println("encryptRequestEntity - otp: " + encryptRequestEntity);

            ResponseEntity<String> decryptedAadhaar = restTemplate.exchange(decryptionURl, HttpMethod.POST, encryptRequestEntity, String.class);

            if (decryptedAadhaar.getStatusCode() != HttpStatus.OK) {
                throw new ResourceNotFound("Failed to decrypt Aadhaar number. Status code: " + decryptedAadhaar.getStatusCode());
            }

            JSONObject jsonObject = new JSONObject(decryptedAadhaar.getBody());
            System.out.println("jsonObject: " + decryptedAadhaar.getBody());
            JSONObject data = jsonObject.getJSONObject("data");
            String aadhaarValue = data.getString("aadhaar");
            System.out.println("Aadhaar value: " + aadhaarValue);

            String kuaRequestBody = generateTokenForVerifyOTP.generateTknReqBodyForOtpVerification(aadhaarValue, otp, ranCode, tranNo);

            System.out.println("KuaRequestBody: " + kuaRequestBody);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);

            HttpEntity<String> requestEntity = new HttpEntity<>(kuaRequestBody, headers);
            String kuaXMLResponse = restTemplate.postForObject(randomUrlToVerifyOtp, requestEntity, String.class);
            log.info("kuaXMLResponse: {}", kuaXMLResponse);
//            System.out.println("kuaXMLResponse: " + kuaXMLResponse);
            return kuaXMLResponse;
        } catch (ResourceNotFound ex) {
            log.info("Exception message: {}", ex.getMessage());
            throw new ResourceNotFound(ex.getMessage());
        } catch (Exception ex) {
            log.info("Exception message: {}", ex.getMessage());
            throw new RuntimeException("An error occurred while verifying OTP: " + ex.getMessage(), ex);
        }
    }

    // Method to add URL parameter to the XML response
    private String addUrlParameterToAuaResponse(String xmlResponse, String paramName, String paramValue) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document document = builder.parse(new InputSource(new StringReader(xmlResponse)));

        // Create new parameter element
        Element newElement = document.createElement(paramName);
        newElement.appendChild(document.createTextNode(paramValue));

        // Append the new element to the root element
        document.getDocumentElement().appendChild(newElement);

        // Convert the document back to a string
        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        Transformer transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        transformer.setOutputProperty(OutputKeys.METHOD, "xml");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");

        StringWriter stringWriter = new StringWriter();
        transformer.transform(new DOMSource(document), new StreamResult(stringWriter));

        return stringWriter.toString();
    }

    public String getRandomUrlToSendOTP() {
        List<String> auaUrlList = new ArrayList<>();
        auaUrlList.add("https://aua25.maharashtra.gov.in/aua25/aua/rest/authreqv2"); // working 1
        auaUrlList.add("https://auanew25.maharashtra.gov.in:8080/aua25/aua/rest/authreqv2"); // Working 2
        auaUrlList.add("https://aua.maharashtra.gov.in:8080/aua25/aua/rest/authreqv2"); // Working 3
//        auaUrlList.add("https://aua21.maharashtra.gov.in:8080/aua25/aua/rest/authreqv2"); // Working 4
//       return auaUrlList.get(random.nextInt(auaUrlList.size()));
         return "https://aua21.maharashtra.gov.in:8080/aua25/aua/rest/authreqv2";
    }

    public String getRandomUrlToVerifyOTP() {
        List<String> kuaUrlList = new ArrayList<>();
        kuaUrlList.add("https://kua25.maharashtra.gov.in/kua25/KUA/rest/kycreq"); // working 1
        kuaUrlList.add("https://kuanew25.maharashtra.gov.in:8443/kua25/KUA/rest/kycreq"); // Working 2
        kuaUrlList.add("https://kua.maharashtra.gov.in:8443/kua25/KUA/rest/kycreq"); // Working 3
//        kuaUrlList.add("https://kua21.maharashtra.gov.in:8443/kua25/KUA/rest/kycreq"); // Working 4
//       return kuaUrlList.get(random.nextInt(kuaUrlList.size()));
         return "https://kua21.maharashtra.gov.in:8443/kua25/KUA/rest/kycreq";
    }

    public String specidicURlToVerify() {
        return "https://kua.maharashtra.gov.in/kua25/KUA/rest/kycreq";
    }
}
