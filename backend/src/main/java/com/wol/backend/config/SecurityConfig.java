package com.wol.backend.config;

import com.wol.backend.security.JwtAuthFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
public class SecurityConfig {

    private final CorsConfigurationSource corsConfigurationSource;
    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(CorsConfigurationSource corsConfigurationSource, JwtAuthFilter jwtAuthFilter) {
        this.corsConfigurationSource = corsConfigurationSource;
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/**", "/api/health").permitAll()
                        .requestMatchers("/api/public/bot/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/schedule/**",
                                "/api/public/schedule-settings",
                                "/api/public/schedule/pdf",
                                "/api/groups/**",
                                "/api/teachers/**",
                                "/api/subjects/**",
                                "/api/rooms/**",
                                "/api/time-slots/**",
                                "/api/slots/**").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/schedule/**",
                                "/api/groups/**",
                                "/api/teachers/**",
                                "/api/subjects/**",
                                "/api/rooms/**",
                                "/api/time-slots/**").hasAnyRole("ADMIN", "SCHEDULER")
                        .requestMatchers(HttpMethod.PUT,
                                "/api/schedule/**",
                                "/api/groups/**",
                                "/api/teachers/**",
                                "/api/subjects/**",
                                "/api/rooms/**",
                                "/api/time-slots/**").hasAnyRole("ADMIN", "SCHEDULER")
                        .requestMatchers(HttpMethod.DELETE,
                                "/api/schedule/**",
                                "/api/groups/**",
                                "/api/teachers/**",
                                "/api/subjects/**",
                                "/api/rooms/**",
                                "/api/time-slots/**").hasAnyRole("ADMIN", "SCHEDULER")
                        .requestMatchers("/api/teacher/**").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers("/api/admin/users/**", "/api/admin/roles/**", "/api/admin/public-schedule-settings/**").hasRole("ADMIN")
                        .requestMatchers("/api/admin/public-schedule-settings").hasRole("ADMIN")
                        .requestMatchers("/api/admin/conducted-schedule/**")
                                .hasAnyRole("ADMIN", "DEAN", "SCHEDULER")
                        .requestMatchers(HttpMethod.POST, "/api/admin/academic-calendars/**")
                                .hasAnyRole("ADMIN", "DEAN", "SCHEDULER")
                        .requestMatchers(HttpMethod.PUT, "/api/admin/academic-calendars/**")
                                .hasAnyRole("ADMIN", "DEAN", "SCHEDULER")
                        .requestMatchers(HttpMethod.DELETE, "/api/admin/academic-calendars/**")
                                .hasAnyRole("ADMIN", "DEAN", "SCHEDULER")
                        .requestMatchers(HttpMethod.GET, "/api/admin/**")
                                .hasAnyRole("ADMIN", "DEAN", "SCHEDULER")
                        .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "SCHEDULER")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}