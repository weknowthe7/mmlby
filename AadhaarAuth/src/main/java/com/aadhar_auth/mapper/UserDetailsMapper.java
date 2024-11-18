package com.aadhar_auth.mapper;

import com.aadhar_auth.domain.UserDetails;
import com.aadhar_auth.model.request.SentOtpRequest;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface UserDetailsMapper {
    public UserDetails toEntity(SentOtpRequest sentOtpRequest);
}
