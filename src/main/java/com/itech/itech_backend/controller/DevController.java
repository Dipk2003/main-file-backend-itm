package com.itech.itech_backend.controller;

import com.itech.itech_backend.modules.shared.dto.RegisterRequestDto;
import com.itech.itech_backend.modules.core.service.UnifiedAuthService;
import com.itech.itech_backend.modules.admin.model.Admins;
import com.itech.itech_backend.modules.admin.repository.AdminsRepository;
import com.itech.itech_backend.modules.core.model.User;
import com.itech.itech_backend.modules.core.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/dev")
@RequiredArgsConstructor
public class DevController {

    private final AdminsRepository adminsRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UnifiedAuthService unifiedAuthService;

    /**
     * Development endpoint to create first admin user
     * Only works if no admin exists
     */
    @PostMapping("/create-first-admin")
    public ResponseEntity<?> createFirstAdmin(@RequestBody Map<String, String> request) {
        try {
            // Check if any admin already exists
            long adminCount = adminsRepository.count();
            if (adminCount > 0) {
                return ResponseEntity.badRequest().body("Admin users already exist. Use normal registration.");
            }

            String name = request.get("name");
            String email = request.get("email");
            String password = request.get("password");

            if (name == null || email == null || password == null) {
                return ResponseEntity.badRequest().body("Name, email and password are required");
            }

            // Check if email exists in any table
            if (userRepository.existsByEmail(email) || 
                adminsRepository.existsByEmail(email)) {
                return ResponseEntity.badRequest().body("Email already exists");
            }

            // Create admin directly without OTP verification
            Admins admin = Admins.builder()
                .name(name)
                .email(email)
                .password(passwordEncoder.encode(password))
                .role("ADMIN")
                .department("Administration")
                .verified(true) // Skip verification for first admin
                .active(true)
                .build();

            Admins savedAdmin = adminsRepository.save(admin);

            // Also create in User table for consistency
            User user = User.builder()
                .name(name)
                .email(email)
                .password(passwordEncoder.encode(password))
                .role(User.UserRole.ADMIN)
                .isVerified(true)
                .isActive(true)
                .country("India")
                .createdAt(java.time.LocalDateTime.now())
                .build();

            userRepository.save(user);

            // Debug statement removed for enterprise production

            return ResponseEntity.ok(Map.of(
                "message", "First admin created successfully",
                "email", email,
                "note", "You can now login normally"
            ));

        } catch (Exception e) {
            System.out.println("❌ Error creating first admin: " + e.getMessage());
            return ResponseEntity.badRequest().body("Failed to create admin: " + e.getMessage());
        }
    }

    /**
     * Development endpoint to check OTP in console
     */
    @GetMapping("/check-otp/{email}")
    public ResponseEntity<?> checkOtp(@PathVariable String email) {
        return ResponseEntity.ok(Map.of(
            "message", "Check the backend console for OTP",
            "developmentOtp", "123456",
            "note", "Use 123456 if email OTP fails"
        ));
    }

    /**
     * Development endpoint to get system info
     */
    @GetMapping("/info")
    public ResponseEntity<?> getInfo() {
        long userCount = userRepository.count();
        long adminCount = adminsRepository.count();
        
        return ResponseEntity.ok(Map.of(
            "totalUsers", userCount,
            "totalAdmins", adminCount,
            "developmentMode", true,
            "note", "Use OTP 123456 for all registrations in development"
        ));
    }
}
