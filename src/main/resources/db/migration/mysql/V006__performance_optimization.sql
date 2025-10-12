-- =============================================================================
-- V006__performance_optimization.sql
-- Database Performance Optimization
-- Create additional indexes, constraints, and optimizations
-- =============================================================================

-- Optimize existing tables with additional performance indexes

-- Enhanced Users table indexes
DROP INDEX IF EXISTS idx_users_created_at ON users;
CREATE INDEX idx_users_created_at ON users(created_at DESC);
CREATE INDEX idx_users_active_role ON users(is_active, role, created_at);
CREATE INDEX idx_users_verified_active ON users(is_verified, is_active);
CREATE INDEX idx_users_city_state ON users(city, state);

-- Vendors table optimizations
DROP INDEX IF EXISTS idx_vendors_created_at ON vendors;
DROP INDEX IF EXISTS idx_vendors_verified ON vendors;
CREATE INDEX idx_vendors_verified_status ON vendors(is_verified, status, created_at);
CREATE INDEX idx_vendors_email_verified ON vendors(email, is_verified);
CREATE INDEX idx_vendors_type_status ON vendors(vendor_type, status);

-- Buyers table optimizations  
DROP INDEX IF EXISTS idx_buyers_created_at ON buyers;
DROP INDEX IF EXISTS idx_buyers_verified ON buyers;
CREATE INDEX idx_buyers_verified_status ON buyers(is_verified, status, created_at);
CREATE INDEX idx_buyers_email_verified ON buyers(email, is_verified);
CREATE INDEX idx_buyers_type_status ON buyers(buyer_type, status);
CREATE INDEX idx_buyers_premium ON buyers(is_premium, status);

-- Products table optimizations (if exists)
-- Note: These will be created only if the products table exists
SET @table_exists = (
    SELECT COUNT(*)
    FROM information_schema.tables 
    WHERE table_schema = DATABASE() 
    AND table_name = 'products'
);

