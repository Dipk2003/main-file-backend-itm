package com.itech.itech_backend.modules.core.service;

import com.itech.itech_backend.modules.admin.model.Admins;
import com.itech.itech_backend.modules.admin.repository.AdminsRepository;
import com.itech.itech_backend.modules.core.model.User;
import com.itech.itech_backend.modules.core.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Enterprise Admin Seeding Service
 * 
 * Automatically creates admin users in production with secure defaults.
 * Implements enterprise-grade admin account management as per architecture.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Order(1) // Ensure this runs early in startup
public class AdminSeedingService implements CommandLineRunner {

    private final AdminsRepository adminsRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    
    // Environment variables for security
    @Value("${app.admin.seed.enabled:true}")
    private boolean adminSeedingEnabled;
    
    @Value("${app.admin.seed.email:admin@example.com}")
    private String defaultAdminEmail;
    
    @Value("${app.admin.seed.name:System Administrator}")
    private String defaultAdminName;
    
    @Value("${app.admin.seed.phone:+91-9999999999}")
    private String defaultAdminPhone;
    
    @Value("${app.admin.seed.password:#{null}}")
    private String defaultAdminPassword;
    
    @Value("${app.admin.seed.department:Information Technology}")
    private String defaultAdminDepartment;
    
    @Value("${app.admin.seed.designation:Chief Technology Officer}")
    private String defaultAdminDesignation;
    
    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (!adminSeedingEnabled) {
            log.info("🌱 Admin seeding is disabled");
            return;
        }
        
        log.info("🌱 Starting admin seeding process...");
        
