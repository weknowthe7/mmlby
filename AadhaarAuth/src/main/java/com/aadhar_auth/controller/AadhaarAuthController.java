package com.aadhar_auth.controller;

import com.aadhar_auth.Util.AESUtil;
import com.aadhar_auth.Util.ErrorCodeUtil;
import com.aadhar_auth.model.AadhaarAuthResponseDTO;
import com.aadhar_auth.model.AadhaarUserInfoDTO;
import com.aadhar_auth.model.VerifyOtpResponseDTO;
import com.aadhar_auth.model.request.SentOtpRequest;
import com.aadhar_auth.model.request.VerifyOtpRequest;
import com.aadhar_auth.repository.UserDetailsRepository;
import com.aadhar_auth.service.AuthRequestService;
import com.aadhar_auth.service.ParsingToJSON;
import com.aadhar_auth.service.response.SendOtpResponseDTO;
import com.aadhar_auth.service.serviceimpl.AuthRequestServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;

@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class AadhaarAuthController {

    private final AuthRequestService authRequestService;
    private final ParsingToJSON parsingToJSON;
    private final AESUtil aesUtil;
    private final UserDetailsRepository userDetailsRepository;

    private static final Logger logger = LoggerFactory.getLogger(AuthRequestServiceImpl.class);

    @GetMapping
    public ResponseEntity<String> applicationStatus() {
        return new ResponseEntity<>("application is running...", HttpStatus.OK);
    }

    @PostMapping("/aadhaar-auth")
    public ResponseEntity<SendOtpResponseDTO> sendOtp(@Valid @RequestBody SentOtpRequest SentOtpRequest) throws Exception {
        AadhaarAuthResponseDTO aadhaarAuthResponseDTO = authRequestService.sendOtpUsingAUAbyAadhaar(SentOtpRequest);
        SendOtpResponseDTO sendOtpResponse;
        if (aadhaarAuthResponseDTO.isAlreadyVerified()) {
            sendOtpResponse = new SendOtpResponseDTO();
            sendOtpResponse.setDoesHusbandExist(aadhaarAuthResponseDTO.getHusband());
            sendOtpResponse.setRelativeName(aadhaarAuthResponseDTO.getRelativeName());
            sendOtpResponse.setIsRelativeAadhaarVerified(aadhaarAuthResponseDTO.getIsRelativeAadhaarVerified());
            sendOtpResponse.setUuid(aadhaarAuthResponseDTO.getUuid());
        } else {
            System.err.println("xml raw send response: " + aadhaarAuthResponseDTO.getXmlResponse());
            XmlMapper xmlMapper = new XmlMapper();
            sendOtpResponse = xmlMapper.readValue(aadhaarAuthResponseDTO.getXmlResponse(), SendOtpResponseDTO.class);
            sendOtpResponse.setUuid(aadhaarAuthResponseDTO.getUuid());
        }
        return new ResponseEntity<>(sendOtpResponse,
                HttpStatus.OK);
    }


//    @PostMapping("/aadhaar-verify")
//    public ResponseEntity<String> verifyOtp(@Valid @RequestBody VerifyOtpRequest verifyOtpRequest) throws Exception {
//        String xmlResponse = authRequestService.verifyOTPByKUA(verifyOtpRequest);
//        System.err.println("xml raw verify Response: "+xmlResponse);
//        return new ResponseEntity<>(parsingToJSON.parseToJSON(xmlResponse), HttpStatus.OK);
//    }


    @PostMapping("/aadhaar-verify")
    public ResponseEntity<String> verifyOtp(@Valid @RequestBody VerifyOtpRequest verifyOtpRequest) throws Exception {
        // 1. OTP Verification
        String xmlResponse = authRequestService.verifyOTPByKUA(verifyOtpRequest);
        System.err.println("OTP Verification XML Response: " + xmlResponse);

        // 2. Check for error
        String errorCode = extractErrorCode(xmlResponse);
        String errorRemark = ErrorCodeUtil.getErrorMessage(errorCode);

        if (!errorCode.isBlank()) {
            ObjectMapper objectMapper = new ObjectMapper();
            ObjectNode errorResponse = objectMapper.createObjectNode();
            errorResponse.put("errorCode", errorCode);
//        errorResponse.put("errorMessage", errorRemark);
            errorResponse.put("errorMessage", "OTP verification failed: Invalid OTP or expired.");
            errorResponse.put("status", "Failure");
            return new ResponseEntity<>(objectMapper.writeValueAsString(errorResponse), HttpStatus.BAD_REQUEST);
        }

        // 3. Extract UID (reference number) from <UidData uid="...">
        String referenceUid = authRequestService.extractUidFromXml(xmlResponse); //  CORRECT


        if (referenceUid == null || referenceUid.isEmpty()) {
            return ResponseEntity.badRequest().body("Reference UID not found in response.");
        }

        String decryptedAadhaarNumber = aesUtil.decrypt(verifyOtpRequest.getAadhaar());
//    String decryptedAadhaarNumber = referenceUid;

        // 4. Store using STRUID
        String storedRefNumber = authRequestService.storeReferenceNumber(decryptedAadhaarNumber);
        if (storedRefNumber == null) {
            return ResponseEntity.internalServerError().body("Failed to store UID using STRUID");
        }


        logger.info("Received KUA Response: {}", storedRefNumber);

        System.out.println("kuaXMLResponse : " + storedRefNumber);


        // 5. Get actual Aadhaar using GETUID
        String aadhaarNumber = authRequestService.getAadhaarFromReference(storedRefNumber);
        if (aadhaarNumber == null) {
            return ResponseEntity.internalServerError().body("Failed to get Aadhaar using GETUID");
        }

        AadhaarUserInfoDTO aadhaarUserInfoDTO = extractAadhaarUserInfo(xmlResponse, verifyOtpRequest.getIsDependent(), storedRefNumber);

        // 6. Persist verification related properties
        authRequestService.persistVerificationRelatedProperties(verifyOtpRequest.getUuid(), verifyOtpRequest.getIsDependent(), aadhaarUserInfoDTO);

        // 7. Find VerifyOtpResponseDTO
        VerifyOtpResponseDTO verifyOtpResponseDTO = authRequestService.findDetailsForVerifyOtpResponse(verifyOtpRequest.getUuid());

        ObjectMapper objectMapper = new ObjectMapper();
        ObjectNode success = objectMapper.createObjectNode();
        success.put("aadhaar", aadhaarNumber);
        success.put("status", "Success");
        success.put("uuid", verifyOtpRequest.getUuid());
        success.put("doesHusbandExist", verifyOtpResponseDTO.getHusband());
        success.put("relativeName", verifyOtpResponseDTO.getRelativeName());
        success.put("isRelativeAadhaarVerified", verifyOtpResponseDTO.getIsRelativeAadhaarVerified());
        return ResponseEntity.ok(objectMapper.writeValueAsString(success));

    }

    @GetMapping("/encrypt")
    public ResponseEntity<String> encrypt(@RequestParam String data) {
        return new ResponseEntity<>(aesUtil.encrypt(data), HttpStatus.OK);
    }


    @GetMapping("/decrypt")
    public ResponseEntity<String> decrypt(@RequestParam String data) {
        return new ResponseEntity<>(aesUtil.decrypt(data), HttpStatus.OK);
    }

    private String extractErrorCode(String xmlResponse) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            InputSource is = new InputSource(new StringReader(xmlResponse));
            Document document = builder.parse(is);
            Element rootElement = document.getDocumentElement();
            return rootElement.getAttribute("err");
        } catch (Exception e) {
            e.printStackTrace();
        }
        return "999";
    }

