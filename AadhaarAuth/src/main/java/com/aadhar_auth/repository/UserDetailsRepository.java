package com.aadhar_auth.repository;

import com.aadhar_auth.domain.UserDetails;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserDetailsRepository extends JpaRepository<UserDetails, Long> {
    @Query(value = "SELECT COUNT(*) FROM ladakibahin.combined_aadhar WHERE aadharNumber = :aadhaarNo", nativeQuery = true)
    public Long countByAadhaarNo(@Param("aadhaarNo") String aadhaarNo);


    @Query(value = "SELECT COUNT(*) FROM ladakibahin.captchas WHERE captcha = :captcha", nativeQuery = true)
    public Long countByCaptcha(@Param("captcha") String captcha);

    @Query(
            value = """
                    SELECT 
                      CASE 
                        WHEN EXISTS (
                          SELECT 1
                          FROM ladakibahin.combined_aadhar
                          WHERE aadharNumber = :aadhaarNumber
                            AND verifiedAt IS NOT NULL
                            AND verifiedAt >= CURDATE() - INTERVAL 1 YEAR
                        )
                        THEN TRUE
                        ELSE FALSE
                      END
                    """,
            nativeQuery = true
    )
    Long isVerifiedWithinLastYear(@Param("aadhaarNumber") String aadhaarNumber);
}
