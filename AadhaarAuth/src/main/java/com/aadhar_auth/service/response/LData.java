package com.aadhar_auth.service.response;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import lombok.Data;

@Data
@JacksonXmlRootElement(localName = "LData")
public class LData {
    @JacksonXmlProperty(isAttribute = true)
    private String lang;
    @JacksonXmlProperty(isAttribute = true)
    private String name;
    @JacksonXmlProperty(isAttribute = true)
    private String co;
    @JacksonXmlProperty(isAttribute = true)
    private String vtc;
    @JacksonXmlProperty(isAttribute = true)
    private String dist;
    @JacksonXmlProperty(isAttribute = true)
    private String state;
    @JacksonXmlProperty(isAttribute = true)
    private String subdist;
    @JacksonXmlProperty(isAttribute = true)
    private String street;
    @JacksonXmlProperty(isAttribute = true)
    private String house;
    @JacksonXmlProperty(isAttribute = true)
    private String pc;
    @JacksonXmlProperty(isAttribute = true)
    private String po;
    @JacksonXmlProperty(isAttribute = true)
    private String lc;
    @JacksonXmlProperty(isAttribute = true)
    private String lm;

}
