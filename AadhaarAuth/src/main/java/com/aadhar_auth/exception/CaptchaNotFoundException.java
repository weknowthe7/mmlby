package com.aadhar_auth.exception;

public class CaptchaNotFoundException extends RuntimeException {
    public CaptchaNotFoundException() {
    }

    public CaptchaNotFoundException(String message) {
        super(message);
    }
}
