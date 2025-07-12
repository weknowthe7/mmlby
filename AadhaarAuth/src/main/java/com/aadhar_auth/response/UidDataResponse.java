package com.aadhar_auth.response;

public class UidDataResponse {

    private String uid;

    // Getters and setters
    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    @Override
    public String toString() {
        return "UidDataResponse{" +
                "uid='" + uid + '\'' +
                '}';
    }
}