//    private static AadhaarUserInfoDTO extractAadhaarUserInfo(String xmlResponse, boolean isDependent, String referenceNumber) throws ParserConfigurationException, IOException, SAXException {
//
//        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
//        factory.setNamespaceAware(true);
//        DocumentBuilder builder = factory.newDocumentBuilder();
//        Document doc = builder.parse(new InputSource(new StringReader(xmlResponse)));
//        Element root = doc.getDocumentElement(); // This will be <KuaRes>
//        NodeList uidDataList = root.getElementsByTagNameNS(null, "UidData");
//        AadhaarUserInfoDTO aadhaarUserInfoDTO = new AadhaarUserInfoDTO();
//        aadhaarUserInfoDTO.setReferenceNumber(referenceNumber);
//        if (uidDataList.getLength() > 0) {
//            Element uidDataElement = (Element) uidDataList.item(0);
//
//            // Get the Poi element within UidData
//            NodeList poiList = uidDataElement.getElementsByTagNameNS(null, "Poi");
//
//            if (poiList.getLength() > 0) {
//                Element poiElement = (Element) poiList.item(0);
//                String name = poiElement.getAttribute("name");
//                String dob = poiElement.getAttribute("dob");
//                String gender = poiElement.getAttribute("gender");
//                logger.info("name: {}", name);
//                logger.info("dob: {}", dob);
//                logger.info("gender: {}", gender);
//                aadhaarUserInfoDTO.setName(name);
//                aadhaarUserInfoDTO.setDob(dob);
//                aadhaarUserInfoDTO.setGender(gender);
//            }
//
//            // Get the Poa element within UidData
////            NodeList poaList = uidDataElement.getElementsByTagNameNS(null, "Poa");
////
////            if (poaList.getLength() > 0) {
////                Element poaElement = (Element) poaList.item(0);
////                String dist = poaElement.getAttribute("dist");
////                logger.info("dist: {}", dist);
////                aadhaarUserInfoDTO.setDistrict(dist);
////                if (!isDependent) {
////                    String co = poaElement.getAttribute("co");
////                    logger.info("co: {}", co);
////                    aadhaarUserInfoDTO.setCo(co);
////                }
////            }
//
//            // Get the Poa element within UidData
//            NodeList poaList = uidDataElement.getElementsByTagNameNS(null, "Poa");
//            if (poaList.getLength() > 0) {
//                Element poaElement = (Element) poaList.item(0);
//                String dist = poaElement.getAttribute("dist");
//                String pc = poaElement.getAttribute("pc");
//                String house = poaElement.getAttribute("house");
//                String street = poaElement.getAttribute("street");
//                String vtc = poaElement.getAttribute("vtc");
//                String state = poaElement.getAttribute("state");
//                logger.info("dist: {}", dist);
//                logger.info("pincode: {}", pc);
//                logger.info("house: {}", house);
//                logger.info("street: {}", street);
//                logger.info("vtc: {}", vtc);
//                logger.info("state: {}", state);
//                aadhaarUserInfoDTO.setDistrict(dist);
//                aadhaarUserInfoDTO.setPincode(pc);
//                aadhaarUserInfoDTO.setHouse(house);
//                aadhaarUserInfoDTO.setStreet(street);
//                aadhaarUserInfoDTO.setVtc(vtc);
//                aadhaarUserInfoDTO.setState(state);
//
//                // Concatenate address fields
//                StringBuilder addressBuilder = new StringBuilder();
//                if (house != null && !house.isEmpty()) addressBuilder.append(house).append(", ");
//                if (street != null && !street.isEmpty()) addressBuilder.append(street).append(", ");
//                if (vtc != null && !vtc.isEmpty()) addressBuilder.append(vtc).append(", ");
//                if (dist != null && !dist.isEmpty()) addressBuilder.append(dist).append(", ");
//                if (state != null && !state.isEmpty()) addressBuilder.append(state);
//                // Remove trailing comma and space, if any
//                String address = addressBuilder.toString().replaceAll(",\\s*$", "");
//                aadhaarUserInfoDTO.setAddress(address);
//                logger.info("Concatenated address: {}", address);
//
//                if (!isDependent) {
//                    String co = poaElement.getAttribute("co");
//                    logger.info("co: {}", co);
//                    aadhaarUserInfoDTO.setCo(co);
//                }
//            }
//            return aadhaarUserInfoDTO;
//    }
//}

