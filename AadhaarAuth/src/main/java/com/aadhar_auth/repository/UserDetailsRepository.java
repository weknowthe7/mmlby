package com.aadhar_auth.repository;

import com.aadhar_auth.domain.UserDetails;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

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

    @Modifying
    @Query(value = "UPDATE ladlibehan.applications SET relativeAadhaarNumber = :relativeAadhaarNumber WHERE uuid = :uuid", nativeQuery = true)
    int setRelativeAadhaarNumber(@Param("uuid") String uuid, @Param("relativeAadhaarNumber") String relativeAadhaarNumber);

    @Query(value = "SELECT husband FROM ladlibehan.applications WHERE uuid = :uuid", nativeQuery = true)
    Boolean doesHusbandExist(@Param("uuid") String uuid);

    @Modifying
    @Query(value = "UPDATE ladlibehan.applications SET aadhaarVerifiedAt = :aadhaarVerifiedAt WHERE uuid = :uuid", nativeQuery = true)
    int setAadhaarVerifiedAt(@Param("uuid") String uuid, @Param("aadhaarVerifiedAt") Timestamp aadhaarVerifiedAt);

    @Modifying
    @Query(value = "UPDATE ladlibehan.applications SET relativeAadhaarRefNumber = :relativeAadhaarRefNumber, relativeAadhaarVerifiedAt = :relativeAadhaarVerifiedAt WHERE uuid = :uuid", nativeQuery = true)
    int setRelativeAadhaarReferenceNumber(@Param("uuid") String uuid, @Param("relativeAadhaarRefNumber") String relativeAadhaarRefNumber,
                                          @Param("relativeAadhaarVerifiedAt") Timestamp relativeAadhaarVerifiedAt);
}
