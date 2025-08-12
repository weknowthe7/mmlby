package com.aadhar_auth.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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
    private String uuid;
    private Boolean husband;
    private String relativeName;
    private Boolean isRelativeAadhaarVerified;
    private transient boolean isAlreadyVerified;
    private Boolean isCastFormSubmitted;

    // Manually add this getter
   // public Boolean getIsRelativeAadhaarVerified() {
       // return isRelativeAadhaarVerified;
    }


