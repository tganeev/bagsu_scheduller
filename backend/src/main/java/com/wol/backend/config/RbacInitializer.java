package com.wol.backend.config;

import com.wol.backend.entity.Role;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.User;
import com.wol.backend.entity.UserRole;
import com.wol.backend.repository.RoleRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.UserRepository;
import com.wol.backend.service.RbacService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class RbacInitializer implements ApplicationRunner {

    private final RbacService rbacService;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final PasswordEncoder passwordEncoder;

    public RbacInitializer(RbacService rbacService,
                           RoleRepository roleRepository,
                           UserRepository userRepository,
                           TeacherRepository teacherRepository,
                           PasswordEncoder passwordEncoder) {
        this.rbacService = rbacService;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        rbacService.ensureDefaults();
        linkExistingAdmin();

        createDemoUser("scheduler", "Диспетчер", "scheduler", UserRole.SCHEDULER, null);
        createDemoUser("dean", "Декан", "dean", UserRole.DEAN, null);

        Teacher teacher = teacherRepository.findByLastNameAndFirstName("Кондратьев", "Дмитрий")
                .orElseGet(() -> teacherRepository.findAll().stream().findFirst().orElse(null));
        String teacherName = teacher == null ? "Преподаватель" : teacherFullName(teacher);
        createDemoUser("teacher", teacherName, "teacher", UserRole.TEACHER, teacher);
    }

    private void linkExistingAdmin() {
        userRepository.findByEmail("admin").ifPresent(user -> {
            user.setRole(UserRole.ADMIN);
            roleRepository.findByCode("ADMIN").ifPresent(user::setRoleInfo);
            userRepository.save(user);
        });
    }

    private void createDemoUser(String login, String name, String password, UserRole role, Teacher teacher) {
        User user = userRepository.findByEmail(login).orElseGet(User::new);
        boolean isNew = user.getId() == null;
        user.setEmail(login);
        user.setName(name);
        user.setRole(role);
        Role roleInfo = roleRepository.findByCode(role.name()).orElse(null);
        user.setRoleInfo(roleInfo);
        if (teacher != null) {
            user.setTeacher(teacher);
        }
        if (isNew) {
            user.setPassword(passwordEncoder.encode(password));
            user.setTimezone("UTC");
        }
        userRepository.save(user);
    }

    private String teacherFullName(Teacher teacher) {
        StringBuilder builder = new StringBuilder();
        if (teacher.getLastName() != null) builder.append(teacher.getLastName());
        if (teacher.getFirstName() != null) {
            if (!builder.isEmpty()) builder.append(' ');
            builder.append(teacher.getFirstName());
        }
        if (teacher.getMiddleName() != null && !teacher.getMiddleName().isBlank()) {
            if (!builder.isEmpty()) builder.append(' ');
            builder.append(teacher.getMiddleName());
        }
        return builder.toString();
    }
}
