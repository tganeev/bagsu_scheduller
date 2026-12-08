package com.wol.backend.repository;

import com.wol.backend.entity.Group;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroupRepository extends JpaRepository<Group, UUID> {
    List<Group> findAllByOrderByNameAsc();

    Optional<Group> findByName(String name);

    List<Group> findByFacultyOrderByNameAsc(String faculty);

    List<Group> findByCourseOrderByNameAsc(Integer course);

    List<Group> findByFacultyAndCourseOrderByNameAsc(String faculty, Integer course);
}
