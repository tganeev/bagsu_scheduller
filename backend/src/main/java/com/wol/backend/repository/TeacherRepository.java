package com.wol.backend.repository;

import com.wol.backend.entity.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TeacherRepository extends JpaRepository<Teacher, UUID> {
    Optional<Teacher> findByLastNameAndFirstName(String lastName, String firstName);
}
