package com.wol.backend.controller;

import com.wol.backend.dto.TeacherSubjectRequest;
import com.wol.backend.entity.Subject;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.TeacherSubject;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.SubjectRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.TeacherSubjectRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/teacher-subjects")
public class TeacherSubjectController {

    private final TeacherSubjectRepository teacherSubjectRepository;
    private final TeacherRepository teacherRepository;
    private final SubjectRepository subjectRepository;

    public TeacherSubjectController(TeacherSubjectRepository teacherSubjectRepository,
                                    TeacherRepository teacherRepository,
                                    SubjectRepository subjectRepository) {
        this.teacherSubjectRepository = teacherSubjectRepository;
        this.teacherRepository = teacherRepository;
        this.subjectRepository = subjectRepository;
    }

    @GetMapping
    public List<TeacherSubject> list(@RequestParam(required = false) UUID teacherId) {
        if (teacherId != null) {
            return teacherSubjectRepository.findByTeacherId(teacherId);
        }
        return teacherSubjectRepository.findAll();
    }

    @PostMapping
    public TeacherSubject create(@RequestBody TeacherSubjectRequest request) {
        if (request.teacherId() == null || request.subjectId() == null) {
            throw new IllegalArgumentException("teacherId and subjectId are required");
        }
        if (teacherSubjectRepository.existsByTeacherIdAndSubjectId(request.teacherId(), request.subjectId())) {
            return teacherSubjectRepository.findByTeacherId(request.teacherId()).stream()
                    .filter(item -> item.getSubject() != null && request.subjectId().equals(item.getSubject().getId()))
                    .findFirst()
                    .orElseThrow();
        }
        Teacher teacher = teacherRepository.findById(request.teacherId())
                .orElseThrow(() -> new NotFoundException("Teacher not found"));
        Subject subject = subjectRepository.findById(request.subjectId())
                .orElseThrow(() -> new NotFoundException("Subject not found"));
        TeacherSubject mapping = new TeacherSubject();
        mapping.setTeacher(teacher);
        mapping.setSubject(subject);
        return teacherSubjectRepository.save(mapping);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable UUID id) {
        if (!teacherSubjectRepository.existsById(id)) {
            throw new NotFoundException("Teacher-subject mapping not found");
        }
        teacherSubjectRepository.deleteById(id);
    }
}
