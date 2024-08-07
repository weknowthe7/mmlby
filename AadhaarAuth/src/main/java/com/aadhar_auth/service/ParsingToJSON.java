package com.aadhar_auth.service;

import com.aadhar_auth.exceptions.ResourceNotFound;
import com.aadhar_auth.service.response.KuaRes;
import com.aadhar_auth.service.response.UidDataResponseDTO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Objects;

@Service
public class ParsingToJSON {

    @Value("${encryptionURl}")
    private String encryptionURl;

    RestTemplate restTemplate = new RestTemplate();

    public String parseToJSON(String requestBody) throws JsonProcessingException {

        try {
            XmlMapper xmlMapper = new XmlMapper();
            System.out.println("--requestBody-->"+ requestBody);
            KuaRes sendOtpResponse = xmlMapper.readValue(requestBody, KuaRes.class);
            UidDataResponseDTO responseDTO = new UidDataResponseDTO();
            String jsonResponse = "";
            System.out.println("--requestBody-->"+ sendOtpResponse);
            System.out.println("--requestBody--Error->"+ sendOtpResponse.getErr());
            if (sendOtpResponse.getErr() != null){
                System.out.println("--Send Response Error-->");
            }
            if (!Objects.equals(sendOtpResponse.getRet(), "Y")){
                System.out.println("--Send Response Error--> Data not return");
            }
            if (sendOtpResponse != null) {
                HttpHeaders jsonHeaders = new HttpHeaders();
                jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
                // JSON request body
                String decryptRequestBody = "{"
                        + "\"aadhaar\": \"" + sendOtpResponse.getUidData().getUid() + "\", "
                        + "\"validateAadhaar\": " + false
                        + "}";

                System.out.println("decryptRequestBody : " + decryptRequestBody);

                HttpEntity<String> decryptRequestEntity = new HttpEntity<>(decryptRequestBody, jsonHeaders);
                System.out.println("decryptRequestEntity :" + decryptRequestEntity);

                ResponseEntity<String> encryptedAadhaar = restTemplate.exchange(encryptionURl, HttpMethod.POST, decryptRequestEntity, String.class);

                if (encryptedAadhaar.getStatusCode() != HttpStatus.OK) {
                    throw new ResourceNotFound("Failed to decrypt Aadhaar number. Status code: " + encryptedAadhaar.getStatusCode());
                }

                JSONObject jsonObject = new JSONObject(encryptedAadhaar.getBody());
                System.out.println("jsonObject : " + encryptedAadhaar.getBody());
                JSONObject data = jsonObject.getJSONObject("data");
                String aadhaarValue = data.getString("aadhaar");
                System.out.println("Aadhaar value: " + aadhaarValue);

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
                responseDTO.setStatus(1);

                ObjectMapper objectMapper = new ObjectMapper();
                jsonResponse = objectMapper.writeValueAsString(responseDTO);
                System.out.println(jsonResponse);
            }
            System.out.println("RESPONSE-FINAL-->" + jsonResponse);
            return jsonResponse;
        } catch (Exception exception) {
            System.out.println("RESPONSE-ERROR-->" + exception.getMessage());
            throw new ResourceNotFound(exception.getMessage());
        }


    }

}
