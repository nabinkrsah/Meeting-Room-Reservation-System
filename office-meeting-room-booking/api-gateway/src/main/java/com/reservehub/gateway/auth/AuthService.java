package com.reservehub.gateway.auth;

import com.reservehub.gateway.auth.dto.LoginRequest;
import com.reservehub.gateway.auth.dto.LoginResponse;
import com.reservehub.gateway.auth.dto.RegisterRequest;
import com.reservehub.gateway.auth.dto.UserProfile;
import com.reservehub.gateway.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        return issueTokenFor(user);
    }

    @Transactional
    public LoginResponse register(RegisterRequest request) {
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new EmailAlreadyRegisteredException("An account with this email already exists");
        }

        User user = User.builder()
                .id(UUID.randomUUID())
                .email(request.email().toLowerCase())
                .passwordHash(passwordEncoder.encode(request.password()))
                .name(request.name())
                .role("EMPLOYEE")
                .createdAt(Instant.now())
                .build();
        user = userRepository.save(user);

        return issueTokenFor(user);
    }

    private LoginResponse issueTokenFor(User user) {
        String token = jwtService.generateToken(user.getEmail(), user.getName(), user.getRole());
        return new LoginResponse(
                token,
                "Bearer",
                jwtService.expirySeconds(),
                new UserProfile(user.getEmail(), user.getName(), user.getRole())
        );
    }
}
