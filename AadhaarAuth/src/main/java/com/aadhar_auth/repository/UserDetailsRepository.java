package com.aadhar_auth.repository;

import com.aadhar_auth.domain.UserDetails;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserDetailsRepository extends JpaRepository<UserDetails,Long> {
    @Query(value = "SELECT COUNT(*) FROM ladlibehan.applications WHERE aadharNumber = :aadhaarNo", nativeQuery = true)
    public Long countByAadhaarNo(@Param("aadhaarNo") String aadhaarNo);


    @Query(value = "SELECT COUNT(*) FROM ladlibehan.captchas WHERE captcha = :captcha", nativeQuery = true)
    public Long countByCaptcha(@Param("captcha") String captcha);

    @Query(value = "SELECT CASE WHEN COUNT(*) > 0 THEN true ELSE false END FROM ladlibehan.applications WHERE aadharNumber = :aadhaarNo AND verifiedAt IS NOT NULL", nativeQuery = true)
    Boolean isAadhaarVerified(@Param("aadhaarNo") String aadhaarNo);

}
