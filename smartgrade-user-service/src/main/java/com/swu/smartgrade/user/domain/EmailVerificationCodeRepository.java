package com.swu.smartgrade.user.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmailVerificationCodeRepository extends JpaRepository<EmailVerificationCode, String> {
    List<EmailVerificationCode> findByEmailAndPurposeAndTargetAccountAndUsedFalseOrderByCreatedAtDesc(
            String email, String purpose, String targetAccount);

    List<EmailVerificationCode> findByEmailAndTargetAccountAndUsedFalseOrderByCreatedAtDesc(
            String email, String targetAccount);

    Optional<EmailVerificationCode> findTopByEmailAndPurposeAndTargetAccountOrderByCreatedAtDesc(
            String email, String purpose, String targetAccount);
}
