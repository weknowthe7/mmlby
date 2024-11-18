package com.aadhar_auth.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;

import java.util.HashMap;
import java.util.Map;

import static com.aadhar_auth.constant.AadharAuthConstant.FAILURE;

@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<APIErrorResponse> resourceNotFoundHandler(ResourceNotFoundException rex, WebRequest wr) {

        APIErrorResponse response = new APIErrorResponse();
        response.setMessage(rex.getMessage());
        response.setDescription(wr.getDescription(false));
        response.setStatus(FAILURE);
        return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<APIErrorResponse> handleValidationExceptions(MethodArgumentNotValidException methodArgumentNotValidException) {
        APIErrorResponse response = new APIErrorResponse();
        Map<String, String> errors = new HashMap<>();

        methodArgumentNotValidException.getBindingResult().getAllErrors().forEach((error) -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        response.setMessage(errors);
        response.setStatus(FAILURE);
        return ResponseEntity.badRequest().body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<APIErrorResponse> globalExceptionHandler(Exception ex, WebRequest wr) {
        APIErrorResponse response = new APIErrorResponse();
        response.setMessage(ex.getMessage());
        response.setDescription(wr.getDescription(false));
        response.setStatus(FAILURE);
        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);

    }
}