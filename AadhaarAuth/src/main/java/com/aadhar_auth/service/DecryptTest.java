//package com.aadhar_auth.service;
//
//import com.aadhar_auth.exceptions.ResourceNotFound;
//import org.json.JSONObject;
//import org.springframework.http.*;
//import org.springframework.stereotype.Service;
//import org.springframework.web.client.RestTemplate;
//
//@Service
//public class DecryptTest {
//
//    static RestTemplate restTemplate = new RestTemplate();
//
//    public String decryptingText(String aadhar) {
//
//        HttpHeaders jsonHeaders = new HttpHeaders();
//        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
//
//        // JSON request body
//        String encryptRequestBody = "{\"aadhaar\": \"" + aadhar + "\"}";
//        System.out.println("encryptRequestBody : " + encryptRequestBody);
//
//        HttpEntity<String> encryptRequestEntity = new HttpEntity<>(encryptRequestBody, jsonHeaders);
//        System.out.println("encryptRequestEntity :" + encryptRequestEntity);
//
//        ResponseEntity<String> decryptedAadhaar = restTemplate.exchange("https://ladkibahinapi.alphaware.io/user/decrypt-cyphe", HttpMethod.POST, encryptRequestEntity, String.class);
//
//        if (decryptedAadhaar.getStatusCode() != HttpStatus.OK) {
//            throw new ResourceNotFound("Failed to decrypt Aadhaar number. Status code: " + decryptedAadhaar.getStatusCode());
//        }
//
//        JSONObject jsonObject = new JSONObject(decryptedAadhaar.getBody());
//        System.out.println("jsonObject : " + decryptedAadhaar.getBody());
//        JSONObject data = jsonObject.getJSONObject("data");
//        String aadhaarValue = data.getString("aadhaar");
//        System.out.println("Aadhaar value: " + aadhaarValue);
//
//        return aadhaarValue;
//
//    }
//
////    public static void main(String[] args) throws JsonProcessingException {
//
////        String requestBody = generateTokenService.GenerateTokenValuesUsignAadhar(aadhaarValue);
////
////        System.out.println("AuaRequestBody : " + requestBody);
////        HttpHeaders jsonHeaders = new HttpHeaders();
////        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
////
////        // JSON request body
////        String encryptRequestBody = "{\"aadhaar\": \"" + "U2FsdGVkX1/4auCo30kZtxSx" +
////                "/8cOpKgu87F6sCCGQDY=" + "\"}";
////        System.out.println(encryptRequestBody);
////
////        HttpEntity<String> encryptRequestEntity = new HttpEntity<>(encryptRequestBody, jsonHeaders);
////        System.out.println(encryptRequestEntity);
////
////        String decryptionURl = "https://ladkibahinapi.alphaware.io/user/decrypt-cypher";
////        ResponseEntity<String> decryptedAadhaar = restTemplate.exchange(decryptionURl, HttpMethod.POST, encryptRequestEntity, String.class);
////
////
////        if (decryptedAadhaar.getStatusCode() != HttpStatus.OK) {
////            throw new ResourceNotFound("Failed to decrypt Aadhaar number. Status code: " + decryptedAadhaar.getStatusCode());
////        }
////
////        System.out.println(decryptedAadhaar.getBody());
////
////        JSONObject jsonObject = new JSONObject(decryptedAadhaar.getBody());
////        JSONObject data = jsonObject.getJSONObject("data");
////        String aadhaarValue = data.getString("aadhaar");
////        System.out.println("Aadhaar value: " + aadhaarValue);
////
////
//
////        HttpHeaders jsonHeaders = new HttpHeaders();
////        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
////        // JSON request body
////        String decryptRequestBody =
////                "{\"aadhaar\": \"" + "1234567890" + "\"}";
////        System.out.println("decryptRequestBody : " + decryptRequestBody);
////
////        HttpEntity<String> decryptRequestEntity = new HttpEntity<>(decryptRequestBody, jsonHeaders);
////        System.out.println("decryptRequestEntity :" + decryptRequestEntity);
////
////        ResponseEntity<String> encryptedAadhaar = restTemplate.exchange("https://ladkibahinapi.alphaware.io/user/encrypt-cypher",
////                HttpMethod.POST, decryptRequestEntity, String.class);
////
////        if (encryptedAadhaar.getStatusCode() != HttpStatus.OK) {
////            throw new ResourceNotFound("Failed to decrypt Aadhaar number. Status code: " + encryptedAadhaar.getStatusCode());
////        }
////
////        JSONObject jsonObject = new JSONObject(encryptedAadhaar.getBody());
////        System.out.println("jsonObject : " + encryptedAadhaar.getBody());
////        JSONObject data = jsonObject.getJSONObject("data");
////        String aadhaarValue = data.getString("aadhaar");
////        System.out.println("Aadhaar value: " + aadhaarValue);
////    }
//}
