package com.aadhar_auth.service;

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
        responseDTO.setRet(sendOtpResponse.getRet());
        responseDTO.setUid(sendOtpResponse.getUidData().getUid());
        responseDTO.setName(sendOtpResponse.getUidData().getPoi().getName());
        responseDTO.setDob(sendOtpResponse.getUidData().getPoi().getDob());
        responseDTO.setGender(sendOtpResponse.getUidData().getPoi().getGender());
        responseDTO.setCo(sendOtpResponse.getUidData().getPoa().getCo());
        responseDTO.setVtc(sendOtpResponse.getUidData().getPoa().getVtc());
        responseDTO.setDist(sendOtpResponse.getUidData().getPoa().getDist());
        responseDTO.setState(sendOtpResponse.getUidData().getPoa().getState());
        responseDTO.setPc(sendOtpResponse.getUidData().getPoa().getPc());
        responseDTO.setPo(sendOtpResponse.getUidData().getPoa().getPo());
        responseDTO.setLDataLang(sendOtpResponse.getUidData().getLData().getLang());
        responseDTO.setLDataName(sendOtpResponse.getUidData().getLData().getName());
        responseDTO.setLDataCo(sendOtpResponse.getUidData().getLData().getCo());
        responseDTO.setLDataVtc(sendOtpResponse.getUidData().getLData().getVtc());
        responseDTO.setLDataDist(sendOtpResponse.getUidData().getLData().getDist());
        responseDTO.setLDataState(sendOtpResponse.getUidData().getLData().getState());
        responseDTO.setLDataPc(sendOtpResponse.getUidData().getLData().getPc());
        responseDTO.setPht(sendOtpResponse.getUidData().getPht());


        ObjectMapper objectMapper = new ObjectMapper();
        String json = objectMapper.writeValueAsString(responseDTO);
        System.out.println(json);

        return json;

    }

//    public static void main(String[] args) throws JsonProcessingException {

//        String xmlResponse = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
//                "<KuaRes xmlns:ns2=\"http://kua.maharashtra.gov.in/kyc/gom-kyc-request\" ret=\"Y\" code=\"3939e5b0e5604b89b2e42535d08b45ae\" txn=\"UKC:OTP-Alpha-440927212\" ttl=\"2025-07-15T19:53:02\" ts=\"2024-07-15T19:53:02.979+05:30\">\n" +
//                "    <Rar>1cmU+PC9BdXRoUmVzPg==</Rar>\n" +
//                "    <UidData uid=\"1261623725763616768\">\n" +
//                "        <Poi name=\"Bhasker Shrimali\" dob=\"23-11-1999\" gender=\"M\"/>\n" +
//                "        <Poa co=\"S/O Jagdish Chandra Shrimali\" vtc=\"Bargaon (rural)\" dist=\"Udaipur\" state=\"Rajasthan\" pc=\"313011\" po=\"Badgaon\"/>\n" +
//                "        <LData lang=\"06\" name=\"à¤\u00ADà¤¾à¤¸à¥\u008Dà¤\u0095à¤° à¤¶à¥\u008Dà¤°à¥\u0080à¤®à¤¾à¤²à¥\u0080\" co=\"S/O  à¤\u009Cà¤\u0097à¤¦à¥\u0080à¤¶ à¤\u009Aà¤\u0082à¤¦à¥\u008Dà¤° à¤¶à¥\u008Dà¤°à¥\u0080à¤®à¤¾à¤²à¥\u0080\" vtc=\"à¤¬à¥\u009Cà¤\u0097à¤¾à¤\u0082à¤µ\" dist=\"à¤\u0089à¤¦à¤¯à¤ªà¥\u0081à¤°\" state=\"à¤°à¤¾à¤\u009Cà¤¸à¥\u008Dà¤¥à¤¾à¤¨\" pc=\"313011\"/>\n" +
//                "        <Pht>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</Pht>\n" +
//                "    </UidData>\n" +
//                "</KuaRes>";
//
//        XmlMapper xmlMapper = new XmlMapper();
//        KuaRes sendOtpResponse = xmlMapper.readValue(xmlResponse, KuaRes.class);
//
//        UidDataResponseDTO responseDTO = new UidDataResponseDTO();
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
//        responseDTO.setPht(sendOtpResponse.getUidData().getPht());
//
//
//        ObjectMapper objectMapper = new ObjectMapper();
//        String json = objectMapper.writeValueAsString(responseDTO);
//        System.out.println(json);

//        System.out.println(responseDTO);

//    }
}
