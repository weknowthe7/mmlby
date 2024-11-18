package com.aadhar_auth.exception;

public class ResourceAlreadyExists extends RuntimeException{
    public ResourceAlreadyExists(){

    }
    public ResourceAlreadyExists(String message)
    {
        super(message);
    }
}
