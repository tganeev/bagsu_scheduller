package com.wol.backend.repository;

import com.wol.backend.entity.TeacherSubject;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TeacherSubjectRepository extends JpaRepository<TeacherSubject, UUID> {
    List<TeacherSubject> findByTeacherId(UUID teacherId);
    List<TeacherSubject> findBySubjectIdIn(Collection<UUID> subjectIds);
    boolean existsByTeacherIdAndSubjectId(UUID teacherId, UUID subjectId);
    void deleteByTeacherIdIn(Collection<UUID> teacherIds);
    void deleteBySubjectIdIn(Collection<UUID> subjectIds);
}
