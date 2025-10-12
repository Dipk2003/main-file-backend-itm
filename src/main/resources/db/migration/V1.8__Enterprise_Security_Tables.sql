-- Enterprise Security Tables Migration
-- Adds comprehensive MFA and RBAC support with audit logging

-- Two-Factor Authentication table
CREATE TABLE IF NOT EXISTS two_factor_auth (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    secret_key VARCHAR(255) NOT NULL,
    backup_codes TEXT,
    used_backup_codes TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_SETUP',
    setup_id VARCHAR(36),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP,
    enabled_at TIMESTAMP,
    disabled_at TIMESTAMP,
    last_used_code VARCHAR(10),
    last_used_at TIMESTAMP,
    usage_count INT DEFAULT 0,
    backup_codes_used_count INT DEFAULT 0,
    INDEX idx_user_id (user_id),
    INDEX idx_status (status),
    INDEX idx_setup_id (setup_id),
    INDEX idx_expires_at (expires_at)
);

-- Roles table
CREATE TABLE IF NOT EXISTS roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_name VARCHAR(50) NOT NULL UNIQUE,
    description TEXT,
    hierarchy_level INT DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    INDEX idx_role_name (role_name),
    INDEX idx_hierarchy_level (hierarchy_level),
    INDEX idx_status (status)
);

-- Permissions table
CREATE TABLE IF NOT EXISTS permissions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    permission_name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    resource_type VARCHAR(50),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    INDEX idx_permission_name (permission_name),
    INDEX idx_resource_type (resource_type),
    INDEX idx_status (status)
);

-- Role-Permission mapping
CREATE TABLE IF NOT EXISTS role_permissions (
    id VARCHAR(36) PRIMARY KEY,
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    granted_by BIGINT,
    granted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_by BIGINT,
    revoked_at TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE,
    FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE,
    UNIQUE KEY uk_role_permission (role_id, permission_id, status),
    INDEX idx_role_id (role_id),
    INDEX idx_permission_id (permission_id),
    INDEX idx_status (status)
);

-- User-Role mapping
CREATE TABLE IF NOT EXISTS user_roles (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    assigned_by BIGINT,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_by BIGINT,
    revoked_at TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE,
    UNIQUE KEY uk_user_role_active (user_id, role_id, status),
    INDEX idx_user_id (user_id),
    INDEX idx_role_id (role_id),
    INDEX idx_status (status),
    INDEX idx_assigned_at (assigned_at)
);

-- Direct User-Permission mapping (for exceptional cases)
CREATE TABLE IF NOT EXISTS user_permissions (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    granted_by BIGINT,
    granted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_by BIGINT,
    revoked_at TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    resource_type VARCHAR(50),
    resource_id VARCHAR(100),
    expires_at TIMESTAMP,
    FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE,
    INDEX idx_user_id (user_id),
    INDEX idx_permission_id (permission_id),
    INDEX idx_status (status),
    INDEX idx_resource (resource_type, resource_id),
    INDEX idx_expires_at (expires_at)
);

-- Resource-specific permissions
CREATE TABLE IF NOT EXISTS user_resource_permissions (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    resource_type VARCHAR(50) NOT NULL,
    resource_id VARCHAR(100),
    permission VARCHAR(50) NOT NULL,
    granted_by BIGINT,
    granted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    INDEX idx_user_resource (user_id, resource_type, resource_id),
    INDEX idx_permission (permission),
    INDEX idx_status (status),
    INDEX idx_expires_at (expires_at)
);

-- Security events logging
CREATE TABLE IF NOT EXISTS security_events (
    id VARCHAR(36) PRIMARY KEY,
    event_type VARCHAR(50) NOT NULL,
    severity VARCHAR(10) NOT NULL DEFAULT 'MEDIUM',
    user_id BIGINT,
    affected_user_id BIGINT,
    title VARCHAR(200),
    description TEXT,
    ip_address VARCHAR(45),
    user_agent TEXT,
    session_id VARCHAR(100),
    additional_data JSON,
    occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_event_type (event_type),
    INDEX idx_user_id (user_id),
    INDEX idx_affected_user_id (affected_user_id),
    INDEX idx_severity (severity),
    INDEX idx_occurred_at (occurred_at),
    INDEX idx_session_id (session_id)
);

