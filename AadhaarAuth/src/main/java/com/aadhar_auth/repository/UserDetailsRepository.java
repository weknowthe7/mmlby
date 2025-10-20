package com.aadhar_auth.repository;

import com.aadhar_auth.domain.UserDetails;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;

@Repository
public interface UserDetailsRepository extends JpaRepository<UserDetails, Long> {

    @Query(value = "SELECT COUNT(*) FROM ladlibehan.applications WHERE aadhaarNumber = :aadhaarNo", nativeQuery = true)
    public Long countByAadhaarNo(@Param("aadhaarNo") String aadhaarNo);


    @Query(value = "SELECT COUNT(*) FROM ladlibehan.captchas WHERE captcha = :captcha", nativeQuery = true)
    public Long countByCaptcha(@Param("captcha") String captcha);

    @Query(
            value = """
                    SELECT 
                      CASE 
                        WHEN EXISTS (
                          SELECT 1
                          FROM ladlibehan.applications
                          WHERE aadhaarNumber = :aadhaarNumber
                            AND aadhaarVerifiedAt IS NOT NULL
                            AND aadhaarVerifiedAt >= CURDATE() - INTERVAL 1 YEAR
                        )
                        THEN TRUE
                        ELSE FALSE
                      END
                    """,
            nativeQuery = true
    )
    Long isVerifiedWithinLastYear(@Param("aadhaarNumber") String aadhaarNumber);

    @Query(value = "SELECT COUNT(*) FROM ladlibehan.applications WHERE uuid = :uuid", nativeQuery = true)
    Long countByUuid(@Param("uuid") String uuid);

    @Query(value = "SELECT uuid FROM ladlibehan.applications WHERE aadhaarNumber = :aadhaarNumber", nativeQuery = true)
    String findUuidByAadhaarNumber(@Param("aadhaarNumber") String aadhaarNumber);


    @Transactional
    @Modifying
    @Query(value = "UPDATE ladlibehan.applications SET relativeAadhaarNumber = :relativeAadhaarNumber WHERE uuid = :uuid", nativeQuery = true)
    int setRelativeAadhaarNumber(@Param("uuid") String uuid, @Param("relativeAadhaarNumber") String relativeAadhaarNumber);

    @Query(value = "SELECT husband FROM ladlibehan.applications WHERE uuid = :uuid", nativeQuery = true)
    Boolean doesHusbandExist(@Param("uuid") String uuid);

    @Query(value = "SELECT relativeName FROM ladlibehan.applications WHERE uuid = :uuid", nativeQuery = true)
    String findRelativeNameByUuid(@Param("uuid") String uuid);

    @Query(value = "SELECT relativeAadhaarVerifiedAt FROM ladlibehan.applications WHERE uuid = :uuid", nativeQuery = true)
    Timestamp findRelativeAadhaarVerifiedAt(@Param("uuid") String uuid);

    @Query(value = "SELECT cast FROM ladlibehan.applications WHERE uuid = :uuid", nativeQuery = true)
    String findCastByUuid(@Param("uuid") String uuid);

    @Query(value = "SELECT aadhaarNumber FROM ladlibehan.applications WHERE uuid = :uuid", nativeQuery = true)
    String findApplicantAadhaarByUuid(@Param("uuid") String uuid);


    @Transactional
    @Modifying
    @Query(value = "UPDATE ladlibehan.applications SET aadhaarName = :aadhaarName, aadhaarDob = STR_TO_DATE(:aadhaarDob,'%d-%m-%Y'), aadhaarGender = :aadhaarGender, aadhaarDistrict = :aadhaarDistrict, aadhaarPincode = :aadhaarPincode, aadhaarAddress = :aadhaarAddress, aadharCO = :aadharCO, aadharRefNumber = :aadharRefNumber, aadhaarVerifiedAt =:aadhaarVerifiedAt WHERE uuid = :uuid", nativeQuery = true)
    int setAadhaarUserInfo(@Param("uuid") String uuid, @Param("aadhaarName") String aadhaarName, @Param("aadhaarDob") String aadhaarDob, @Param("aadhaarGender") String aadhaarGender,
                           @Param("aadhaarDistrict") String aadhaarDistrict, @Param("aadhaarPincode") String aadhaarPincode, @Param("aadhaarAddress") String aadhaarAddress, @Param("aadharCO") String aadharCO, @Param("aadharRefNumber") String aadharRefNumber,
                           @Param("aadhaarVerifiedAt") Timestamp aadhaarVerifiedAt);

    @Transactional
    @Modifying
    @Query(value = "UPDATE ladlibehan.applications SET aadhaarRelativeName = :aadhaarRelativeName, aadhaarRelativeDob = STR_TO_DATE(:aadhaarRelativeDob,'%d-%m-%Y'), aadhaarRelativeGender = :aadhaarRelativeGender, aadhaarRelativeDistrict = :aadhaarRelativeDistrict, aadhaarRelativePincode = :aadhaarRelativePincode, aadhaarRelativeAddress = :aadhaarRelativeAddress, relativeAadhaarRefNumber = :relativeAadhaarRefNumber, relativeAadhaarVerifiedAt = :relativeAadhaarVerifiedAt  WHERE uuid = :uuid", nativeQuery = true)
    int setRelativeAadhaarUserInfo(@Param("uuid") String uuid, @Param("aadhaarRelativeName") String aadhaarRelativeName, @Param("aadhaarRelativeDob") String aadhaarRelativeDob,
                                   @Param("aadhaarRelativeGender") String aadhaarRelativeGender, @Param("aadhaarRelativeDistrict") String aadhaarRelativeDistrict, @Param("aadhaarRelativePincode") String aadhaarRelativePincode, @Param("aadhaarRelativeAddress") String aadhaarRelativeAddress,
                                   @Param("relativeAadhaarRefNumber") String relativeAadhaarRefNumber, @Param("relativeAadhaarVerifiedAt") Timestamp relativeAadhaarVerifiedAt);

    @Transactional
    @Modifying
    @Query(value = "UPDATE ladlibehan.applications SET uuid = :txn WHERE aadhaarNumber = :aadhaarNumber", nativeQuery = true)
    int setTxnAsUuidForAadhaarNumber(@Param("txn") String txn, @Param("aadhaarNumber") String aadhaarNumber);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM ladlibehan.captchas WHERE captcha = :captcha)", nativeQuery = true)
    boolean existsByCaptcha(@Param("captcha") String captcha);
}
