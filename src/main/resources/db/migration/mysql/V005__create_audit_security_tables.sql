-- =============================================================================
-- V005__create_audit_security_tables.sql
-- Enterprise Audit Logging and Security Monitoring System
-- As per ENTERPRISE_ARCHITECTURE_README.md specifications
-- =============================================================================

-- Comprehensive Activity Logs / Audit Trail
CREATE TABLE IF NOT EXISTS activity_logs (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    user_id BIGINT,
    session_id VARCHAR(255),
    action VARCHAR(100) NOT NULL,
    resource_type VARCHAR(50), -- USER, PRODUCT, ORDER, VENDOR, etc.
    resource_id VARCHAR(100),
    subdomain VARCHAR(50),
    description TEXT,
    details JSON, -- Store additional metadata
    severity VARCHAR(20) DEFAULT 'INFO', -- DEBUG, INFO, WARN, ERROR, CRITICAL
    
    -- Request/Response Information
    http_method VARCHAR(10),
    request_url TEXT,
    request_headers JSON,
    request_body JSON,
    response_status INTEGER,
    response_time_ms INTEGER,
    
    -- User Context
    ip_address VARCHAR(45), -- IPv6 support
    user_agent TEXT,
    device_fingerprint VARCHAR(255),
    geolocation VARCHAR(100), -- City, Country
    
    -- Security Context
    is_suspicious BOOLEAN DEFAULT FALSE,
    risk_score INTEGER DEFAULT 0, -- 0-100 risk score
    security_event_type VARCHAR(50), -- LOGIN_ATTEMPT, PASSWORD_CHANGE, etc.
    
    -- Timestamps
    timestamp DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3), -- Microsecond precision
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    
    -- Foreign key constraints
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
    
    -- Indexes for audit queries and performance
    INDEX idx_activity_logs_user_id (user_id),
    INDEX idx_activity_logs_action (action),
    INDEX idx_activity_logs_resource (resource_type, resource_id),
    INDEX idx_activity_logs_subdomain (subdomain),
    INDEX idx_activity_logs_timestamp (timestamp),
    INDEX idx_activity_logs_severity (severity),
    INDEX idx_activity_logs_suspicious (is_suspicious),
    INDEX idx_activity_logs_security_event (security_event_type),
    INDEX idx_activity_logs_ip (ip_address),
    INDEX idx_activity_logs_user_timestamp (user_id, timestamp)
);

-- Session Management Table
CREATE TABLE IF NOT EXISTS user_sessions (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    user_id BIGINT NOT NULL,
    session_token VARCHAR(255) UNIQUE NOT NULL,
    refresh_token VARCHAR(255) UNIQUE NOT NULL,
    subdomain VARCHAR(50),
    device_id VARCHAR(255),
    device_type VARCHAR(50), -- WEB, MOBILE, TABLET, DESKTOP_APP
    browser VARCHAR(100),
    operating_system VARCHAR(100),
    ip_address VARCHAR(45),
    user_agent TEXT,
    geolocation VARCHAR(100),
    is_active BOOLEAN DEFAULT TRUE,
    last_activity DATETIME DEFAULT CURRENT_TIMESTAMP,
    expires_at DATETIME NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Security flags
    is_suspicious BOOLEAN DEFAULT FALSE,
    mfa_verified BOOLEAN DEFAULT FALSE,
    device_trusted BOOLEAN DEFAULT FALSE,
    concurrent_sessions_count INTEGER DEFAULT 1,
    
    -- Foreign key constraints
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    
    -- Indexes for session queries
    INDEX idx_sessions_user_id (user_id),
    INDEX idx_sessions_session_token (session_token),
    INDEX idx_sessions_refresh_token (refresh_token),
    INDEX idx_sessions_active (is_active),
    INDEX idx_sessions_expires_at (expires_at),
    INDEX idx_sessions_last_activity (last_activity),
    INDEX idx_sessions_device (device_id),
    INDEX idx_sessions_ip (ip_address),
    INDEX idx_sessions_suspicious (is_suspicious)
);

-- Security Events Table (Dedicated for security monitoring)
CREATE TABLE IF NOT EXISTS security_events (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    event_type VARCHAR(50) NOT NULL, -- LOGIN_SUCCESS, LOGIN_FAILURE, PASSWORD_CHANGE, SUSPICIOUS_ACTIVITY, etc.
    severity VARCHAR(20) NOT NULL, -- LOW, MEDIUM, HIGH, CRITICAL
    user_id BIGINT,
    session_id VARCHAR(255),
    
    -- Event Details
    title VARCHAR(255) NOT NULL,
    description TEXT,
    metadata JSON,
    
    -- Context Information
    ip_address VARCHAR(45),
    user_agent TEXT,
    subdomain VARCHAR(50),
    endpoint VARCHAR(255),
    
    -- Risk Assessment
    risk_score INTEGER DEFAULT 0, -- 0-100
    is_blocked BOOLEAN DEFAULT FALSE,
    requires_investigation BOOLEAN DEFAULT FALSE,
    
    -- Response Information
    action_taken VARCHAR(100), -- NONE, LOGGED, BLOCKED, USER_NOTIFIED, ADMIN_ALERTED
    automated_response BOOLEAN DEFAULT FALSE,
    
    -- Investigation
    investigated BOOLEAN DEFAULT FALSE,
    investigated_by BIGINT,
    investigated_at DATETIME,
    investigation_notes TEXT,
    resolved BOOLEAN DEFAULT FALSE,
    
    -- Timestamps
    occurred_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Foreign key constraints
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
    FOREIGN KEY (investigated_by) REFERENCES users(id) ON DELETE SET NULL,
    
    -- Indexes for security monitoring
    INDEX idx_security_events_type (event_type),
    INDEX idx_security_events_severity (severity),
    INDEX idx_security_events_user_id (user_id),
    INDEX idx_security_events_occurred_at (occurred_at),
    INDEX idx_security_events_risk_score (risk_score),
    INDEX idx_security_events_blocked (is_blocked),
    INDEX idx_security_events_investigation (requires_investigation),
    INDEX idx_security_events_resolved (resolved),
    INDEX idx_security_events_ip (ip_address),
    INDEX idx_security_events_subdomain (subdomain)
);