-- Access logs for audit trail
CREATE TABLE IF NOT EXISTS access_logs (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT,
    resource VARCHAR(100),
    action VARCHAR(50),
    subdomain VARCHAR(50),
    allowed BOOLEAN NOT NULL DEFAULT FALSE,
    ip_address VARCHAR(45),
    user_agent TEXT,
    session_id VARCHAR(100),
    response_time_ms INT,
    occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_user_id (user_id),
    INDEX idx_resource_action (resource, action),
    INDEX idx_subdomain (subdomain),
    INDEX idx_allowed (allowed),
    INDEX idx_occurred_at (occurred_at),
    INDEX idx_session_id (session_id)
);

-- Session security tracking
CREATE TABLE IF NOT EXISTS secure_sessions (
    id VARCHAR(36) PRIMARY KEY,
    session_id VARCHAR(100) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    ip_address VARCHAR(45),
    user_agent TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_accessed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    mfa_verified BOOLEAN DEFAULT FALSE,
    mfa_verified_at TIMESTAMP,
    trusted_device BOOLEAN DEFAULT FALSE,
    device_fingerprint VARCHAR(255),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    logout_reason VARCHAR(50),
    INDEX idx_session_id (session_id),
    INDEX idx_user_id (user_id),
    INDEX idx_expires_at (expires_at),
    INDEX idx_status (status),
    INDEX idx_last_accessed (last_accessed_at)
);

-- Login attempts tracking
CREATE TABLE IF NOT EXISTS login_attempts (
    id VARCHAR(36) PRIMARY KEY,
    username VARCHAR(100),
    email VARCHAR(255),
    ip_address VARCHAR(45) NOT NULL,
    user_agent TEXT,
    success BOOLEAN NOT NULL DEFAULT FALSE,
    failure_reason VARCHAR(100),
    mfa_required BOOLEAN DEFAULT FALSE,
    mfa_completed BOOLEAN DEFAULT FALSE,
    blocked BOOLEAN DEFAULT FALSE,
    attempted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_username (username),
    INDEX idx_email (email),
    INDEX idx_ip_address (ip_address),
    INDEX idx_success (success),
    INDEX idx_attempted_at (attempted_at),
    INDEX idx_blocked (blocked)
);

-- Rate limiting tracking
CREATE TABLE IF NOT EXISTS rate_limits (
    id VARCHAR(36) PRIMARY KEY,
    identifier VARCHAR(255) NOT NULL, -- user_id, ip_address, etc.
    identifier_type VARCHAR(50) NOT NULL, -- 'user', 'ip', 'session'
    resource VARCHAR(100),
    action VARCHAR(50),
    request_count INT NOT NULL DEFAULT 1,
    window_start TIMESTAMP NOT NULL,
    window_end TIMESTAMP NOT NULL,
    blocked BOOLEAN DEFAULT FALSE,
    UNIQUE KEY uk_rate_limit (identifier, identifier_type, resource, action, window_start),
    INDEX idx_identifier (identifier),
    INDEX idx_window (window_start, window_end),
    INDEX idx_blocked (blocked)
);

-- Insert default roles
INSERT INTO roles (role_name, description, hierarchy_level) VALUES
('SUPER_ADMIN', 'Super Administrator with full system access', 100),
('ADMIN', 'System Administrator', 90),
('HR_MANAGER', 'HR Manager with employee management capabilities', 80),
('HR_EMPLOYEE', 'HR Employee with limited HR functions', 70),
('MANAGER', 'Department Manager', 60),
('EMPLOYEE', 'Regular Employee', 50),
('VENDOR', 'External Vendor', 40),
('USER', 'General System User', 30),
('GUEST', 'Guest User with limited access', 10)
ON DUPLICATE KEY UPDATE
    description = VALUES(description),
    hierarchy_level = VALUES(hierarchy_level);

-- Insert default permissions
INSERT INTO permissions (permission_name, description, resource_type) VALUES
-- System permissions
('SYSTEM_ADMIN', 'Full system administration', 'SYSTEM'),
('USER_MANAGEMENT', 'Manage users and profiles', 'USER'),
('ROLE_MANAGEMENT', 'Assign and revoke roles', 'ROLE'),
('PERMISSION_MANAGEMENT', 'Grant and revoke permissions', 'PERMISSION'),

-- Data permissions
('VIEW_ALL_DATA', 'View all system data', 'DATA'),
('MODIFY_ALL_DATA', 'Modify all system data', 'DATA'),
('DELETE_DATA', 'Delete system data', 'DATA'),
('EXPORT_DATA', 'Export system data', 'DATA'),

-- HR permissions
('HR_EMPLOYEE_VIEW', 'View employee information', 'EMPLOYEE'),
('HR_EMPLOYEE_MANAGE', 'Manage employee records', 'EMPLOYEE'),
('HR_PAYROLL_VIEW', 'View payroll information', 'PAYROLL'),
('HR_PAYROLL_MANAGE', 'Manage payroll', 'PAYROLL'),
('HR_RECRUITMENT', 'Manage recruitment process', 'RECRUITMENT'),

