package com.wol.backend.repository;

import com.wol.backend.entity.JointLecture;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface JointLectureRepository extends JpaRepository<JointLecture, UUID> {
}
