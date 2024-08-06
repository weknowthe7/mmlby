package com.aadhar_auth.service.response;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import lombok.Data;

@Data
@JacksonXmlRootElement(localName = "AuthRes")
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

    @JacksonXmlProperty(localName = "OtpErrorCode")
    private String OtpErrorCode;

    @JacksonXmlProperty(localName = "tranNo")
    private String tranNo;

    // This will hold the namespace value
    private String xmlns;

    

      @JacksonXmlProperty(localName = "url")
    private String urlSent;

    // xmlns:ns2
}