-- Financial permissions
('FINANCE_VIEW', 'View financial data', 'FINANCE'),
('FINANCE_MANAGE', 'Manage financial records', 'FINANCE'),
('INVOICE_MANAGEMENT', 'Manage invoices', 'INVOICE'),
('PAYMENT_PROCESSING', 'Process payments', 'PAYMENT'),

-- Vendor permissions
('VENDOR_PROFILE', 'Manage vendor profile', 'VENDOR'),
('VENDOR_PRODUCTS', 'Manage vendor products', 'PRODUCT'),
('VENDOR_ORDERS', 'View and manage orders', 'ORDER'),

-- General permissions
('PROFILE_UPDATE', 'Update own profile', 'PROFILE'),
('PASSWORD_CHANGE', 'Change own password', 'AUTH'),
('VIEW_REPORTS', 'View system reports', 'REPORT'),
('CREATE_REPORTS', 'Create custom reports', 'REPORT')
ON DUPLICATE KEY UPDATE
    description = VALUES(description),
    resource_type = VALUES(resource_type);

-- Assign permissions to roles
INSERT INTO role_permissions (id, role_id, permission_id) 
SELECT 
    UUID(),
    r.id,
    p.id
FROM roles r, permissions p
WHERE (r.role_name = 'SUPER_ADMIN')
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

INSERT INTO role_permissions (id, role_id, permission_id)
SELECT 
    UUID(),
    r.id,
    p.id
FROM roles r, permissions p
WHERE (r.role_name = 'ADMIN' AND p.permission_name IN (
    'USER_MANAGEMENT', 'ROLE_MANAGEMENT', 'VIEW_ALL_DATA', 'MODIFY_ALL_DATA', 
    'HR_EMPLOYEE_VIEW', 'HR_EMPLOYEE_MANAGE', 'FINANCE_VIEW', 'VIEW_REPORTS', 'CREATE_REPORTS'
))
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

INSERT INTO role_permissions (id, role_id, permission_id)
SELECT 
    UUID(),
    r.id,
    p.id
FROM roles r, permissions p
WHERE (r.role_name = 'HR_MANAGER' AND p.permission_name IN (
    'HR_EMPLOYEE_VIEW', 'HR_EMPLOYEE_MANAGE', 'HR_PAYROLL_VIEW', 'HR_PAYROLL_MANAGE', 
    'HR_RECRUITMENT', 'VIEW_REPORTS', 'CREATE_REPORTS'
))
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

INSERT INTO role_permissions (id, role_id, permission_id)
SELECT 
    UUID(),
    r.id,
    p.id
FROM roles r, permissions p
WHERE (r.role_name = 'HR_EMPLOYEE' AND p.permission_name IN (
    'HR_EMPLOYEE_VIEW', 'HR_PAYROLL_VIEW', 'VIEW_REPORTS'
))
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

INSERT INTO role_permissions (id, role_id, permission_id)
SELECT 
    UUID(),
    r.id,
    p.id
FROM roles r, permissions p
WHERE (r.role_name = 'MANAGER' AND p.permission_name IN (
    'HR_EMPLOYEE_VIEW', 'VIEW_REPORTS', 'CREATE_REPORTS'
))
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

INSERT INTO role_permissions (id, role_id, permission_id)
SELECT 
    UUID(),
    r.id,
    p.id
FROM roles r, permissions p
WHERE (r.role_name = 'EMPLOYEE' AND p.permission_name IN (
    'PROFILE_UPDATE', 'PASSWORD_CHANGE', 'VIEW_REPORTS'
))
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

INSERT INTO role_permissions (id, role_id, permission_id)
SELECT 
    UUID(),
    r.id,
    p.id
FROM roles r, permissions p
WHERE (r.role_name = 'VENDOR' AND p.permission_name IN (
    'VENDOR_PROFILE', 'VENDOR_PRODUCTS', 'VENDOR_ORDERS', 'PROFILE_UPDATE', 'PASSWORD_CHANGE'
))
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

INSERT INTO role_permissions (id, role_id, permission_id)
SELECT 
    UUID(),
    r.id,
    p.id
FROM roles r, permissions p
WHERE (r.role_name = 'USER' AND p.permission_name IN (
    'PROFILE_UPDATE', 'PASSWORD_CHANGE'
))
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

