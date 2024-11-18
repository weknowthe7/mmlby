package com.aadhar_auth.service.response;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import lombok.Data;

@JacksonXmlRootElement(localName = "KuaRes")
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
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

    @JacksonXmlProperty(localName = "Rar" , isAttribute = true)
    private String rar;

    @JacksonXmlProperty(localName = "UidData" , isAttribute = true)
    private UidData uidData;

}

