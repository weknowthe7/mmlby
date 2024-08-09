package com.aadhar_auth.exceptions;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

public class TooManyRequestsException extends RuntimeException {

    public TooManyRequestsException(){}

    public TooManyRequestsException(String message) {
        super(message);
    }
}