private static AadhaarUserInfoDTO extractAadhaarUserInfo(String xmlResponse, boolean isDependent, String referenceNumber) throws ParserConfigurationException, IOException, SAXException {

    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(true);
    DocumentBuilder builder = factory.newDocumentBuilder();
    Document doc = builder.parse(new InputSource(new StringReader(xmlResponse)));
    Element root = doc.getDocumentElement(); // This will be <KuaRes>
    NodeList uidDataList = root.getElementsByTagNameNS(null, "UidData");

    AadhaarUserInfoDTO aadhaarUserInfoDTO = new AadhaarUserInfoDTO();
    aadhaarUserInfoDTO.setReferenceNumber(referenceNumber);

    if (uidDataList.getLength() > 0) {
        Element uidDataElement = (Element) uidDataList.item(0);

        NodeList poiList = uidDataElement.getElementsByTagNameNS(null, "Poi");
        if (poiList.getLength() > 0) {
            Element poiElement = (Element) poiList.item(0);
            String name = poiElement.getAttribute("name");
            String dob = poiElement.getAttribute("dob");
            String gender = poiElement.getAttribute("gender");
            logger.info("name: {}", name);
            logger.info("dob: {}", dob);
            logger.info("gender: {}", gender);
            aadhaarUserInfoDTO.setName(name);
            aadhaarUserInfoDTO.setDob(dob);
            aadhaarUserInfoDTO.setGender(gender);
        }

        NodeList poaList = uidDataElement.getElementsByTagNameNS(null, "Poa");
        if (poaList.getLength() > 0) {
            Element poaElement = (Element) poaList.item(0);
            String dist = poaElement.getAttribute("dist");
            String pc = poaElement.getAttribute("pc");
            String house = poaElement.getAttribute("house");
            String street = poaElement.getAttribute("street");
            String vtc = poaElement.getAttribute("vtc");
            String state = poaElement.getAttribute("state");
            logger.info("dist: {}", dist);
            logger.info("pincode: {}", pc);
            logger.info("house: {}", house);
            logger.info("street: {}", street);
            logger.info("vtc: {}", vtc);
            logger.info("state: {}", state);
            aadhaarUserInfoDTO.setDistrict(dist);
            aadhaarUserInfoDTO.setPincode(pc);
            aadhaarUserInfoDTO.setHouse(house);
            aadhaarUserInfoDTO.setStreet(street);
            aadhaarUserInfoDTO.setVtc(vtc);
            aadhaarUserInfoDTO.setState(state);

            StringBuilder addressBuilder = new StringBuilder();
            if (house != null && !house.isEmpty()) addressBuilder.append(house).append(", ");
            if (street != null && !street.isEmpty()) addressBuilder.append(street).append(", ");
            if (vtc != null && !vtc.isEmpty()) addressBuilder.append(vtc).append(", ");
            if (dist != null && !dist.isEmpty()) addressBuilder.append(dist).append(", ");
            if (state != null && !state.isEmpty()) addressBuilder.append(state);
            String address = addressBuilder.toString().replaceAll(",\\s*$", "");
            aadhaarUserInfoDTO.setAddress(address);
            logger.info("Concatenated address: {}", address);

            if (!isDependent) {
                String co = poaElement.getAttribute("co");
                logger.info("co: {}", co);
                aadhaarUserInfoDTO.setCo(co);
            }
        }

        return aadhaarUserInfoDTO;
    }

    logger.warn("No <UidData> found in XML response.");
    return aadhaarUserInfoDTO;
    }
}
