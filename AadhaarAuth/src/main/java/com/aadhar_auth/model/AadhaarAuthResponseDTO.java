package com.aadhar_auth.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class AadhaarAuthResponseDTO {
    private String xmlResponse;
    private String uuid;
}
