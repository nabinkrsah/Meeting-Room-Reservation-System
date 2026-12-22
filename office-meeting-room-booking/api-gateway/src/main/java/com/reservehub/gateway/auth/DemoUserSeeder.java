package com.reservehub.gateway.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Idempotent startup seed runner: checks each email before inserting to avoid duplicates on restart. */
@Component
public class DemoUserSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUserSeeder.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoUserSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seed("employee@demo.internal", "Employee@123", "Alex Rivera", "EMPLOYEE");
        seed("employee2@demo.internal", "Employee2@123", "Sam Patel", "EMPLOYEE");
        seed("admin@demo.internal", "Admin@123", "Jordan Lee", "OFFICE_ADMIN");
    }

    private void seed(String email, String rawPassword, String name, String role) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            log.info("Seed skipped: demo account {} already exists", email);
            return;
        }
        User user = User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .name(name)
                .role(role)
                .createdAt(Instant.now())
                .build();
        userRepository.save(user);
        log.info("Seeded demo account {} with role {}", email, role);
    }
}