-- Failed Login Attempts (Security monitoring)
CREATE TABLE IF NOT EXISTS failed_login_attempts (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    email_or_phone VARCHAR(255) NOT NULL,
    ip_address VARCHAR(45) NOT NULL,
    user_agent TEXT,
    attempt_count INTEGER DEFAULT 1,
    last_attempt DATETIME DEFAULT CURRENT_TIMESTAMP,
    is_blocked BOOLEAN DEFAULT FALSE,
    blocked_until DATETIME,
    failure_reason VARCHAR(100), -- INVALID_CREDENTIALS, ACCOUNT_LOCKED, USER_NOT_FOUND, etc.
    subdomain VARCHAR(50),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Indexes for monitoring
    INDEX idx_failed_login_email (email_or_phone),
    INDEX idx_failed_login_ip (ip_address),
    INDEX idx_failed_login_blocked (is_blocked),
    INDEX idx_failed_login_last_attempt (last_attempt),
    INDEX idx_failed_login_subdomain (subdomain),
    UNIQUE KEY unique_email_ip (email_or_phone, ip_address)
);

-- System Health Monitoring
CREATE TABLE IF NOT EXISTS system_health_logs (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    service_name VARCHAR(100) NOT NULL,
    health_status VARCHAR(20) NOT NULL, -- HEALTHY, DEGRADED, UNHEALTHY, DOWN
    response_time_ms INTEGER,
    memory_usage_mb INTEGER,
    cpu_usage_percent DECIMAL(5,2),
    disk_usage_percent DECIMAL(5,2),
    active_connections INTEGER,
    error_rate DECIMAL(5,2), -- Percentage
    throughput_rpm INTEGER, -- Requests per minute
    
    -- Additional metrics
    metrics JSON,
    error_details TEXT,
    
    -- Alerting
    alert_sent BOOLEAN DEFAULT FALSE,
    alert_sent_at DATETIME,
    
    -- Timestamps
    check_timestamp DATETIME DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    
    -- Indexes for monitoring
    INDEX idx_health_service (service_name),
    INDEX idx_health_status (health_status),
    INDEX idx_health_timestamp (check_timestamp),
    INDEX idx_health_alert (alert_sent),
    INDEX idx_health_service_timestamp (service_name, check_timestamp)
);

-- API Rate Limiting
CREATE TABLE IF NOT EXISTS rate_limit_logs (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    identifier VARCHAR(255) NOT NULL, -- IP address, user_id, or API key
    identifier_type VARCHAR(20) NOT NULL, -- IP, USER, API_KEY
    endpoint VARCHAR(255) NOT NULL,
    request_count INTEGER DEFAULT 1,
    window_start DATETIME NOT NULL,
    window_end DATETIME NOT NULL,
    limit_exceeded BOOLEAN DEFAULT FALSE,
    blocked_requests INTEGER DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Indexes for rate limiting
    INDEX idx_rate_limit_identifier (identifier, identifier_type),
    INDEX idx_rate_limit_endpoint (endpoint),
    INDEX idx_rate_limit_window (window_start, window_end),
    INDEX idx_rate_limit_exceeded (limit_exceeded),
    UNIQUE KEY unique_rate_limit (identifier, endpoint, window_start)
);

-- Data Change Logs (For compliance and debugging)
CREATE TABLE IF NOT EXISTS data_change_logs (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    table_name VARCHAR(100) NOT NULL,
    record_id VARCHAR(100) NOT NULL,
    operation VARCHAR(10) NOT NULL, -- INSERT, UPDATE, DELETE
    user_id BIGINT,
    
    -- Change details
    old_values JSON,
    new_values JSON,
    changed_fields JSON, -- Array of field names that changed
    
    -- Context
    reason VARCHAR(255), -- Business reason for change
    source VARCHAR(50), -- WEB, API, ADMIN_PANEL, SYSTEM
    ip_address VARCHAR(45),
    user_agent TEXT,
    
    -- Timestamps
    occurred_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    
    -- Foreign key constraints
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
    
    -- Indexes for data audit
    INDEX idx_data_change_table (table_name),
    INDEX idx_data_change_record (table_name, record_id),
    INDEX idx_data_change_operation (operation),
    INDEX idx_data_change_user (user_id),
    INDEX idx_data_change_occurred (occurred_at),
    INDEX idx_data_change_source (source)
);

-- Create indexes for enhanced performance on large audit tables
-- Composite indexes for common query patterns
CREATE INDEX IF NOT EXISTS idx_activity_logs_user_action_timestamp 
ON activity_logs(user_id, action, timestamp);

CREATE INDEX IF NOT EXISTS idx_security_events_type_severity_occurred 
ON security_events(event_type, severity, occurred_at);

CREATE INDEX IF NOT EXISTS idx_sessions_user_active_expires 
ON user_sessions(user_id, is_active, expires_at);

-- Create a view for recent security events (last 24 hours)
CREATE OR REPLACE VIEW recent_security_events AS
SELECT 
    se.*,
    u.name as user_name,
    u.email as user_email
FROM security_events se
LEFT JOIN users u ON se.user_id = u.id
WHERE se.occurred_at >= DATE_SUB(NOW(), INTERVAL 24 HOUR)
ORDER BY se.occurred_at DESC;