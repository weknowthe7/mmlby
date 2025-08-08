package com.aadhar_auth.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AadhaarUserInfoDTO {

    private String name;
    private String dob;
    private String gender;
    private String co;
    private String district;
    private String pincode;
    private String address;
    private String referenceNumber;
}
