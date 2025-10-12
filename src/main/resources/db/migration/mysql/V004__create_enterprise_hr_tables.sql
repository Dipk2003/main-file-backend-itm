-- =============================================================================
-- V004__create_enterprise_hr_tables.sql
-- Enterprise HR Management System Tables
-- As per ENTERPRISE_ARCHITECTURE_README.md specifications
-- =============================================================================

-- Employee Profiles Table (For internal staff)
CREATE TABLE IF NOT EXISTS employee_profiles (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    user_id BIGINT NOT NULL,
    employee_id VARCHAR(20) UNIQUE NOT NULL,
    department VARCHAR(100),
    job_title VARCHAR(100),
    manager_id BIGINT,
    hire_date DATE,
    salary DECIMAL(12,2),
    employment_type VARCHAR(20) DEFAULT 'FULL_TIME', -- FULL_TIME, PART_TIME, CONTRACT, INTERN
    status VARCHAR(20) DEFAULT 'ACTIVE', -- ACTIVE, INACTIVE, TERMINATED, ON_LEAVE
    emergency_contact_name VARCHAR(255),
    emergency_contact_phone VARCHAR(20),
    address_line1 VARCHAR(255),
    address_line2 VARCHAR(255),
    city VARCHAR(100),
    state VARCHAR(100),
    postal_code VARCHAR(20),
    country VARCHAR(100) DEFAULT 'India',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Foreign key constraints
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (manager_id) REFERENCES users(id) ON DELETE SET NULL,
    
    -- Indexes for performance
    INDEX idx_employee_user_id (user_id),
    INDEX idx_employee_id (employee_id),
    INDEX idx_employee_department (department),
    INDEX idx_employee_status (status),
    INDEX idx_employee_manager (manager_id),
    INDEX idx_employee_hire_date (hire_date)
);

-- Time Tracking System
CREATE TABLE IF NOT EXISTS time_tracking (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    user_id BIGINT NOT NULL,
    employee_id VARCHAR(20),
    date DATE NOT NULL,
    clock_in DATETIME,
    clock_out DATETIME,
    break_start DATETIME,
    break_end DATETIME,
    break_duration INTEGER DEFAULT 0, -- in minutes
    total_hours DECIMAL(4,2),
    overtime_hours DECIMAL(4,2) DEFAULT 0.00,
    status VARCHAR(20) DEFAULT 'PENDING', -- PENDING, APPROVED, REJECTED, IN_PROGRESS
    work_location VARCHAR(50) DEFAULT 'OFFICE', -- OFFICE, REMOTE, CLIENT_SITE
    location_latitude DECIMAL(10, 6),
    location_longitude DECIMAL(10, 6),
    ip_address VARCHAR(45), -- Support IPv6
    device_info TEXT,
    notes TEXT,
    approved_by BIGINT,
    approved_at DATETIME,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Foreign key constraints
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (approved_by) REFERENCES users(id) ON DELETE SET NULL,
    
    -- Indexes for performance
    INDEX idx_time_tracking_user_date (user_id, date),
    INDEX idx_time_tracking_employee_date (employee_id, date),
    INDEX idx_time_tracking_date (date),
    INDEX idx_time_tracking_status (status),
    INDEX idx_time_tracking_location (location_latitude, location_longitude)
);

-- Employee Departments Table
CREATE TABLE IF NOT EXISTS departments (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    name VARCHAR(100) UNIQUE NOT NULL,
    code VARCHAR(20) UNIQUE NOT NULL,
    description TEXT,
    head_id BIGINT, -- Department head
    budget DECIMAL(15,2),
    location VARCHAR(255),
    status VARCHAR(20) DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Foreign key constraints
    FOREIGN KEY (head_id) REFERENCES users(id) ON DELETE SET NULL,
    
    -- Indexes
    INDEX idx_department_name (name),
    INDEX idx_department_code (code),
    INDEX idx_department_head (head_id),
    INDEX idx_department_status (status)
);

