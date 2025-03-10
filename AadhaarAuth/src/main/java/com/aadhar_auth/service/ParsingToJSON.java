package com.aadhar_auth.service;

import com.aadhar_auth.Util.AESUtil;
import com.aadhar_auth.exception.ResourceNotFoundException;
import com.aadhar_auth.service.response.KuaRes;
import com.aadhar_auth.service.response.UidDataResponseDTO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import lombok.RequiredArgsConstructor;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.client.RestTemplate;

//@Service
//@RequiredArgsConstructor
//public class ParsingToJSON {
//
//    @Value("${encryptionURl}")
//    private String encryptionURl;
//    private final AESUtil aesUtil;
//
//    RestTemplate restTemplate = new RestTemplate();
//
//    public String parseToJSON(String requestBody) throws JsonProcessingException {
//        try {
//            System.err.println("request body payload "+ requestBody);
//
//            XmlMapper xmlMapper = new XmlMapper();
//            KuaRes sendOtpResponse = xmlMapper.readValue(requestBody, KuaRes.class);
//
//            System.err.println("sendOtpResponse payload "+ sendOtpResponse);
//
//            UidDataResponseDTO responseDTO = new UidDataResponseDTO();
//            String jsonResponse = "";
//
//            if (sendOtpResponse != null) {
////                HttpHeaders jsonHeaders = new HttpHeaders();
////                jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
////                // JSON request body
////                String decryptRequestBody =
////                        "{\"aadhaar\": \"" + sendOtpResponse.getUidData().getUid() + "\"}";
////                System.out.println("decryptRequestBody : " + decryptRequestBody);
////
////                HttpEntity<String> decryptRequestEntity = new HttpEntity<>(decryptRequestBody, jsonHeaders);
////                System.out.println("decryptRequestEntity :" + decryptRequestEntity);
////
////                ResponseEntity<String> encryptedAadhaar = restTemplate.exchange(encryptionURl,
////                        HttpMethod.POST, decryptRequestEntity, String.class);
////
////                if (encryptedAadhaar.getStatusCode() != HttpStatus.OK) {
////                    throw new ResourceNotFoundException("Failed to decrypt Aadhaar number. Status code: " + encryptedAadhaar.getStatusCode());
////                }
////
////                JSONObject jsonObject = new JSONObject(encryptedAadhaar.getBody());
////                System.out.println("jsonObject : " + encryptedAadhaar.getBody());
////                JSONObject data = jsonObject.getJSONObject("data");
////                String aadhaarValue = data.getString("aadhaar");
////                System.out.println("Aadhaar value: " + aadhaarValue);
//                String aadhaarValue;
//                if(sendOtpResponse.getUidData().getUid()!=null){
//                    System.err.println(" actual aadhaarValue: "+sendOtpResponse.getUidData().getUid());
//
//                    String encryptedUid = aesUtil.encrypt(sendOtpResponse.getUidData().getUid());
//                    aadhaarValue = encryptedUid;
//
//                System.err.println(" encrypted uid value: "+aadhaarValue);
//                responseDTO.setRet(sendOtpResponse.getRet());
//                responseDTO.setUid(aadhaarValue);
//                responseDTO.setName(sendOtpResponse.getUidData().getPoi().getName());
//                responseDTO.setDob(sendOtpResponse.getUidData().getPoi().getDob());
//                responseDTO.setGender(sendOtpResponse.getUidData().getPoi().getGender());
//                responseDTO.setEmail(sendOtpResponse.getUidData().getPoi().getEmail());
//                responseDTO.setPhone(sendOtpResponse.getUidData().getPoi().getPhone());
//                responseDTO.setPht(sendOtpResponse.getUidData().getPht());
//                responseDTO.setCo(sendOtpResponse.getUidData().getPoa().getCo());
//                responseDTO.setVtc(sendOtpResponse.getUidData().getPoa().getVtc());
//                responseDTO.setDist(sendOtpResponse.getUidData().getPoa().getDist());
//                responseDTO.setState(sendOtpResponse.getUidData().getPoa().getState());
//                responseDTO.setPc(sendOtpResponse.getUidData().getPoa().getPc());
//                responseDTO.setPo(sendOtpResponse.getUidData().getPoa().getPo());
//                responseDTO.setSubdist(sendOtpResponse.getUidData().getPoa().getSubdist());
//                responseDTO.setHouse(sendOtpResponse.getUidData().getPoa().getHouse());
//                responseDTO.setLc(sendOtpResponse.getUidData().getPoa().getLc());
//                responseDTO.setLm(sendOtpResponse.getUidData().getPoa().getLm());
//                responseDTO.setLDataLang(sendOtpResponse.getUidData().getLData().getLang());
//                responseDTO.setLDataName(sendOtpResponse.getUidData().getLData().getName());
//                responseDTO.setLDataCo(sendOtpResponse.getUidData().getLData().getCo());
//                responseDTO.setLDataVtc(sendOtpResponse.getUidData().getLData().getVtc());
//                responseDTO.setLDataDist(sendOtpResponse.getUidData().getLData().getDist());
//                responseDTO.setLDataState(sendOtpResponse.getUidData().getLData().getState());
//                responseDTO.setLDataPc(sendOtpResponse.getUidData().getLData().getPc());
//                responseDTO.setLDataPo(sendOtpResponse.getUidData().getLData().getPo());
//                responseDTO.setLDataSubDis(sendOtpResponse.getUidData().getLData().getSubdist());
//                responseDTO.setLDataLc(sendOtpResponse.getUidData().getLData().getLc());
//                responseDTO.setLDataLm(sendOtpResponse.getUidData().getLData().getLm());
//                responseDTO.setLDataStreet(sendOtpResponse.getUidData().getLData().getStreet());
//                responseDTO.setLDataHouse(sendOtpResponse.getUidData().getLData().getHouse());
//
//                }
//                else{
//                    throw new ResourceNotFoundException("Something went wrong.");
//                }
//
//                ObjectMapper objectMapper = new ObjectMapper();
//                jsonResponse = objectMapper.writeValueAsString(responseDTO);
//                System.out.println(jsonResponse);
//
//
//            }
//            return jsonResponse;
//        } catch (Exception exception) {
//            throw new ResourceNotFoundException(exception.getMessage());
//        }
//
//
//    }
//
//}



