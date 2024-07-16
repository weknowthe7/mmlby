package com.aadhar_auth.service;

import com.aadhar_auth.exceptions.ResourceNotFound;
import com.aadhar_auth.service.response.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import org.springframework.stereotype.Service;

@Service
public class ParsingToJSON {


    public String parseToJSON(String requestBody) throws JsonProcessingException {

        XmlMapper xmlMapper = new XmlMapper();
        KuaRes sendOtpResponse = xmlMapper.readValue(requestBody, KuaRes.class);
        UidDataResponseDTO responseDTO = new UidDataResponseDTO();

        if(sendOtpResponse != null){
            responseDTO.setRet(sendOtpResponse.getRet());
            responseDTO.setUid(sendOtpResponse.getUidData().getUid());
            responseDTO.setName(sendOtpResponse.getUidData().getPoi().getName());
            responseDTO.setDob(sendOtpResponse.getUidData().getPoi().getDob());
            responseDTO.setGender(sendOtpResponse.getUidData().getPoi().getGender());
            responseDTO.setPht(sendOtpResponse.getUidData().getPht());
        }
        else{
            throw new ResourceNotFound("OTP Verification Failed, Try again.");
        }

//        responseDTO.setRet(sendOtpResponse.getRet());
//        responseDTO.setUid(sendOtpResponse.getUidData().getUid());
//        responseDTO.setName(sendOtpResponse.getUidData().getPoi().getName());
//        responseDTO.setDob(sendOtpResponse.getUidData().getPoi().getDob());
//        responseDTO.setGender(sendOtpResponse.getUidData().getPoi().getGender());
//        responseDTO.setCo(sendOtpResponse.getUidData().getPoa().getCo());
//        responseDTO.setVtc(sendOtpResponse.getUidData().getPoa().getVtc());
//        responseDTO.setDist(sendOtpResponse.getUidData().getPoa().getDist());
//        responseDTO.setState(sendOtpResponse.getUidData().getPoa().getState());
//        responseDTO.setPc(sendOtpResponse.getUidData().getPoa().getPc());
//        responseDTO.setPo(sendOtpResponse.getUidData().getPoa().getPo());
//        responseDTO.setLDataLang(sendOtpResponse.getUidData().getLData().getLang());
//        responseDTO.setLDataName(sendOtpResponse.getUidData().getLData().getName());
//        responseDTO.setLDataCo(sendOtpResponse.getUidData().getLData().getCo());
//        responseDTO.setLDataVtc(sendOtpResponse.getUidData().getLData().getVtc());
//        responseDTO.setLDataDist(sendOtpResponse.getUidData().getLData().getDist());
//        responseDTO.setLDataState(sendOtpResponse.getUidData().getLData().getState());
//        responseDTO.setLDataPc(sendOtpResponse.getUidData().getLData().getPc());
//


        ObjectMapper objectMapper = new ObjectMapper();
        String json = objectMapper.writeValueAsString(responseDTO);
        System.out.println(json);

        return json;

    }

//    public static void main(String[] args) throws JsonProcessingException {


//        System.out.println(responseDTO);

//    }
}
