package com.aadhar_auth.model;

import lombok.*;

@Builder
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class AadhaarAuthResponseDTO {

//  public AadhaarAuthResponseDTO(String xmlResponse, String uuid, Boolean husband, String relativeName, Boolean isRelativeAadhaarVerified) {
//        this.xmlResponse = xmlResponse;
//        this.uuid = uuid;
//        this.husband = husband;
//        this.relativeName = relativeName;
//        this.isRelativeAadhaarVerified = isRelativeAadhaarVerified;
//    }

    private String xmlResponse;
    private String responseCode;
    private String responseMsg;
    private String uuid;
    private Boolean husband;
    private String relativeName;
    private Boolean isRelativeAadhaarVerified;
    private transient boolean isAlreadyVerified;
    private Boolean isCastFormSubmitted;

    public AadhaarAuthResponseDTO(String auaResponse, String uuid, boolean husbandExists, String relativeName, boolean isRelativeAadhaarVerified, boolean alreadyAadhaarVerified, boolean isCastFormSubmitted) {
        this.xmlResponse = xmlResponse;
        this.uuid = uuid;
        this.husband = husband;
        this.relativeName = relativeName;
        this.isRelativeAadhaarVerified = isRelativeAadhaarVerified;
        this.isAlreadyVerified = isAlreadyVerified;
        this.isCastFormSubmitted = isCastFormSubmitted;
    }

    // Manually add this getter
   // public Boolean getIsRelativeAadhaarVerified() {
       // return isRelativeAadhaarVerified;
    }


