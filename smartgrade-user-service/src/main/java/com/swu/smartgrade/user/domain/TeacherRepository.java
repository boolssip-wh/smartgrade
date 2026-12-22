package com.swu.smartgrade.user.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TeacherRepository extends JpaRepository<Teacher, Long> {
    Optional<Teacher> findByAccount(String account);

    boolean existsByEmail(String email);
}
