package com.aadhar_auth.service.response;

import lombok.Data;
import org.springframework.http.HttpStatus;

@Data
public class ApiResponse {

    private Boolean success;
    private HttpStatus status;
    private String message;
    private Object data;
}