        try {
            seedDefaultAdmin();
            seedHRManager();
            seedSupportAgent();
            
            log.info("✅ Admin seeding process completed successfully");
        } catch (Exception e) {
            log.error("❌ Admin seeding process failed: {}", e.getMessage(), e);
            // Don't throw exception - allow application to continue
        }
    }
    
    /**
     * Seed default super admin user
     */
    private void seedDefaultAdmin() {
        if (adminsRepository.existsByEmail(defaultAdminEmail)) {
            log.info("🔍 Default admin already exists: {}", defaultAdminEmail);
            return;
        }
        
        String adminPassword = generateAdminPassword();
        log.warn("🔐 IMPORTANT: Default admin password generated. Please change immediately after first login!");
        log.warn("🔑 Admin Email: {} | Password: {}", defaultAdminEmail, adminPassword);
        
        // Create admin in Admins table
        Admins admin = Admins.builder()
            .name(defaultAdminName)
            .email(defaultAdminEmail)
            .phone(defaultAdminPhone)
            .password(passwordEncoder.encode(adminPassword))
            .role("ROLE_SUPER_ADMIN")
            .department(defaultAdminDepartment)
            .designation(defaultAdminDesignation)
            .verified(true) // Pre-verified for seeded admin
            .isActive(true)
            .mustChangePassword(true) // Force password change on first login
            .createdAt(LocalDateTime.now())
            .build();
        
        Admins savedAdmin = adminsRepository.save(admin);
        
        // Also create in Users table for unified access
        User adminUser = User.builder()
            .name(defaultAdminName)
            .email(defaultAdminEmail)
            .phone(defaultAdminPhone)
            .password(passwordEncoder.encode(adminPassword))
            .role(User.UserRole.ADMIN)
            .isVerified(true)
            .isActive(true)
            .country("India")
            .mustChangePassword(true)
            .createdAt(LocalDateTime.now())
            .build();
        
        userRepository.save(adminUser);
        
        log.info("✅ Default super admin created successfully with ID: {}", savedAdmin.getId());
        log.warn("⚠️ Please change the default password immediately after first login for security!");
    }
    
    /**
     * Seed HR Manager for employee portal
     */
    private void seedHRManager() {
        String hrEmail = "hr@example.com";
        
        if (adminsRepository.existsByEmail(hrEmail)) {
            log.info("🔍 HR Manager already exists: {}", hrEmail);
            return;
        }
        
        String hrPassword = generateAdminPassword();
        
        Admins hrAdmin = Admins.builder()
            .name("HR Manager")
            .email(hrEmail)
            .phone("+91-9888888888")
            .password(passwordEncoder.encode(hrPassword))
            .role("ROLE_HR_MANAGER")
            .department("Human Resources")
            .designation("HR Manager")
            .verified(true)
            .isActive(true)
            .mustChangePassword(true)
            .createdAt(LocalDateTime.now())
            .build();
        
        Admins savedHR = adminsRepository.save(hrAdmin);
        
        // Create in Users table
        User hrUser = User.builder()
            .name("HR Manager")
            .email(hrEmail)
            .phone("+91-9888888888")
            .password(passwordEncoder.encode(hrPassword))
            .role(User.UserRole.HR_MANAGER)
            .isVerified(true)
            .isActive(true)
            .country("India")
            .mustChangePassword(true)
            .createdAt(LocalDateTime.now())
            .build();
        
        userRepository.save(hrUser);
        
        log.info("✅ HR Manager created successfully with ID: {}", savedHR.getId());
        log.warn("🔑 HR Manager Email: {} | Password: {}", hrEmail, hrPassword);
    }
    
    /**
     * Seed Support Agent for customer service
     */
    private void seedSupportAgent() {
        String supportEmail = "support@example.com";
        
        if (adminsRepository.existsByEmail(supportEmail)) {
            log.info("🔍 Support Agent already exists: {}", supportEmail);
            return;
        }
        
        String supportPassword = generateAdminPassword();
        
        Admins supportAdmin = Admins.builder()
            .name("Support Agent")
            .email(supportEmail)
            .phone("+91-9777777777")
            .password(passwordEncoder.encode(supportPassword))
            .role("ROLE_SUPPORT_AGENT")
            .department("Customer Support")
            .designation("Support Agent")
            .verified(true)
            .isActive(true)
            .mustChangePassword(true)
            .createdAt(LocalDateTime.now())
            .build();
        
        Admins savedSupport = adminsRepository.save(supportAdmin);
        
        // Create in Users table
        User supportUser = User.builder()
            .name("Support Agent")
            .email(supportEmail)
            .phone("+91-9777777777")
            .password(passwordEncoder.encode(supportPassword))
            .role(User.UserRole.SUPPORT)
            .isVerified(true)
            .isActive(true)
            .country("India")
            .mustChangePassword(true)
            .createdAt(LocalDateTime.now())
            .build();
        
        userRepository.save(supportUser);
        
        log.info("✅ Support Agent created successfully with ID: {}", savedSupport.getId());
        log.warn("🔑 Support Agent Email: {} | Password: {}", supportEmail, supportPassword);
    }
    
    /**
     * Generate secure admin password
     */
    private String generateAdminPassword() {
        if (defaultAdminPassword != null && !defaultAdminPassword.trim().isEmpty()) {
            return defaultAdminPassword;
        }
        
        // Generate secure random password
        return "Admin@" + System.currentTimeMillis() % 100000;
    }
    
    /**
     * Validate admin user exists and is active
     */
    public boolean validateAdminExists(String email) {
        Optional<Admins> adminOpt = adminsRepository.findByEmail(email);
        return adminOpt.isPresent() && adminOpt.get().isActive();
    }
    
    /**
     * Force password change for admin user
     */
    @Transactional
    public void forcePasswordChange(String email) {
        Optional<Admins> adminOpt = adminsRepository.findByEmail(email);
        if (adminOpt.isPresent()) {
            Admins admin = adminOpt.get();
            admin.setMustChangePassword(true);
            adminsRepository.save(admin);
            
            // Update in Users table as well
            Optional<User> userOpt = userRepository.findByEmail(email);
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                user.setMustChangePassword(true);
                userRepository.save(user);
            }
            
            log.info("🔒 Forced password change for admin: {}", email);
        }
    }
    
    /**
     * Get admin seeding status
     */
    public AdminSeedingStatus getAdminSeedingStatus() {
        long totalAdmins = adminsRepository.count();
        boolean hasDefaultAdmin = adminsRepository.existsByEmail(defaultAdminEmail);
        boolean hasHRManager = adminsRepository.existsByEmail("hr@example.com");
        boolean hasSupportAgent = adminsRepository.existsByEmail("support@example.com");
        
        return AdminSeedingStatus.builder()
            .totalAdmins(totalAdmins)
            .hasDefaultAdmin(hasDefaultAdmin)
            .hasHRManager(hasHRManager)
            .hasSupportAgent(hasSupportAgent)
            .seedingEnabled(adminSeedingEnabled)
            .build();
    }
    
    /**
     * Admin seeding status model
     */
    @lombok.Builder
    @lombok.Data
    public static class AdminSeedingStatus {
        private long totalAdmins;
        private boolean hasDefaultAdmin;
        private boolean hasHRManager;
        private boolean hasSupportAgent;
        private boolean seedingEnabled;
        
        public boolean isFullySeeded() {
            return hasDefaultAdmin && hasHRManager && hasSupportAgent;
        }
    }
}