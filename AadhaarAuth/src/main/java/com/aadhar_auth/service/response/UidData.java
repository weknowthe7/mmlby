package com.aadhar_auth.service.response;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import lombok.Data;

@Data
public class UidData {

    @JacksonXmlProperty(isAttribute = true)
    private String uid;

    private Poi poi;
    private Poa poa;
    private LData lData;
    private String pht;

}