-- Employee Leave Management
CREATE TABLE IF NOT EXISTS employee_leaves (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    user_id BIGINT NOT NULL,
    employee_id VARCHAR(20),
    leave_type VARCHAR(50) NOT NULL, -- ANNUAL, SICK, EMERGENCY, MATERNITY, PATERNITY, UNPAID
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_days INTEGER NOT NULL,
    reason TEXT NOT NULL,
    status VARCHAR(20) DEFAULT 'PENDING', -- PENDING, APPROVED, REJECTED, CANCELLED
    applied_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    reviewed_by BIGINT,
    reviewed_at DATETIME,
    review_comments TEXT,
    emergency_contact_during_leave VARCHAR(20),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Foreign key constraints
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (reviewed_by) REFERENCES users(id) ON DELETE SET NULL,
    
    -- Indexes
    INDEX idx_leave_user_id (user_id),
    INDEX idx_leave_employee_id (employee_id),
    INDEX idx_leave_dates (start_date, end_date),
    INDEX idx_leave_status (status),
    INDEX idx_leave_type (leave_type)
);

-- Employee Performance Reviews
CREATE TABLE IF NOT EXISTS performance_reviews (
    id CHAR(36) PRIMARY KEY DEFAULT (UUID()),
    employee_id BIGINT NOT NULL,
    reviewer_id BIGINT NOT NULL,
    review_period_start DATE NOT NULL,
    review_period_end DATE NOT NULL,
    overall_rating DECIMAL(3,2), -- 1.00 to 10.00
    goals_achievement_rating DECIMAL(3,2),
    technical_skills_rating DECIMAL(3,2),
    communication_rating DECIMAL(3,2),
    teamwork_rating DECIMAL(3,2),
    leadership_rating DECIMAL(3,2),
    strengths TEXT,
    areas_for_improvement TEXT,
    goals_for_next_period TEXT,
    reviewer_comments TEXT,
    employee_comments TEXT,
    status VARCHAR(20) DEFAULT 'DRAFT', -- DRAFT, SUBMITTED, REVIEWED, APPROVED, PUBLISHED
    review_date DATE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    -- Foreign key constraints
    FOREIGN KEY (employee_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (reviewer_id) REFERENCES users(id) ON DELETE CASCADE,
    
    -- Indexes
    INDEX idx_performance_employee (employee_id),
    INDEX idx_performance_reviewer (reviewer_id),
    INDEX idx_performance_period (review_period_start, review_period_end),
    INDEX idx_performance_status (status),
    INDEX idx_performance_rating (overall_rating)
);

-- Insert default departments
INSERT IGNORE INTO departments (id, name, code, description, status) VALUES
(UUID(), 'Information Technology', 'IT', 'Technology and software development', 'ACTIVE'),
(UUID(), 'Human Resources', 'HR', 'Human resources and employee relations', 'ACTIVE'),
(UUID(), 'Finance', 'FIN', 'Financial planning and accounting', 'ACTIVE'),
(UUID(), 'Marketing', 'MKT', 'Marketing and business development', 'ACTIVE'),
(UUID(), 'Operations', 'OPS', 'Operations and customer support', 'ACTIVE'),
(UUID(), 'Sales', 'SALES', 'Sales and client relations', 'ACTIVE');

-- Create HR admin user if not exists
INSERT IGNORE INTO users (name, email, phone, password, role, is_verified, is_active)
VALUES ('HR Manager', 'hr@indiantrademart.com', '+91-7777777777', 
        '$2a$10$N.zmdr9k7uOCQb376NoUnuTL8rTeQM7nxkRnE5qmj6oWkI6ckNLce', 
        'HR_MANAGER', true, true);

-- Create employee portal admin
INSERT IGNORE INTO users (name, email, phone, password, role, is_verified, is_active)
VALUES ('Employee Portal Admin', 'portal@indiantrademart.com', '+91-6666666666', 
        '$2a$10$N.zmdr9k7uOCQb376NoUnuTL8rTeQM7nxkRnE5qmj6oWkI6ckNLce', 
        'EMPLOYEE', true, true);