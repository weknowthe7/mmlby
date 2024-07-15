package com.aadhar_auth.service.response;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import lombok.Data;

@JacksonXmlRootElement(localName = "KuaRes")
@Data
public class KuaRes {

    @JacksonXmlProperty(isAttribute = true)
    private String ret;

    @JacksonXmlProperty(isAttribute = true)
    private String code;

    @JacksonXmlProperty(isAttribute = true)
    private String txn;

    @JacksonXmlProperty(isAttribute = true)
    private String ttl;

    @JacksonXmlProperty(isAttribute = true)
    private String ts;

    @JacksonXmlProperty(isAttribute = true)
    private String err;

    private String Rar;

    private UidData uidData;

}