SET @sql = IF(@table_exists > 0,
    'CREATE INDEX IF NOT EXISTS idx_products_status_featured ON products(status, is_featured, created_at DESC)',
    'SELECT "Products table does not exist, skipping product indexes"'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF(@table_exists > 0,
    'CREATE INDEX IF NOT EXISTS idx_products_vendor_status ON products(vendor_id, status, created_at DESC)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF(@table_exists > 0,
    'CREATE INDEX IF NOT EXISTS idx_products_category_price ON products(category_id, price, status)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Orders table optimizations (if exists)
SET @table_exists = (
    SELECT COUNT(*)
    FROM information_schema.tables 
    WHERE table_schema = DATABASE() 
    AND table_name = 'orders'
);

SET @sql = IF(@table_exists > 0,
    'CREATE INDEX IF NOT EXISTS idx_orders_buyer_status_date ON orders(buyer_id, status, created_at DESC)',
    'SELECT "Orders table does not exist, skipping order indexes"'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF(@table_exists > 0,
    'CREATE INDEX IF NOT EXISTS idx_orders_vendor_status_date ON orders(vendor_id, status, created_at DESC)',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Add database constraints for data integrity

-- Ensure email formats are valid (basic validation)
ALTER TABLE users ADD CONSTRAINT chk_users_email_format 
CHECK (email REGEXP '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$');

ALTER TABLE vendors ADD CONSTRAINT chk_vendors_email_format 
CHECK (email REGEXP '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$');

ALTER TABLE buyers ADD CONSTRAINT chk_buyers_email_format 
CHECK (email REGEXP '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$');

-- Ensure phone numbers are in valid format (Indian format)
ALTER TABLE users ADD CONSTRAINT chk_users_phone_format 
CHECK (phone IS NULL OR phone REGEXP '^\\+?[0-9]{10,15}$');

-- Ensure roles are valid
ALTER TABLE users ADD CONSTRAINT chk_users_role_valid 
CHECK (role IN ('USER', 'BUYER', 'VENDOR', 'SELLER', 'ADMIN', 'SUPER_ADMIN', 'HR_MANAGER', 'EMPLOYEE', 'SUPPORT', 'DATA_ENTRY'));

-- Ensure employee salaries are reasonable
ALTER TABLE employee_profiles ADD CONSTRAINT chk_employee_salary_positive 
CHECK (salary IS NULL OR salary > 0);

-- Ensure time tracking hours are realistic
ALTER TABLE time_tracking ADD CONSTRAINT chk_time_tracking_hours_valid 
CHECK (total_hours IS NULL OR (total_hours >= 0 AND total_hours <= 24));

ALTER TABLE time_tracking ADD CONSTRAINT chk_time_tracking_overtime_valid 
CHECK (overtime_hours IS NULL OR (overtime_hours >= 0 AND overtime_hours <= 12));

-- Ensure performance ratings are within valid range
ALTER TABLE performance_reviews ADD CONSTRAINT chk_performance_rating_range 
CHECK (overall_rating IS NULL OR (overall_rating >= 1.00 AND overall_rating <= 10.00));

-- Ensure leave days are positive
ALTER TABLE employee_leaves ADD CONSTRAINT chk_leave_days_positive 
CHECK (total_days > 0);

-- Create stored procedures for common queries

DELIMITER //

-- Procedure to get employee dashboard data
CREATE PROCEDURE IF NOT EXISTS GetEmployeeDashboardData(IN emp_user_id BIGINT)
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;
    
    START TRANSACTION;
    
    -- Get employee profile
    SELECT 
        ep.*,
        u.name, u.email, u.phone,
        d.name as department_name,
        CONCAT(m.name) as manager_name
    FROM employee_profiles ep
    JOIN users u ON ep.user_id = u.id
    LEFT JOIN departments d ON ep.department = d.code
    LEFT JOIN users m ON ep.manager_id = m.id
    WHERE ep.user_id = emp_user_id;
    
    -- Get recent time tracking
    SELECT * FROM time_tracking 
    WHERE user_id = emp_user_id 
    ORDER BY date DESC 
    LIMIT 7;
    
    -- Get pending leave requests
    SELECT * FROM employee_leaves 
    WHERE user_id = emp_user_id AND status = 'PENDING'
    ORDER BY applied_at DESC;
    
    COMMIT;
END//

-- Procedure to get HR dashboard summary
CREATE PROCEDURE IF NOT EXISTS GetHRDashboardSummary()
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;
    
    START TRANSACTION;
    
    -- Employee statistics
    SELECT 
        COUNT(*) as total_employees,
        SUM(CASE WHEN status = 'ACTIVE' THEN 1 ELSE 0 END) as active_employees,
        SUM(CASE WHEN status = 'ON_LEAVE' THEN 1 ELSE 0 END) as employees_on_leave,
        COUNT(DISTINCT department) as total_departments
    FROM employee_profiles;
    
    -- Recent activities
    SELECT 
        al.*,
        u.name as user_name
    FROM activity_logs al
    LEFT JOIN users u ON al.user_id = u.id
    WHERE al.timestamp >= DATE_SUB(NOW(), INTERVAL 24 HOUR)
    ORDER BY al.timestamp DESC
    LIMIT 10;
    
    -- Pending leave requests
    SELECT COUNT(*) as pending_leave_requests
    FROM employee_leaves 
    WHERE status = 'PENDING';
    
    COMMIT;
END//

-- Procedure to clean up old audit logs (for maintenance)
CREATE PROCEDURE IF NOT EXISTS CleanupOldAuditLogs(IN retention_days INT)
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;
    
    START TRANSACTION;
    
    -- Clean up old activity logs
    DELETE FROM activity_logs 
    WHERE created_at < DATE_SUB(NOW(), INTERVAL retention_days DAY);
    
    -- Clean up old security events (keep high severity events longer)
    DELETE FROM security_events 
    WHERE created_at < DATE_SUB(NOW(), INTERVAL retention_days DAY)
    AND severity NOT IN ('HIGH', 'CRITICAL');
    
    -- Clean up old failed login attempts
    DELETE FROM failed_login_attempts 
    WHERE created_at < DATE_SUB(NOW(), INTERVAL 30 DAY);
    
    -- Clean up old system health logs
    DELETE FROM system_health_logs 
    WHERE created_at < DATE_SUB(NOW(), INTERVAL retention_days DAY);
    
    COMMIT;
    
    SELECT ROW_COUNT() as cleaned_records;
END//

DELIMITER ;

-- Create triggers for automatic audit logging

DELIMITER //

-- User changes audit trigger
CREATE TRIGGER IF NOT EXISTS tr_users_audit_update
AFTER UPDATE ON users
FOR EACH ROW
BEGIN
    INSERT INTO data_change_logs (
        table_name, record_id, operation, user_id, 
        old_values, new_values, occurred_at
    ) VALUES (
        'users', 
        NEW.id, 
        'UPDATE',
        NEW.id,
        JSON_OBJECT(
            'name', OLD.name,
            'email', OLD.email,
            'phone', OLD.phone,
            'role', OLD.role,
            'is_verified', OLD.is_verified,
            'is_active', OLD.is_active
        ),
        JSON_OBJECT(
            'name', NEW.name,
            'email', NEW.email,
            'phone', NEW.phone,
            'role', NEW.role,
            'is_verified', NEW.is_verified,
            'is_active', NEW.is_active
        ),
        NOW()
    );
END//

-- Employee profile changes audit trigger
CREATE TRIGGER IF NOT EXISTS tr_employee_profiles_audit_update
AFTER UPDATE ON employee_profiles
FOR EACH ROW
BEGIN
    INSERT INTO data_change_logs (
        table_name, record_id, operation, user_id, 
        old_values, new_values, occurred_at
    ) VALUES (
        'employee_profiles', 
        NEW.id, 
        'UPDATE',
        NEW.user_id,
        JSON_OBJECT(
            'department', OLD.department,
            'job_title', OLD.job_title,
            'salary', OLD.salary,
            'status', OLD.status,
            'manager_id', OLD.manager_id
        ),
        JSON_OBJECT(
            'department', NEW.department,
            'job_title', NEW.job_title,
            'salary', NEW.salary,
            'status', NEW.status,
            'manager_id', NEW.manager_id
        ),
        NOW()
    );
END//

DELIMITER ;

-- Performance analysis views

-- Create view for user activity summary
CREATE OR REPLACE VIEW user_activity_summary AS
SELECT 
    u.id,
    u.name,
    u.email,
    u.role,
    COUNT(al.id) as total_activities,
    MAX(al.timestamp) as last_activity,
    COUNT(CASE WHEN al.timestamp >= DATE_SUB(NOW(), INTERVAL 7 DAY) THEN 1 END) as activities_last_7_days,
    COUNT(CASE WHEN al.is_suspicious = TRUE THEN 1 END) as suspicious_activities
FROM users u
LEFT JOIN activity_logs al ON u.id = al.user_id
GROUP BY u.id, u.name, u.email, u.role;

-- Create view for department performance
CREATE OR REPLACE VIEW department_performance AS
SELECT 
    d.name as department_name,
    d.code as department_code,
    COUNT(ep.id) as total_employees,
    AVG(ep.salary) as avg_salary,
    COUNT(CASE WHEN ep.status = 'ACTIVE' THEN 1 END) as active_employees,
    COUNT(el.id) as total_leave_requests,
    AVG(pr.overall_rating) as avg_performance_rating
FROM departments d
LEFT JOIN employee_profiles ep ON d.code = ep.department
LEFT JOIN employee_leaves el ON ep.user_id = el.user_id
LEFT JOIN performance_reviews pr ON ep.user_id = pr.employee_id
GROUP BY d.id, d.name, d.code;

-- Add table comments for documentation
ALTER TABLE employee_profiles COMMENT = 'Enterprise HR - Employee profiles and employment details';
ALTER TABLE time_tracking COMMENT = 'Enterprise HR - Employee time tracking and attendance';
ALTER TABLE departments COMMENT = 'Enterprise HR - Department management';
ALTER TABLE employee_leaves COMMENT = 'Enterprise HR - Employee leave management';
ALTER TABLE performance_reviews COMMENT = 'Enterprise HR - Employee performance review system';
ALTER TABLE activity_logs COMMENT = 'Enterprise Security - Comprehensive audit logging';
ALTER TABLE security_events COMMENT = 'Enterprise Security - Security event monitoring';
ALTER TABLE user_sessions COMMENT = 'Enterprise Security - Session management and tracking';
ALTER TABLE failed_login_attempts COMMENT = 'Enterprise Security - Failed login attempt monitoring';
ALTER TABLE system_health_logs COMMENT = 'Enterprise Monitoring - System health and performance';
ALTER TABLE rate_limit_logs COMMENT = 'Enterprise Security - API rate limiting and abuse prevention';
ALTER TABLE data_change_logs COMMENT = 'Enterprise Compliance - Data change audit trail';

-- Optimize table engine and charset
ALTER TABLE activity_logs ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
ALTER TABLE security_events ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
ALTER TABLE user_sessions ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
ALTER TABLE employee_profiles ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
ALTER TABLE time_tracking ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;