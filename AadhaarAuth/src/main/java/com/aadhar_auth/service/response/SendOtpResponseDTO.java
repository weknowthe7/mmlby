package com.aadhar_auth.service.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class SendOtpResponseDTO {

    @JacksonXmlProperty(localName = "DeviceId")
    private String deviceId;

    @JacksonXmlProperty(localName = "SubAUAtransId")
    private String subAUAtransId;

    @JacksonXmlProperty(localName = "ResponseMsg")
    private String responseMsg;

    @JacksonXmlProperty(localName = "ResponseCode")
    private String responseCode;

    @JacksonXmlProperty(localName = "ResponseTs")
    private String responseTs;

    @JacksonXmlProperty(localName = "OtpRet")
    private String otpRet;

    private String uuid;

    private String errCode;

    private String errRemark;

    private Boolean doesHusbandExist;

    private String relativeName;

    private Boolean isRelativeAadhaarVerified;

    private Boolean isCastFormSubmitted;
}


