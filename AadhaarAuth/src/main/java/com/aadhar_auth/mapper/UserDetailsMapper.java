package com.aadhar_auth.mapper;

import com.aadhar_auth.domain.UserDetails;
import com.aadhar_auth.model.request.SentOtpRequest;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring",unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserDetailsMapper {
     // Explicitly ignore id and ipAddress
     @Mapping(target = "id", ignore = true)
     @Mapping(target = "ipAddress", ignore = true)
     UserDetails toEntity(SentOtpRequest sentOtpRequest);
}
