package com.itech.itech_backend.modules.security.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

/**
 * Enterprise Multi-Factor Authentication Service
 * - TOTP (Time-based One-Time Password) implementation
 * - Backup codes generation and validation
 * - Device trust management
 * - MFA enforcement policies
 * - Security event logging
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EnterpriseMFAService {

    private final JdbcTemplate jdbcTemplate;
    
    private static final String ISSUER = "IndianTradeMart";
    private static final int TOTP_DIGITS = 6;
    private static final int TOTP_WINDOW = 30; // 30 seconds
    private static final int BACKUP_CODES_COUNT = 10;
    private static final String HMAC_ALGORITHM = "HmacSHA1";
    
    /**
     * Generate TOTP secret for user
     */
    @Transactional
    public MFASetupInfo generateTOTPSecret(Long userId, String userEmail) {
        try {
            // Check if user already has MFA enabled
            if (isMFAEnabled(userId)) {
                throw new RuntimeException("MFA is already enabled for this user");
            }
            
            // Generate secret key (32 characters, Base32 encoded)
            String secret = generateSecretKey();
            
            // Generate backup codes
            List<String> backupCodes = generateBackupCodes();
            
            // Store in database (temporary until user confirms setup)
            String setupId = UUID.randomUUID().toString();
            
            String sql = """
                INSERT INTO two_factor_auth (
                    id, user_id, secret_key, backup_codes, status, 
                    setup_id, created_at, expires_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
            
            jdbcTemplate.update(sql,
                UUID.randomUUID().toString(),
                userId,
                secret,
                String.join(",", backupCodes),
                "PENDING_SETUP",
                setupId,
                Instant.now(),
                Instant.now().plusSeconds(600) // 10 minutes to complete setup
            );
            
            // Generate QR code URL for authenticator apps
            String qrCodeUrl = generateQRCodeUrl(userEmail, secret);
            
            log.info("TOTP secret generated for user {}", userId);
            
            return MFASetupInfo.builder()
                    .setupId(setupId)
                    .secretKey(secret)
                    .qrCodeUrl(qrCodeUrl)
                    .backupCodes(backupCodes)
                    .issuer(ISSUER)
                    .build();
                    
        } catch (Exception e) {
            log.error("Failed to generate TOTP secret for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to generate TOTP secret", e);
        }
    }
    
    /**
     * Verify TOTP setup and enable MFA
     */
    @Transactional
    public boolean verifyAndEnableMFA(String setupId, String totpCode) {
        try {
            // Get pending setup
            String sql = """
                SELECT user_id, secret_key, expires_at 
                FROM two_factor_auth 
                WHERE setup_id = ? AND status = 'PENDING_SETUP'
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, setupId);
            
            if (results.isEmpty()) {
                log.warn("Invalid or expired MFA setup ID: {}", setupId);
                return false;
            }
            
            Map<String, Object> setup = results.get(0);
            Long userId = ((Number) setup.get("user_id")).longValue();
            String secretKey = (String) setup.get("secret_key");
            Instant expiresAt = ((java.sql.Timestamp) setup.get("expires_at")).toInstant();
            
            // Check if setup has expired
            if (Instant.now().isAfter(expiresAt)) {
                log.warn("MFA setup expired for user {}", userId);
                cleanupExpiredSetup(setupId);
                return false;
            }
            
            // Verify TOTP code
            if (!verifyTOTPCode(secretKey, totpCode)) {
                log.warn("Invalid TOTP code during setup for user {}", userId);
                return false;
            }
            
            // Enable MFA
            String updateSql = """
                UPDATE two_factor_auth 
                SET status = 'ENABLED', setup_id = NULL, enabled_at = ?
                WHERE setup_id = ?
                """;
            
            jdbcTemplate.update(updateSql, Instant.now(), setupId);
            
            // Log security event
            logSecurityEvent("MFA_ENABLED", userId, "User enabled MFA authentication");
            
            log.info("MFA enabled for user {}", userId);
            return true;
            
        } catch (Exception e) {
            log.error("Failed to verify and enable MFA for setup {}: {}", setupId, e.getMessage());
            return false;
        }
    }
    
    /**
     * Verify TOTP code for authentication
     */
    public boolean verifyTOTPForAuth(Long userId, String totpCode) {
        try {
            if (!isMFAEnabled(userId)) {
                log.warn("MFA verification attempted for user {} without MFA enabled", userId);
                return false;
            }
            
            String sql = """
                SELECT secret_key, last_used_code, last_used_at 
                FROM two_factor_auth 
                WHERE user_id = ? AND status = 'ENABLED'
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            
            if (results.isEmpty()) {
                log.warn("No MFA configuration found for user {}", userId);
                return false;
            }
            
            Map<String, Object> mfa = results.get(0);
            String secretKey = (String) mfa.get("secret_key");
            String lastUsedCode = (String) mfa.get("last_used_code");
            
            // Check if this code was recently used (prevent replay attacks)
            if (totpCode.equals(lastUsedCode)) {
                log.warn("TOTP replay attack detected for user {}", userId);
                logSecurityEvent("TOTP_REPLAY_ATTACK", userId, "Attempted to reuse TOTP code");
                return false;
            }
            
            // Verify TOTP code
            if (!verifyTOTPCode(secretKey, totpCode)) {
                log.warn("Invalid TOTP code for authentication - user {}", userId);
                logSecurityEvent("MFA_FAILED", userId, "Invalid TOTP code provided");
                return false;
            }
            
            // Update last used code
            String updateSql = """
                UPDATE two_factor_auth 
                SET last_used_code = ?, last_used_at = ?, usage_count = usage_count + 1
                WHERE user_id = ? AND status = 'ENABLED'
                """;
            
            jdbcTemplate.update(updateSql, totpCode, Instant.now(), userId);
            
            log.info("TOTP verification successful for user {}", userId);
            logSecurityEvent("MFA_SUCCESS", userId, "TOTP verification successful");
            
            return true;
            
        } catch (Exception e) {
            log.error("Failed to verify TOTP for user {}: {}", userId, e.getMessage());
            return false;
        }
    }
    
    /**
     * Verify backup code
     */
    @Transactional
    public boolean verifyBackupCode(Long userId, String backupCode) {
        try {
            if (!isMFAEnabled(userId)) {
                return false;
            }
            
            String sql = """
                SELECT backup_codes, used_backup_codes 
                FROM two_factor_auth 
                WHERE user_id = ? AND status = 'ENABLED'
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            
            if (results.isEmpty()) {
                return false;
            }
            
            Map<String, Object> mfa = results.get(0);
            String backupCodes = (String) mfa.get("backup_codes");
            String usedBackupCodes = (String) mfa.get("used_backup_codes");
            
            List<String> validCodes = Arrays.asList(backupCodes.split(","));
            List<String> usedCodes = usedBackupCodes != null ? 
                Arrays.asList(usedBackupCodes.split(",")) : new ArrayList<>();
            
            // Check if backup code is valid and not used
            if (!validCodes.contains(backupCode) || usedCodes.contains(backupCode)) {
                log.warn("Invalid or used backup code for user {}", userId);
                return false;
            }
            
            // Mark backup code as used
            usedCodes.add(backupCode);
            String updatedUsedCodes = String.join(",", usedCodes);
            
            String updateSql = """
                UPDATE two_factor_auth 
                SET used_backup_codes = ?, backup_codes_used_count = backup_codes_used_count + 1
                WHERE user_id = ? AND status = 'ENABLED'
                """;
            
            jdbcTemplate.update(updateSql, updatedUsedCodes, userId);
            
            log.info("Backup code verification successful for user {}", userId);
            logSecurityEvent("BACKUP_CODE_USED", userId, "Backup code used for authentication");
            
            return true;
            
        } catch (Exception e) {
            log.error("Failed to verify backup code for user {}: {}", userId, e.getMessage());
            return false;
        }
    }
    
    /**
     * Disable MFA for user
     */
    @Transactional
    public boolean disableMFA(Long userId, String confirmationCode) {
        try {
            if (!isMFAEnabled(userId)) {
                return false;
            }
            
            // Verify confirmation code (TOTP or backup code)
            boolean isValid = verifyTOTPForAuth(userId, confirmationCode) || 
                            verifyBackupCode(userId, confirmationCode);
            
            if (!isValid) {
                log.warn("Failed to disable MFA for user {} - invalid confirmation code", userId);
                return false;
            }
            
            // Disable MFA
            String sql = "UPDATE two_factor_auth SET status = 'DISABLED', disabled_at = ? WHERE user_id = ?";
            jdbcTemplate.update(sql, Instant.now(), userId);
            
            log.info("MFA disabled for user {}", userId);
            logSecurityEvent("MFA_DISABLED", userId, "User disabled MFA authentication");
            
            return true;
            
        } catch (Exception e) {
            log.error("Failed to disable MFA for user {}: {}", userId, e.getMessage());
            return false;
        }
    }
    
    /**
     * Generate new backup codes
     */
    @Transactional
    public List<String> regenerateBackupCodes(Long userId, String totpCode) {
        try {
            if (!isMFAEnabled(userId)) {
                throw new RuntimeException("MFA is not enabled for this user");
            }
            
            // Verify TOTP code
            if (!verifyTOTPForAuth(userId, totpCode)) {
                throw new RuntimeException("Invalid TOTP code");
            }
            
            // Generate new backup codes
            List<String> newBackupCodes = generateBackupCodes();
            
            String sql = """
                UPDATE two_factor_auth 
                SET backup_codes = ?, used_backup_codes = NULL, backup_codes_used_count = 0
                WHERE user_id = ? AND status = 'ENABLED'
                """;
            
            jdbcTemplate.update(sql, String.join(",", newBackupCodes), userId);
            
            log.info("Backup codes regenerated for user {}", userId);
            logSecurityEvent("BACKUP_CODES_REGENERATED", userId, "User regenerated backup codes");
            
            return newBackupCodes;
            
        } catch (Exception e) {
            log.error("Failed to regenerate backup codes for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to regenerate backup codes", e);
        }
    }
    
    /**
     * Get MFA status for user
     */
    public MFAStatus getMFAStatus(Long userId) {
        try {
            String sql = """
                SELECT status, enabled_at, usage_count, backup_codes_used_count
                FROM two_factor_auth 
                WHERE user_id = ?
                ORDER BY created_at DESC LIMIT 1
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            
            if (results.isEmpty()) {
                return MFAStatus.builder()
                        .userId(userId)
                        .enabled(false)
                        .status("NOT_CONFIGURED")
                        .build();
            }
            
            Map<String, Object> mfa = results.get(0);
            String status = (String) mfa.get("status");
            boolean enabled = "ENABLED".equals(status);
            
            return MFAStatus.builder()
                    .userId(userId)
                    .enabled(enabled)
                    .status(status)
                    .enabledAt(mfa.get("enabled_at") != null ? 
                        ((java.sql.Timestamp) mfa.get("enabled_at")).toInstant() : null)
                    .usageCount(mfa.get("usage_count") != null ? 
                        ((Number) mfa.get("usage_count")).intValue() : 0)
                    .backupCodesUsed(mfa.get("backup_codes_used_count") != null ? 
                        ((Number) mfa.get("backup_codes_used_count")).intValue() : 0)
                    .build();
                    
        } catch (Exception e) {
            log.error("Failed to get MFA status for user {}: {}", userId, e.getMessage());
            return MFAStatus.builder()
                    .userId(userId)
                    .enabled(false)
                    .status("ERROR")
                    .build();
        }
    }
    
    /**
     * Check if MFA is enabled for user
     */
    public boolean isMFAEnabled(Long userId) {
        try {
            String sql = "SELECT COUNT(*) FROM two_factor_auth WHERE user_id = ? AND status = 'ENABLED'";
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId);
            return count != null && count > 0;
        } catch (Exception e) {
            log.error("Failed to check MFA status for user {}: {}", userId, e.getMessage());
            return false;
        }
    }
    
    /**
     * Check if MFA is required for role
     */
    public boolean isMFARequiredForRole(String role) {
        if (role == null) return false;
        
        String normalizedRole = role.toUpperCase();
        
        // MFA required for admin and HR roles
        return normalizedRole.contains("ADMIN") || 
               normalizedRole.contains("HR") || 
               normalizedRole.contains("SUPPORT");
    }
    
    // Helper methods
    
    private String generateSecretKey() {
        SecureRandom random = new SecureRandom();
        byte[] bytes = new byte[20]; // 160 bits
        random.nextBytes(bytes);
        return Base32.encode(bytes);
    }
    
    private List<String> generateBackupCodes() {
        SecureRandom random = new SecureRandom();
        List<String> codes = new ArrayList<>();
        
        for (int i = 0; i < BACKUP_CODES_COUNT; i++) {
            String code = String.format("%08d", random.nextInt(100000000));
            codes.add(code);
        }
        
        return codes;
    }
    
    private String generateQRCodeUrl(String userEmail, String secret) {
        return String.format(
            "otpauth://totp/%s:%s?secret=%s&issuer=%s&digits=%d&period=%d",
            ISSUER, userEmail, secret, ISSUER, TOTP_DIGITS, TOTP_WINDOW
        );
    }
    
    private boolean verifyTOTPCode(String secretKey, String code) {
        try {
            long timeStep = Instant.now().getEpochSecond() / TOTP_WINDOW;
            
            // Check current time step and previous one (for clock drift tolerance)
            return generateTOTPCode(secretKey, timeStep).equals(code) ||
                   generateTOTPCode(secretKey, timeStep - 1).equals(code);
                   
        } catch (Exception e) {
            log.error("Failed to verify TOTP code: {}", e.getMessage());
            return false;
        }
    }
    
    private String generateTOTPCode(String secretKey, long timeStep) {
        try {
            byte[] key = Base32.decode(secretKey);
            byte[] data = ByteBuffer.allocate(8).putLong(timeStep).array();
            
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(data);
            
            int offset = hash[hash.length - 1] & 0xF;
            int truncatedHash = ((hash[offset] & 0x7F) << 24) |
                               ((hash[offset + 1] & 0xFF) << 16) |
                               ((hash[offset + 2] & 0xFF) << 8) |
                               (hash[offset + 3] & 0xFF);
            
            int code = truncatedHash % (int) Math.pow(10, TOTP_DIGITS);
            return String.format("%0" + TOTP_DIGITS + "d", code);
            
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new RuntimeException("Failed to generate TOTP code", e);
        }
    }
    
    private void cleanupExpiredSetup(String setupId) {
        try {
            String sql = "DELETE FROM two_factor_auth WHERE setup_id = ? AND status = 'PENDING_SETUP'";
            jdbcTemplate.update(sql, setupId);
        } catch (Exception e) {
            log.error("Failed to cleanup expired setup {}: {}", setupId, e.getMessage());
        }
    }
    
    private void logSecurityEvent(String eventType, Long userId, String description) {
        try {
            String sql = """
                INSERT INTO security_events (
                    id, event_type, severity, user_id, title, description, occurred_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
            
            String severity = eventType.contains("ATTACK") || eventType.contains("FAILED") ? "HIGH" : "MEDIUM";
            
            jdbcTemplate.update(sql,
                UUID.randomUUID().toString(),
                eventType,
                severity,
                userId,
                "MFA Security Event",
                description,
                Instant.now()
            );
            
        } catch (Exception e) {
            log.debug("Failed to log security event: {}", e.getMessage());
        }
    }
    
    // Data classes
    
    @lombok.Builder
    @lombok.Data
    public static class MFASetupInfo {
        private String setupId;
        private String secretKey;
        private String qrCodeUrl;
        private List<String> backupCodes;
        private String issuer;
    }
    
    @lombok.Builder
    @lombok.Data
    public static class MFAStatus {
        private Long userId;
        private boolean enabled;
        private String status;
        private Instant enabledAt;
        private int usageCount;
        private int backupCodesUsed;
    }
    
    // Base32 encoding utility
    private static class Base32 {
        private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        private static final Map<Character, Integer> DECODE_MAP = new HashMap<>();
        
        static {
            for (int i = 0; i < ALPHABET.length(); i++) {
                DECODE_MAP.put(ALPHABET.charAt(i), i);
            }
        }
        
        public static String encode(byte[] data) {
            StringBuilder result = new StringBuilder();
            int buffer = 0;
            int bitsLeft = 0;
            
            for (byte b : data) {
                buffer = (buffer << 8) | (b & 0xFF);
                bitsLeft += 8;
                
                while (bitsLeft >= 5) {
                    result.append(ALPHABET.charAt((buffer >> (bitsLeft - 5)) & 0x1F));
                    bitsLeft -= 5;
                }
            }
            
            if (bitsLeft > 0) {
                result.append(ALPHABET.charAt((buffer << (5 - bitsLeft)) & 0x1F));
            }
            
            return result.toString();
        }
        
        public static byte[] decode(String encoded) {
            encoded = encoded.toUpperCase().replaceAll("[^A-Z2-7]", "");
            
            if (encoded.isEmpty()) {
                return new byte[0];
            }
            
            int outputLength = encoded.length() * 5 / 8;
            byte[] result = new byte[outputLength];
            
            int buffer = 0;
            int bitsLeft = 0;
            int count = 0;
            
            for (char c : encoded.toCharArray()) {
                Integer value = DECODE_MAP.get(c);
                if (value == null) {
                    throw new IllegalArgumentException("Invalid character: " + c);
                }
                
                buffer = (buffer << 5) | value;
                bitsLeft += 5;
                
                if (bitsLeft >= 8) {
                    result[count++] = (byte) (buffer >> (bitsLeft - 8));
                    bitsLeft -= 8;
                }
            }
            
            return result;
        }
    }
}