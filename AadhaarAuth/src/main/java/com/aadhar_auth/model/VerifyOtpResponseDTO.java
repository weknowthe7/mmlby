package com.aadhar_auth.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class VerifyOtpResponseDTO {
    private String xmlResponse;
    private String uuid;
    private Boolean husband;
}
