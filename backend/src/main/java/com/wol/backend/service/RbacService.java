package com.wol.backend.service;

import com.wol.backend.dto.rbac.PermissionItem;
import com.wol.backend.dto.rbac.RolePermissionsRequest;
import com.wol.backend.dto.rbac.RolePermissionsResponse;
import com.wol.backend.dto.rbac.RoleSummary;
import com.wol.backend.dto.rbac.UserRequest;
import com.wol.backend.dto.rbac.UserSummary;
import com.wol.backend.entity.Role;
import com.wol.backend.entity.RoleAccess;
import com.wol.backend.entity.SystemSection;
import com.wol.backend.entity.Teacher;
import com.wol.backend.entity.User;
import com.wol.backend.entity.UserRole;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.RoleAccessRepository;
import com.wol.backend.repository.RoleRepository;
import com.wol.backend.repository.TeacherRepository;
import com.wol.backend.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class RbacService {

    private static final Set<SystemSection> ALL_SECTIONS = EnumSet.allOf(SystemSection.class);

    private static final Map<String, RoleDefinition> DEFAULT_ROLES = defaultRoles();

    private final RoleRepository roleRepository;
    private final RoleAccessRepository roleAccessRepository;
    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final PasswordEncoder passwordEncoder;

    public RbacService(RoleRepository roleRepository,
                       RoleAccessRepository roleAccessRepository,
                       UserRepository userRepository,
                       TeacherRepository teacherRepository,
                       PasswordEncoder passwordEncoder) {
        this.roleRepository = roleRepository;
        this.roleAccessRepository = roleAccessRepository;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void ensureDefaults() {
        for (Map.Entry<String, RoleDefinition> entry : DEFAULT_ROLES.entrySet()) {
            Role role = roleRepository.findByCode(entry.getKey()).orElseGet(() -> {
                Role created = new Role();
                created.setCode(entry.getKey());
                created.setName(entry.getValue().name());
                created.setBuiltIn(true);
                return roleRepository.save(created);
            });
            Map<SystemSection, RoleAccess> existing = new EnumMap<>(SystemSection.class);
            for (RoleAccess item : roleAccessRepository.findByRoleId(role.getId())) {
                existing.put(item.getSection(), item);
            }
            List<RoleAccess> toSave = new ArrayList<>();
            for (SystemSection section : SystemSection.values()) {
                RoleAccess access = existing.get(section);
                if (access == null) {
                    access = new RoleAccess();
                    access.setRole(role);
                    access.setSection(section);
                    access.setHasAccess(entry.getValue().sections().contains(section));
                    toSave.add(access);
                }
            }
            if (!toSave.isEmpty()) {
                roleAccessRepository.saveAll(toSave);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<String> permissionsFor(User user) {
        String code = user.getRole() == null ? "" : user.getRole().name();
        if ("ADMIN".equals(code)) {
            return ALL_SECTIONS.stream().map(Enum::name).toList();
        }
        return roleRepository.findByCode(code)
                .map(role -> roleAccessRepository.findByRoleId(role.getId()).stream()
                        .filter(RoleAccess::isHasAccess)
                        .map(RoleAccess::getSection)
                        .sorted()
                        .map(Enum::name)
                        .toList())
                .orElseGet(List::of);
    }

    @Transactional
    public void assignRoleInfoIfPossible(User user) {
        if (user.getRole() == null) return;
        roleRepository.findByCode(user.getRole().name()).ifPresent(user::setRoleInfo);
    }

    @Transactional
    public void assignTeacherIfPossible(User user) {
        if (user.getTeacher() != null) return;
        teacherRepository.findAll().stream()
                .filter(teacher -> matchesName(teacher, user.getName()))
                .findFirst()
                .ifPresent(user::setTeacher);
    }

    @Transactional(readOnly = true)
    public List<RoleSummary> listRoles() {
        return roleRepository.findAllByOrderByCodeAsc().stream()
                .map(role -> new RoleSummary(role.getId(), role.getCode(), role.getName(), role.isBuiltIn()))
                .toList();
    }

    @Transactional(readOnly = true)
    public RolePermissionsResponse getPermissions(UUID roleId) {
        Role role = findRole(roleId);
        Map<SystemSection, Boolean> access = new EnumMap<>(SystemSection.class);
        if ("ADMIN".equals(role.getCode())) {
            for (SystemSection section : SystemSection.values()) {
                access.put(section, true);
            }
        } else {
            for (RoleAccess item : roleAccessRepository.findByRoleId(roleId)) {
                access.put(item.getSection(), item.isHasAccess());
            }
        }
        List<PermissionItem> items = new ArrayList<>();
        for (SystemSection section : SystemSection.values()) {
            items.add(new PermissionItem(section.name(), section.getLabel(),
                    access.getOrDefault(section, false)));
        }
        return new RolePermissionsResponse(role.getId(), role.getCode(), role.getName(), items);
    }

    @Transactional
    public RolePermissionsResponse updatePermissions(UUID roleId, RolePermissionsRequest request) {
        Role role = findRole(roleId);
        if ("ADMIN".equals(role.getCode())) {
            throw new IllegalArgumentException("Права администратора изменить нельзя");
        }
        Map<SystemSection, RoleAccess> existing = new LinkedHashMap<>();
        for (RoleAccess item : roleAccessRepository.findByRoleId(roleId)) {
            existing.put(item.getSection(), item);
        }
        if (request != null && request.permissions() != null) {
            for (RolePermissionsRequest.PermissionUpdate update : request.permissions()) {
                if (update == null || update.sectionCode() == null) continue;
                SystemSection section;
                try {
                    section = SystemSection.valueOf(update.sectionCode());
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Неизвестный раздел: " + update.sectionCode());
                }
                RoleAccess access = existing.computeIfAbsent(section, key -> {
                    RoleAccess created = new RoleAccess();
                    created.setRole(role);
                    created.setSection(key);
                    return created;
                });
                boolean hasAccess = update.hasAccess();
                if (section == SystemSection.SETTINGS) {
                    hasAccess = false;
                }
                access.setHasAccess(hasAccess);
                roleAccessRepository.save(access);
            }
        }
        return getPermissions(roleId);
    }

    @Transactional(readOnly = true)
    public List<UserSummary> listUsers() {
        return userRepository.findAllByOrderByNameAsc().stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional
    public UserSummary createUser(UserRequest request) {
        String login = required(request.login(), "Укажите логин");
        String fullName = required(request.fullName(), "Укажите ФИО");
        if (request.password() == null || request.password().isBlank()) {
            throw new IllegalArgumentException("Укажите пароль");
        }
        if (userRepository.findByEmail(login).isPresent()) {
            throw new IllegalArgumentException("Пользователь с таким логином уже существует");
        }
        Role role = requireRole(request.role());
        UserRole userRole = UserRole.valueOf(role.getCode());

        User user = new User();
        user.setEmail(login);
        user.setName(fullName);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(userRole);
        user.setRoleInfo(role);
        user.setTeacher(resolveTeacher(request.teacherId(), userRole, null, fullName));
        return toSummary(userRepository.save(user));
    }

    @Transactional
    public UserSummary updateUser(UUID id, UserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
        String login = required(request.login(), "Укажите логин");
        String fullName = required(request.fullName(), "Укажите ФИО");
        userRepository.findByEmail(login)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("Пользователь с таким логином уже существует");
                });
        Role role = requireRole(request.role());
        UserRole userRole = UserRole.valueOf(role.getCode());

        user.setEmail(login);
        user.setName(fullName);
        user.setRole(userRole);
        user.setRoleInfo(role);
        if (request.password() != null && !request.password().isBlank()) {
            user.setPassword(passwordEncoder.encode(request.password()));
        }
        user.setTeacher(resolveTeacher(request.teacherId(), userRole, user.getTeacher(), fullName));
        return toSummary(userRepository.save(user));
    }

    private Teacher resolveTeacher(UUID teacherId, UserRole role, Teacher current, String fullName) {
        if (role != UserRole.TEACHER) {
            return null;
        }
        if (teacherId != null) {
            return teacherRepository.findById(teacherId)
                    .orElseThrow(() -> new NotFoundException("Преподаватель не найден"));
        }
        if (current != null) {
            return current;
        }
        return teacherRepository.findAll().stream()
                .filter(teacher -> matchesName(teacher, fullName))
                .findFirst()
                .orElse(null);
    }

    private boolean matchesName(Teacher teacher, String name) {
        String normalized = normalize(name);
        if (normalized.isEmpty()) return false;
        String full = normalize(teacherFullName(teacher));
        if (full.equals(normalized)) return true;
        String last = normalize(teacher.getLastName());
        String first = normalize(teacher.getFirstName());
        return !last.isEmpty() && !first.isEmpty()
                && normalized.contains(last) && normalized.contains(first);
    }

    private Role requireRole(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Укажите роль");
        }
        Role role = roleRepository.findByCode(code.trim())
                .orElseThrow(() -> new IllegalArgumentException("Роль не найдена"));
        try {
            UserRole.valueOf(role.getCode());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Роль не поддерживается");
        }
        return role;
    }

    private Role findRole(UUID roleId) {
        return roleRepository.findById(roleId)
                .orElseThrow(() -> new NotFoundException("Роль не найдена"));
    }

    private UserSummary toSummary(User user) {
        String code = user.getRole() == null ? "PEER" : user.getRole().name();
        Role role = user.getRoleInfo();
        if (role == null) {
            role = roleRepository.findByCode(code).orElse(null);
        }
        Teacher teacher = user.getTeacher();
        return new UserSummary(
                user.getId(),
                user.getEmail(),
                user.getName(),
                code,
                role == null ? code : role.getName(),
                teacher == null ? null : teacher.getId(),
                teacher == null ? null : teacherFullName(teacher)
        );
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

    private String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static Map<String, RoleDefinition> defaultRoles() {
        Map<String, RoleDefinition> roles = new LinkedHashMap<>();
        roles.put("ADMIN", new RoleDefinition("Администратор", ALL_SECTIONS));
        roles.put("SCHEDULER", new RoleDefinition("Диспетчер", EnumSet.of(
                SystemSection.DASHBOARD,
                SystemSection.TEACHERS,
                SystemSection.GROUPS,
                SystemSection.SUBJECTS,
                SystemSection.ROOMS,
                SystemSection.TIME_SLOTS,
                SystemSection.CURRICULUM,
                SystemSection.ACADEMIC_CALENDAR,
                SystemSection.GENERATOR,
                SystemSection.AI_ASSISTANT,
                SystemSection.SCHEDULE_BUILDER,
                SystemSection.VERSION_MANAGEMENT,
                SystemSection.SCHEDULE_GRAPH
        )));
        roles.put("DEAN", new RoleDefinition("Декан", EnumSet.of(
                SystemSection.DASHBOARD,
                SystemSection.GROUPS,
                SystemSection.CURRICULUM,
                SystemSection.ACADEMIC_CALENDAR,
                SystemSection.WORKLOAD
        )));
        roles.put("TEACHER", new RoleDefinition("Преподаватель", EnumSet.of(
                SystemSection.TEACHER_DASHBOARD
        )));
        return roles;
    }

    private record RoleDefinition(String name, Set<SystemSection> sections) {
    }
}