@Service
@RequiredArgsConstructor
public class ParsingToJSON {

    @Value("${encryptionURl}")
    private String encryptionURl;

    private final AESUtil aesUtil;
    private final RestTemplate restTemplate = new RestTemplate();

    public String parseToJSON(String requestBody) throws JsonProcessingException {
        try {
            System.err.println("Request body payload: " + requestBody);

            XmlMapper xmlMapper = new XmlMapper();
            KuaRes sendOtpResponse = xmlMapper.readValue(requestBody, KuaRes.class);

            System.err.println("Parsed response payload: " + sendOtpResponse);

            if (sendOtpResponse.getUidData() == null) {
                throw new ResourceNotFoundException("UidData is missing in the response.");
            }

            UidDataResponseDTO responseDTO = new UidDataResponseDTO();
            String jsonResponse = "";

            String aadhaarValue = null;
            if (sendOtpResponse.getUidData().getUid() != null) {
                System.err.println("Actual Aadhaar Value: " + sendOtpResponse.getUidData().getUid());

                String encryptedUid = aesUtil.encrypt(sendOtpResponse.getUidData().getUid());
                aadhaarValue = encryptedUid;

                System.err.println("Encrypted UID Value: " + aadhaarValue);

                responseDTO.setRet(sendOtpResponse.getRet());
                responseDTO.setUid(aadhaarValue);
                responseDTO.setName(sendOtpResponse.getUidData().getPoi().getName());
                responseDTO.setDob(sendOtpResponse.getUidData().getPoi().getDob());
                responseDTO.setGender(sendOtpResponse.getUidData().getPoi().getGender());
                responseDTO.setEmail(sendOtpResponse.getUidData().getPoi().getEmail());
                responseDTO.setPhone(sendOtpResponse.getUidData().getPoi().getPhone());
                responseDTO.setPht(sendOtpResponse.getUidData().getPht());
                responseDTO.setCo(sendOtpResponse.getUidData().getPoa().getCo());
                responseDTO.setVtc(sendOtpResponse.getUidData().getPoa().getVtc());
                responseDTO.setDist(sendOtpResponse.getUidData().getPoa().getDist());
                responseDTO.setState(sendOtpResponse.getUidData().getPoa().getState());
                responseDTO.setPc(sendOtpResponse.getUidData().getPoa().getPc());
                responseDTO.setPo(sendOtpResponse.getUidData().getPoa().getPo());
                responseDTO.setSubdist(sendOtpResponse.getUidData().getPoa().getSubdist());
                responseDTO.setHouse(sendOtpResponse.getUidData().getPoa().getHouse());
                responseDTO.setLc(sendOtpResponse.getUidData().getPoa().getLc());
                responseDTO.setLm(sendOtpResponse.getUidData().getPoa().getLm());
                responseDTO.setLDataLang(sendOtpResponse.getUidData().getLData().getLang());
                responseDTO.setLDataName(sendOtpResponse.getUidData().getLData().getName());
                responseDTO.setLDataCo(sendOtpResponse.getUidData().getLData().getCo());
                responseDTO.setLDataVtc(sendOtpResponse.getUidData().getLData().getVtc());
                responseDTO.setLDataDist(sendOtpResponse.getUidData().getLData().getDist());
                responseDTO.setLDataState(sendOtpResponse.getUidData().getLData().getState());
                responseDTO.setLDataPc(sendOtpResponse.getUidData().getLData().getPc());
                responseDTO.setLDataPo(sendOtpResponse.getUidData().getLData().getPo());
                responseDTO.setLDataSubDis(sendOtpResponse.getUidData().getLData().getSubdist());
                responseDTO.setLDataLc(sendOtpResponse.getUidData().getLData().getLc());
                responseDTO.setLDataLm(sendOtpResponse.getUidData().getLData().getLm());
                responseDTO.setLDataStreet(sendOtpResponse.getUidData().getLData().getStreet());
                responseDTO.setLDataHouse(sendOtpResponse.getUidData().getLData().getHouse());

            } else {
                throw new ResourceNotFoundException("Aadhaar UID is missing in the response.");
            }

            ObjectMapper objectMapper = new ObjectMapper();
            jsonResponse = objectMapper.writeValueAsString(responseDTO);
            System.out.println(jsonResponse);

            return jsonResponse;
        } catch (Exception exception) {
            throw new ResourceNotFoundException("Error parsing XML: " + exception.getMessage());
        }
    }
}

