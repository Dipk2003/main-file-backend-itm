package com.itech.itech_backend.modules.security.controller;

import com.itech.itech_backend.modules.security.service.EnterpriseMFAService;
import com.itech.itech_backend.modules.security.service.EnterpriseMFAService.MFASetupInfo;
import com.itech.itech_backend.modules.security.service.EnterpriseMFAService.MFAStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Enterprise Multi-Factor Authentication REST Controller
 * Handles MFA setup, verification, and management
 */
@RestController
@RequestMapping("/api/security/mfa")
@RequiredArgsConstructor
@Slf4j
public class EnterpriseMFAController {

    private final EnterpriseMFAService mfaService;

    /**
     * Generate TOTP secret for MFA setup
     */
    @PostMapping("/setup/generate")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> generateTOTPSecret(@RequestBody Map<String, String> request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            String userEmail = request.get("email");
            
            if (userEmail == null || userEmail.trim().isEmpty()) {
                userEmail = auth.getName(); // fallback to username
            }
            
            MFASetupInfo setupInfo = mfaService.generateTOTPSecret(userId, userEmail);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("setupId", setupInfo.getSetupId());
            response.put("qrCodeUrl", setupInfo.getQrCodeUrl());
            response.put("backupCodes", setupInfo.getBackupCodes());
            response.put("issuer", setupInfo.getIssuer());
            response.put("message", "MFA setup initiated. Please scan QR code with authenticator app.");
            
            log.info("MFA setup generated for user {}", userId);
            return ResponseEntity.ok(response);
            
        } catch (RuntimeException e) {
            log.error("Failed to generate MFA setup: {}", e.getMessage());
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", e.getMessage());
            
            return ResponseEntity.badRequest().body(response);
            
        } catch (Exception e) {
            log.error("Unexpected error generating MFA setup", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "An unexpected error occurred");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Verify TOTP setup and enable MFA
     */
    @PostMapping("/setup/verify")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> verifyAndEnableMFA(@RequestBody Map<String, String> request) {
        try {
            String setupId = request.get("setupId");
            String totpCode = request.get("totpCode");
            
            if (setupId == null || totpCode == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "Setup ID and TOTP code are required");
                return ResponseEntity.badRequest().body(response);
            }
            
            boolean verified = mfaService.verifyAndEnableMFA(setupId, totpCode);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", verified);
            response.put("message", verified ? 
                "MFA enabled successfully" : 
                "Invalid TOTP code or expired setup");
            
            if (verified) {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                Long userId = getUserIdFromAuth(auth);
                log.info("MFA enabled successfully for user {}", userId);
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to verify MFA setup", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to verify MFA setup");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Verify TOTP code for authentication
     */
    @PostMapping("/verify")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> verifyTOTP(@RequestBody Map<String, String> request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            String totpCode = request.get("totpCode");
            
            if (totpCode == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "TOTP code is required");
                return ResponseEntity.badRequest().body(response);
            }
            
            boolean verified = mfaService.verifyTOTPForAuth(userId, totpCode);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", verified);
            response.put("message", verified ? 
                "TOTP verified successfully" : 
                "Invalid TOTP code");
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to verify TOTP", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to verify TOTP");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Verify backup code for authentication
     */
    @PostMapping("/verify/backup")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> verifyBackupCode(@RequestBody Map<String, String> request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            String backupCode = request.get("backupCode");
            
            if (backupCode == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "Backup code is required");
                return ResponseEntity.badRequest().body(response);
            }
            
            boolean verified = mfaService.verifyBackupCode(userId, backupCode);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", verified);
            response.put("message", verified ? 
                "Backup code verified successfully" : 
                "Invalid or used backup code");
            
            if (verified) {
                response.put("warning", "Backup code has been used and cannot be used again");
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to verify backup code", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to verify backup code");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get MFA status for current user
     */
    @GetMapping("/status")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> getMFAStatus() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            
            MFAStatus status = mfaService.getMFAStatus(userId);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", status.getUserId());
            response.put("enabled", status.isEnabled());
            response.put("status", status.getStatus());
            response.put("enabledAt", status.getEnabledAt());
            response.put("usageCount", status.getUsageCount());
            response.put("backupCodesUsed", status.getBackupCodesUsed());
            
            // Check if MFA is required for current user's role
            String role = auth.getAuthorities().toString();
            response.put("required", mfaService.isMFARequiredForRole(role));
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get MFA status", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to get MFA status");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Disable MFA (requires confirmation)
     */
    @PostMapping("/disable")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> disableMFA(@RequestBody Map<String, String> request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            String confirmationCode = request.get("confirmationCode");
            
            if (confirmationCode == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "Confirmation code (TOTP or backup code) is required");
                return ResponseEntity.badRequest().body(response);
            }
            
