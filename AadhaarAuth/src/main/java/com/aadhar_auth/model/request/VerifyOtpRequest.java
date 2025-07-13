package com.aadhar_auth.model.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VerifyOtpRequest {
    @NotEmpty
    private String aadhaar;

    @NotEmpty
    private String otp;

    @NotNull
    private Boolean isDependent;

    private String uuid;
}
