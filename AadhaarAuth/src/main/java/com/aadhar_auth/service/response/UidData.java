package com.aadhar_auth.service.response;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import jakarta.xml.bind.annotation.XmlAttribute;
import lombok.Data;

@Data
@JacksonXmlRootElement(localName = "UidData")
public class UidData {
    //    @JacksonXmlProperty(isAttribute = true)
//    private String uid;
    @XmlAttribute
    private String uid;
    @JacksonXmlProperty(isAttribute = true, localName = "Poi")
    private Poi poi;
    @JacksonXmlProperty(isAttribute = true, localName = "Poa")
    private Poa poa;
    @JacksonXmlProperty(isAttribute = true, localName = "LData")
    private LData lData;
    @JacksonXmlProperty(isAttribute = true, localName = "Pht")
    private String pht;
}