            // Check if MFA is required for user's role
            String role = auth.getAuthorities().toString();
            if (mfaService.isMFARequiredForRole(role)) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "MFA cannot be disabled for your role");
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
            }
            
            boolean disabled = mfaService.disableMFA(userId, confirmationCode);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", disabled);
            response.put("message", disabled ? 
                "MFA disabled successfully" : 
                "Invalid confirmation code");
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to disable MFA", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to disable MFA");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Regenerate backup codes
     */
    @PostMapping("/backup-codes/regenerate")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<?> regenerateBackupCodes(@RequestBody Map<String, String> request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            Long userId = getUserIdFromAuth(auth);
            String totpCode = request.get("totpCode");
            
            if (totpCode == null) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", false);
                response.put("message", "TOTP code is required");
                return ResponseEntity.badRequest().body(response);
            }
            
            List<String> newBackupCodes = mfaService.regenerateBackupCodes(userId, totpCode);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("backupCodes", newBackupCodes);
            response.put("message", "New backup codes generated successfully");
            response.put("warning", "Previous backup codes are no longer valid. Store these codes securely.");
            
            log.info("Backup codes regenerated for user {}", userId);
            return ResponseEntity.ok(response);
            
        } catch (RuntimeException e) {
            log.error("Failed to regenerate backup codes: {}", e.getMessage());
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", e.getMessage());
            
            return ResponseEntity.badRequest().body(response);
            
        } catch (Exception e) {
            log.error("Unexpected error regenerating backup codes", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to regenerate backup codes");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Check if MFA is required for a specific role (admin endpoint)
     */
    @GetMapping("/required/{role}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> isMFARequired(@PathVariable String role) {
        try {
            boolean required = mfaService.isMFARequiredForRole(role);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("role", role);
            response.put("required", required);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to check MFA requirement", e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to check MFA requirement");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * Get MFA status for a specific user (admin endpoint)
     */
    @GetMapping("/admin/status/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getAdminMFAStatus(@PathVariable Long userId) {
        try {
            MFAStatus status = mfaService.getMFAStatus(userId);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("userId", status.getUserId());
            response.put("enabled", status.isEnabled());
            response.put("status", status.getStatus());
            response.put("enabledAt", status.getEnabledAt());
            response.put("usageCount", status.getUsageCount());
            response.put("backupCodesUsed", status.getBackupCodesUsed());
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to get admin MFA status for user {}", userId, e);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", false);
            response.put("message", "Failed to get MFA status");
            
            return ResponseEntity.internalServerError().body(response);
        }
    }
    
    // Helper methods
    
    private Long getUserIdFromAuth(Authentication auth) {
        // Extract user ID from authentication context
        // This implementation depends on your authentication setup
        Object principal = auth.getPrincipal();
        
        if (principal instanceof org.springframework.security.core.userdetails.UserDetails) {
            // If using UserDetails, you might have a custom UserDetails implementation
            // that includes the user ID
            return extractUserIdFromUserDetails((org.springframework.security.core.userdetails.UserDetails) principal);
        }
        
        // Fallback: try to parse username as user ID (for simple setups)
        try {
            return Long.parseLong(auth.getName());
        } catch (NumberFormatException e) {
            log.warn("Unable to extract user ID from authentication: {}", auth.getName());
            throw new RuntimeException("Unable to determine user ID");
        }
    }
    
    private Long extractUserIdFromUserDetails(org.springframework.security.core.userdetails.UserDetails userDetails) {
        // This method should be customized based on your UserDetails implementation
        // For now, we'll try to extract it from the username
        try {
            return Long.parseLong(userDetails.getUsername());
        } catch (NumberFormatException e) {
            log.warn("Unable to extract user ID from UserDetails: {}", userDetails.getUsername());
            throw new RuntimeException("Unable to determine user ID from UserDetails");
        }
    }
}