-- Create indexes for performance
CREATE INDEX IF NOT EXISTS idx_two_factor_auth_user_status ON two_factor_auth (user_id, status);
CREATE INDEX IF NOT EXISTS idx_security_events_user_time ON security_events (user_id, occurred_at);
CREATE INDEX IF NOT EXISTS idx_access_logs_user_time ON access_logs (user_id, occurred_at);
CREATE INDEX IF NOT EXISTS idx_secure_sessions_user_status ON secure_sessions (user_id, status);

-- Create stored procedures for common security operations

DELIMITER $$

CREATE PROCEDURE IF NOT EXISTS GetUserSecuritySummary(IN p_user_id BIGINT)
BEGIN
    SELECT 
        u.id as user_id,
        u.email,
        u.status as user_status,
        GROUP_CONCAT(DISTINCT r.role_name) as roles,
        COUNT(DISTINCT ur.role_id) as role_count,
        MAX(r.hierarchy_level) as highest_role_level,
        CASE WHEN tfa.status = 'ENABLED' THEN 1 ELSE 0 END as mfa_enabled,
        tfa.usage_count as mfa_usage_count,
        ss.mfa_verified as current_session_mfa_verified
    FROM users u
    LEFT JOIN user_roles ur ON u.id = ur.user_id AND ur.status = 'ACTIVE'
    LEFT JOIN roles r ON ur.role_id = r.id
    LEFT JOIN two_factor_auth tfa ON u.id = tfa.user_id AND tfa.status = 'ENABLED'
    LEFT JOIN secure_sessions ss ON u.id = ss.user_id AND ss.status = 'ACTIVE'
    WHERE u.id = p_user_id
    GROUP BY u.id, u.email, u.status, tfa.status, tfa.usage_count, ss.mfa_verified;
END$$

CREATE PROCEDURE IF NOT EXISTS LogSecurityEvent(
    IN p_event_type VARCHAR(50),
    IN p_user_id BIGINT,
    IN p_description TEXT,
    IN p_severity VARCHAR(10),
    IN p_ip_address VARCHAR(45),
    IN p_session_id VARCHAR(100)
)
BEGIN
    INSERT INTO security_events (
        id, event_type, user_id, description, severity, 
        ip_address, session_id, occurred_at
    ) VALUES (
        UUID(), p_event_type, p_user_id, p_description, 
        IFNULL(p_severity, 'MEDIUM'), p_ip_address, p_session_id, NOW()
    );
END$$

CREATE PROCEDURE IF NOT EXISTS CleanupExpiredSessions()
BEGIN
    -- Mark expired sessions as inactive
    UPDATE secure_sessions 
    SET status = 'EXPIRED' 
    WHERE expires_at < NOW() AND status = 'ACTIVE';
    
    -- Cleanup old MFA setup attempts
    DELETE FROM two_factor_auth 
    WHERE status = 'PENDING_SETUP' AND expires_at < NOW();
    
    -- Cleanup old rate limit entries (older than 24 hours)
    DELETE FROM rate_limits 
    WHERE window_end < DATE_SUB(NOW(), INTERVAL 24 HOUR);
END$$

DELIMITER ;

-- Create triggers for audit logging

DELIMITER $$

CREATE TRIGGER IF NOT EXISTS user_roles_audit 
AFTER UPDATE ON user_roles
FOR EACH ROW
BEGIN
    IF OLD.status != NEW.status THEN
        INSERT INTO security_events (id, event_type, user_id, title, description, occurred_at)
        VALUES (
            UUID(),
            CASE WHEN NEW.status = 'REVOKED' THEN 'ROLE_REVOKED' ELSE 'ROLE_STATUS_CHANGED' END,
            NEW.user_id,
            'Role Status Changed',
            CONCAT('Role status changed from ', OLD.status, ' to ', NEW.status),
            NOW()
        );
    END IF;
END$$

CREATE TRIGGER IF NOT EXISTS two_factor_auth_audit
AFTER UPDATE ON two_factor_auth
FOR EACH ROW
BEGIN
    IF OLD.status != NEW.status THEN
        INSERT INTO security_events (id, event_type, user_id, title, description, occurred_at)
        VALUES (
            UUID(),
            CASE 
                WHEN NEW.status = 'ENABLED' THEN 'MFA_ENABLED'
                WHEN NEW.status = 'DISABLED' THEN 'MFA_DISABLED'
                ELSE 'MFA_STATUS_CHANGED'
            END,
            NEW.user_id,
            'MFA Status Changed',
            CONCAT('MFA status changed from ', OLD.status, ' to ', NEW.status),
            NOW()
        );
    END IF;
END$$

DELIMITER ;

-- Initial cleanup event (run once)
CALL CleanupExpiredSessions();