package com.aadhar_auth.service.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

@Data
@JsonInclude(value = JsonInclude.Include.NON_NULL)
public class UidDataResponseDTO {

    private String ret;
    private String uid;
    private String name;
    private String dob;
    private String gender;
    private String co;
    private String vtc;
    private String dist;
    private String state;
    private String pc;
    private String po;
    private String lDataLang;
    private String lDataName;
    private String lDataCo;
    private String lDataVtc;
    private String lDataDist;
    private String lDataState;
    private String lDataPc;
    private String lDataPo;
    private String lDataSubDis;
    private String lDataStreet;
    private String lDataHouse;
    private String lDataLc;
    private String lDataLm;
    private String pht;
    private String subdist;
    private String house;
    private String lc;
    private String lm;
    private String email;
    private String phone;
    private Integer status;



}
