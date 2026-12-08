package com.wol.backend.service;

import com.wol.backend.dto.AuthResponse;
import com.wol.backend.dto.LoginRequest;
import com.wol.backend.dto.RegisterRequest;
import com.wol.backend.entity.User;
import com.wol.backend.entity.UserRole;
import com.wol.backend.repository.UserRepository;
import com.wol.backend.security.JwtService;
import com.wol.backend.service.RbacService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RbacService rbacService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, RbacService rbacService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.rbacService = rbacService;
    }

    public AuthResponse register(RegisterRequest request) {
        if (userRepository.findByEmail(request.email()).isPresent()) {
            throw new RuntimeException("User with this email already exists");
        }

        if (request.role() == UserRole.ADMIN
                || request.role() == UserRole.DEAN
                || request.role() == UserRole.SCHEDULER
                || request.role() == UserRole.TEACHER) {
            throw new RuntimeException("Cannot register with a privileged role");
        }

        User user = new User();
        user.setName(request.name());
        user.setEmail(request.email());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(request.role() == null ? UserRole.PEER : request.role());
        rbacService.assignRoleInfoIfPossible(user);
        if (user.getRole() == UserRole.TEACHER) {
            rbacService.assignTeacherIfPossible(user);
        }

        userRepository.save(user);
        return response(user);
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new RuntimeException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new RuntimeException("Invalid email or password");
        }

        return response(user);
    }

    private AuthResponse response(User user) {
        String token = jwtService.generateToken(user.getEmail());
        return new AuthResponse(
                token,
                user.getEmail(),
                user.getName(),
                user.getRole().name(),
                rbacService.permissionsFor(user),
                user.getTeacher() == null ? null : user.getTeacher().getId()
        );
    }
}