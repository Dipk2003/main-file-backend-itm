package com.itech.itech_backend.modules.hr.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.math.BigDecimal;

/**
 * Enterprise HR Management Service
 * - Employee profile management
 * - Time tracking and attendance
 * - Leave management
 * - Performance reviews
 * - Department management
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EnterpriseHRService {

    private final JdbcTemplate jdbcTemplate;
    
    /**
     * Create employee profile
     */
    @Transactional
    public String createEmployeeProfile(Long userId, EmployeeProfileRequest request) {
        try {
            String employeeId = generateEmployeeId(request.getDepartment());
            String profileId = UUID.randomUUID().toString();
            
            String sql = """
                INSERT INTO employee_profiles (
                    id, user_id, employee_id, department, job_title, manager_id,
                    hire_date, salary, employment_type, status, emergency_contact_name,
                    emergency_contact_phone, address_line1, address_line2, city, 
                    state, postal_code, country
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
            
            jdbcTemplate.update(sql,
                profileId,
                userId,
                employeeId,
                request.getDepartment(),
                request.getJobTitle(),
                request.getManagerId(),
                request.getHireDate(),
                request.getSalary(),
                request.getEmploymentType(),
                "ACTIVE",
                request.getEmergencyContactName(),
                request.getEmergencyContactPhone(),
                request.getAddressLine1(),
                request.getAddressLine2(),
                request.getCity(),
                request.getState(),
                request.getPostalCode(),
                request.getCountry()
            );
            
            log.info("Employee profile created: {} for user {}", employeeId, userId);
            return employeeId;
            
        } catch (Exception e) {
            log.error("Failed to create employee profile for user {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Failed to create employee profile", e);
        }
    }
    
    /**
     * Get employee dashboard data
     */
    public EmployeeDashboardData getEmployeeDashboardData(Long userId) {
        try {
            // Get employee profile
            EmployeeProfile profile = getEmployeeProfile(userId);
            if (profile == null) {
                throw new RuntimeException("Employee profile not found for user: " + userId);
            }
            
            // Get recent time tracking
            List<TimeTrackingEntry> recentTimeTracking = getRecentTimeTracking(userId, 7);
            
            // Get pending leave requests
            List<LeaveRequest> pendingLeaves = getPendingLeaveRequests(userId);
            
            // Get team information if manager
            List<EmployeeProfile> teamMembers = isManager(userId) ? getTeamMembers(userId) : Collections.emptyList();
            
            // Get department information
            Department department = getDepartmentInfo(profile.getDepartment());
            
            // Calculate statistics
            Map<String, Object> statistics = calculateEmployeeStatistics(userId);
            
            return EmployeeDashboardData.builder()
                    .profile(profile)
                    .recentTimeTracking(recentTimeTracking)
                    .pendingLeaves(pendingLeaves)
                    .teamMembers(teamMembers)
                    .department(department)
                    .statistics(statistics)
                    .build();
                    
        } catch (Exception e) {
            log.error("Failed to get employee dashboard data for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to get employee dashboard data", e);
        }
    }
    
    /**
     * Get HR dashboard summary
     */
    public HRDashboardSummary getHRDashboardSummary() {
        try {
            // Employee statistics
            Map<String, Object> employeeStats = jdbcTemplate.queryForMap("""
                SELECT 
                    COUNT(*) as total_employees,
                    SUM(CASE WHEN status = 'ACTIVE' THEN 1 ELSE 0 END) as active_employees,
                    SUM(CASE WHEN status = 'ON_LEAVE' THEN 1 ELSE 0 END) as employees_on_leave,
                    COUNT(DISTINCT department) as total_departments
                FROM employee_profiles
                """);
            
            // Recent activities
            List<Map<String, Object>> recentActivities = jdbcTemplate.queryForList("""
                SELECT 
                    al.*,
                    u.name as user_name
                FROM activity_logs al
                LEFT JOIN users u ON al.user_id = u.id
                WHERE al.timestamp >= DATE_SUB(NOW(), INTERVAL 24 HOUR)
                AND al.resource_type IN ('EMPLOYEE', 'TIME_TRACKING', 'LEAVE')
                ORDER BY al.timestamp DESC
                LIMIT 10
                """);
            
            // Pending approvals
            int pendingLeaveRequests = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM employee_leaves WHERE status = 'PENDING'", 
                Integer.class
            );
            
            // Department breakdown
            List<Map<String, Object>> departmentBreakdown = jdbcTemplate.queryForList("""
                SELECT 
                    d.name as department_name,
                    COUNT(ep.id) as employee_count,
                    AVG(ep.salary) as avg_salary
                FROM departments d
                LEFT JOIN employee_profiles ep ON d.code = ep.department
                WHERE ep.status = 'ACTIVE'
                GROUP BY d.id, d.name
                ORDER BY employee_count DESC
                """);
                
            return HRDashboardSummary.builder()
                    .totalEmployees(((Number) employeeStats.get("total_employees")).intValue())
                    .activeEmployees(((Number) employeeStats.get("active_employees")).intValue())
                    .employeesOnLeave(((Number) employeeStats.get("employees_on_leave")).intValue())
                    .totalDepartments(((Number) employeeStats.get("total_departments")).intValue())
                    .pendingLeaveRequests(pendingLeaveRequests)
                    .recentActivities(recentActivities)
                    .departmentBreakdown(departmentBreakdown)
                    .build();
                    
        } catch (Exception e) {
            log.error("Failed to get HR dashboard summary: {}", e.getMessage());
            throw new RuntimeException("Failed to get HR dashboard summary", e);
        }
    }
    
    /**
     * Clock in/out for time tracking
     */
    @Transactional
    public TimeTrackingEntry clockInOut(Long userId, String action, Double latitude, Double longitude, String notes) {
        try {
            LocalDate today = LocalDate.now();
            LocalDateTime now = LocalDateTime.now();
            
            // Get today's time tracking entry
            String selectSql = """
                SELECT * FROM time_tracking 
                WHERE user_id = ? AND date = ?
                ORDER BY created_at DESC LIMIT 1
                """;
            
            List<Map<String, Object>> existing = jdbcTemplate.queryForList(selectSql, userId, today);
            
            if ("CLOCK_IN".equals(action)) {
                if (!existing.isEmpty() && existing.get(0).get("clock_in") != null && existing.get(0).get("clock_out") == null) {
                    throw new RuntimeException("Already clocked in for today");
                }
                
                // Create new time tracking entry
                String insertSql = """
                    INSERT INTO time_tracking (
                        id, user_id, date, clock_in, location_latitude, 
                        location_longitude, notes, status
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """;
                
                String entryId = UUID.randomUUID().toString();
                jdbcTemplate.update(insertSql, entryId, userId, today, now, latitude, longitude, notes, "IN_PROGRESS");
                
                log.info("User {} clocked in at {}", userId, now);
                
            } else if ("CLOCK_OUT".equals(action)) {
                if (existing.isEmpty() || existing.get(0).get("clock_in") == null) {
                    throw new RuntimeException("Not clocked in today");
                }
                
                if (existing.get(0).get("clock_out") != null) {
                    throw new RuntimeException("Already clocked out for today");
                }
                
                // Update existing entry with clock out
                LocalDateTime clockIn = ((java.sql.Timestamp) existing.get(0).get("clock_in")).toLocalDateTime();
                long minutesWorked = java.time.Duration.between(clockIn, now).toMinutes();
                double hoursWorked = minutesWorked / 60.0;
                
                String updateSql = """
                    UPDATE time_tracking 
                    SET clock_out = ?, total_hours = ?, notes = CONCAT(COALESCE(notes, ''), ?, ?),
                        status = 'PENDING'
                    WHERE user_id = ? AND date = ?
                    """;
                
                jdbcTemplate.update(updateSql, now, hoursWorked, 
                    notes != null ? " | Clock Out: " + notes : "", 
                    " | Total Hours: " + String.format("%.2f", hoursWorked),
                    userId, today);
                
                log.info("User {} clocked out at {} (Total hours: {})", userId, now, hoursWorked);
            }
            
            return getLatestTimeTracking(userId);
            
        } catch (Exception e) {
            log.error("Failed to process clock in/out for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to process clock in/out: " + e.getMessage(), e);
        }
    }
    
    /**
     * Submit leave request
     */
    @Transactional
    public String submitLeaveRequest(Long userId, LeaveRequest request) {
        try {
            String leaveId = UUID.randomUUID().toString();
            
            // Calculate total days
            long totalDays = java.time.temporal.ChronoUnit.DAYS.between(request.getStartDate(), request.getEndDate()) + 1;
            
            String sql = """
                INSERT INTO employee_leaves (
                    id, user_id, leave_type, start_date, end_date, total_days,
                    reason, status, emergency_contact_during_leave
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
            
            jdbcTemplate.update(sql,
                leaveId,
                userId,
                request.getLeaveType(),
                request.getStartDate(),
                request.getEndDate(),
                totalDays,
                request.getReason(),
                "PENDING",
                request.getEmergencyContact()
            );
            
            log.info("Leave request submitted: {} for user {} ({} days)", leaveId, userId, totalDays);
            return leaveId;
            
        } catch (Exception e) {
            log.error("Failed to submit leave request for user {}: {}", userId, e.getMessage());
            throw new RuntimeException("Failed to submit leave request", e);
        }
    }
    
    /**
     * Approve/Reject leave request
     */
    @Transactional
    public void processLeaveRequest(String leaveId, Long reviewerId, String action, String comments) {
        try {
            String status = "APPROVED".equals(action) ? "APPROVED" : "REJECTED";
            
            String sql = """
                UPDATE employee_leaves 
                SET status = ?, reviewed_by = ?, reviewed_at = ?, review_comments = ?
                WHERE id = ?
                """;
            
            int updated = jdbcTemplate.update(sql, status, reviewerId, LocalDateTime.now(), comments, leaveId);
            
            if (updated == 0) {
                throw new RuntimeException("Leave request not found: " + leaveId);
            }
            
            log.info("Leave request {} {} by user {}", leaveId, status.toLowerCase(), reviewerId);
            
        } catch (Exception e) {
            log.error("Failed to process leave request {}: {}", leaveId, e.getMessage());
            throw new RuntimeException("Failed to process leave request", e);
        }
    }
    
    // Helper methods
    
    private String generateEmployeeId(String department) {
        String prefix = department != null ? department.substring(0, Math.min(3, department.length())).toUpperCase() : "EMP";
        String timestamp = String.valueOf(System.currentTimeMillis()).substring(6); // Last 7 digits
        return prefix + timestamp;
    }
    
    private EmployeeProfile getEmployeeProfile(Long userId) {
        try {
            String sql = """
                SELECT ep.*, u.name, u.email, u.phone, d.name as department_name
                FROM employee_profiles ep
                JOIN users u ON ep.user_id = u.id
                LEFT JOIN departments d ON ep.department = d.code
                WHERE ep.user_id = ?
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            if (results.isEmpty()) return null;
            
            Map<String, Object> row = results.get(0);
            return mapToEmployeeProfile(row);
            
        } catch (Exception e) {
            log.error("Failed to get employee profile for user {}: {}", userId, e.getMessage());
            return null;
        }
    }
    
    private List<TimeTrackingEntry> getRecentTimeTracking(Long userId, int days) {
        try {
            String sql = """
                SELECT * FROM time_tracking 
                WHERE user_id = ? AND date >= DATE_SUB(CURDATE(), INTERVAL ? DAY)
                ORDER BY date DESC
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId, days);
            return results.stream().map(this::mapToTimeTrackingEntry).toList();
            
        } catch (Exception e) {
            log.error("Failed to get recent time tracking for user {}: {}", userId, e.getMessage());
            return Collections.emptyList();
        }
    }
    
    private List<LeaveRequest> getPendingLeaveRequests(Long userId) {
        try {
            String sql = """
                SELECT * FROM employee_leaves 
                WHERE user_id = ? AND status = 'PENDING'
                ORDER BY applied_at DESC
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            return results.stream().map(this::mapToLeaveRequest).toList();
            
        } catch (Exception e) {
            log.error("Failed to get pending leave requests for user {}: {}", userId, e.getMessage());
            return Collections.emptyList();
        }
    }
    
    private List<EmployeeProfile> getTeamMembers(Long managerId) {
        try {
            String sql = """
                SELECT ep.*, u.name, u.email, u.phone, d.name as department_name
                FROM employee_profiles ep
                JOIN users u ON ep.user_id = u.id
                LEFT JOIN departments d ON ep.department = d.code
                WHERE ep.manager_id = ? AND ep.status = 'ACTIVE'
                ORDER BY u.name
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, managerId);
            return results.stream().map(this::mapToEmployeeProfile).toList();
            
        } catch (Exception e) {
            log.error("Failed to get team members for manager {}: {}", managerId, e.getMessage());
            return Collections.emptyList();
        }
    }
    
    private boolean isManager(Long userId) {
        try {
            String sql = "SELECT COUNT(*) FROM employee_profiles WHERE manager_id = ?";
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, userId);
            return count != null && count > 0;
        } catch (Exception e) {
            return false;
        }
    }
    
    private Department getDepartmentInfo(String departmentCode) {
        try {
            String sql = "SELECT * FROM departments WHERE code = ?";
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, departmentCode);
            
            if (results.isEmpty()) return null;
            
            Map<String, Object> row = results.get(0);
            return mapToDepartment(row);
            
        } catch (Exception e) {
            log.error("Failed to get department info for {}: {}", departmentCode, e.getMessage());
            return null;
        }
    }
    
    private Map<String, Object> calculateEmployeeStatistics(Long userId) {
        Map<String, Object> stats = new HashMap<>();
        
        try {
            // Hours worked this month
            BigDecimal hoursThisMonth = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(total_hours), 0) FROM time_tracking 
                WHERE user_id = ? AND MONTH(date) = MONTH(CURDATE()) AND YEAR(date) = YEAR(CURDATE())
                """, BigDecimal.class, userId);
            
            // Leave days taken this year
            BigDecimal leaveDaysThisYear = jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(total_days), 0) FROM employee_leaves 
                WHERE user_id = ? AND status = 'APPROVED' AND YEAR(start_date) = YEAR(CURDATE())
                """, BigDecimal.class, userId);
            
            stats.put("hoursThisMonth", hoursThisMonth.doubleValue());
            stats.put("leaveDaysThisYear", leaveDaysThisYear.intValue());
            stats.put("attendanceRate", calculateAttendanceRate(userId));
            
        } catch (Exception e) {
            log.error("Failed to calculate statistics for user {}: {}", userId, e.getMessage());
            stats.put("hoursThisMonth", 0.0);
            stats.put("leaveDaysThisYear", 0);
            stats.put("attendanceRate", 0.0);
        }
        
        return stats;
    }
    
    private double calculateAttendanceRate(Long userId) {
        try {
            // Calculate attendance rate for current month
            int workingDaysThisMonth = getWorkingDaysInCurrentMonth();
            
            Integer daysPresent = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM time_tracking 
                WHERE user_id = ? AND MONTH(date) = MONTH(CURDATE()) 
                AND YEAR(date) = YEAR(CURDATE()) AND total_hours > 0
                """, Integer.class, userId);
            
            if (workingDaysThisMonth == 0) return 100.0;
            
            return (daysPresent != null ? daysPresent : 0) * 100.0 / workingDaysThisMonth;
            
        } catch (Exception e) {
            return 0.0;
        }
    }
    
    private int getWorkingDaysInCurrentMonth() {
        // Simplified: assume 22 working days per month
        // In a real system, this would consider holidays and weekends
        return 22;
    }
    
    private TimeTrackingEntry getLatestTimeTracking(Long userId) {
        try {
            String sql = """
                SELECT * FROM time_tracking 
                WHERE user_id = ? 
                ORDER BY date DESC, created_at DESC 
                LIMIT 1
                """;
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            if (results.isEmpty()) return null;
            
            return mapToTimeTrackingEntry(results.get(0));
            
        } catch (Exception e) {
            log.error("Failed to get latest time tracking for user {}: {}", userId, e.getMessage());
            return null;
        }
    }
    
    // Mapping methods
    
    private EmployeeProfile mapToEmployeeProfile(Map<String, Object> row) {
        return EmployeeProfile.builder()
                .id((String) row.get("id"))
                .userId(((Number) row.get("user_id")).longValue())
                .employeeId((String) row.get("employee_id"))
                .name((String) row.get("name"))
                .email((String) row.get("email"))
                .phone((String) row.get("phone"))
                .department((String) row.get("department"))
                .departmentName((String) row.get("department_name"))
                .jobTitle((String) row.get("job_title"))
                .managerId(row.get("manager_id") != null ? ((Number) row.get("manager_id")).longValue() : null)
                .hireDate(row.get("hire_date") != null ? ((java.sql.Date) row.get("hire_date")).toLocalDate() : null)
                .salary(row.get("salary") != null ? ((BigDecimal) row.get("salary")) : null)
                .employmentType((String) row.get("employment_type"))
                .status((String) row.get("status"))
                .build();
    }
    
    private TimeTrackingEntry mapToTimeTrackingEntry(Map<String, Object> row) {
        return TimeTrackingEntry.builder()
                .id((String) row.get("id"))
                .userId(((Number) row.get("user_id")).longValue())
                .date(((java.sql.Date) row.get("date")).toLocalDate())
                .clockIn(row.get("clock_in") != null ? ((java.sql.Timestamp) row.get("clock_in")).toLocalDateTime() : null)
                .clockOut(row.get("clock_out") != null ? ((java.sql.Timestamp) row.get("clock_out")).toLocalDateTime() : null)
                .totalHours(row.get("total_hours") != null ? ((BigDecimal) row.get("total_hours")).doubleValue() : null)
                .status((String) row.get("status"))
                .notes((String) row.get("notes"))
                .build();
    }
    
    private LeaveRequest mapToLeaveRequest(Map<String, Object> row) {
        return LeaveRequest.builder()
                .id((String) row.get("id"))
                .userId(((Number) row.get("user_id")).longValue())
                .leaveType((String) row.get("leave_type"))
                .startDate(((java.sql.Date) row.get("start_date")).toLocalDate())
                .endDate(((java.sql.Date) row.get("end_date")).toLocalDate())
                .totalDays(((Number) row.get("total_days")).intValue())
                .reason((String) row.get("reason"))
                .status((String) row.get("status"))
                .appliedAt(row.get("applied_at") != null ? ((java.sql.Timestamp) row.get("applied_at")).toLocalDateTime() : null)
                .build();
    }
    
    private Department mapToDepartment(Map<String, Object> row) {
        return Department.builder()
                .id((String) row.get("id"))
                .name((String) row.get("name"))
                .code((String) row.get("code"))
                .description((String) row.get("description"))
                .location((String) row.get("location"))
                .status((String) row.get("status"))
                .build();
    }
    
    // Data classes
    
    @lombok.Builder
    @lombok.Data
    public static class EmployeeProfile {
        private String id;
        private Long userId;
        private String employeeId;
        private String name;
        private String email;
        private String phone;
        private String department;
        private String departmentName;
        private String jobTitle;
        private Long managerId;
        private LocalDate hireDate;
        private BigDecimal salary;
        private String employmentType;
        private String status;
    }
    
    @lombok.Builder
    @lombok.Data
    public static class TimeTrackingEntry {
        private String id;
        private Long userId;
        private LocalDate date;
        private LocalDateTime clockIn;
        private LocalDateTime clockOut;
        private Double totalHours;
        private String status;
        private String notes;
    }
    
    @lombok.Builder
    @lombok.Data
    public static class LeaveRequest {
        private String id;
        private Long userId;
        private String leaveType;
        private LocalDate startDate;
        private LocalDate endDate;
        private int totalDays;
        private String reason;
        private String status;
        private LocalDateTime appliedAt;
        private String emergencyContact;
    }
    
    @lombok.Builder
    @lombok.Data
    public static class Department {
        private String id;
        private String name;
        private String code;
        private String description;
        private String location;
        private String status;
    }
    
    @lombok.Builder
    @lombok.Data
    public static class EmployeeDashboardData {
        private EmployeeProfile profile;
        private List<TimeTrackingEntry> recentTimeTracking;
        private List<LeaveRequest> pendingLeaves;
        private List<EmployeeProfile> teamMembers;
        private Department department;
        private Map<String, Object> statistics;
    }
    
    @lombok.Builder
    @lombok.Data
    public static class HRDashboardSummary {
        private int totalEmployees;
        private int activeEmployees;
        private int employeesOnLeave;
        private int totalDepartments;
        private int pendingLeaveRequests;
        private List<Map<String, Object>> recentActivities;
        private List<Map<String, Object>> departmentBreakdown;
    }
    
    @lombok.Builder
    @lombok.Data
    public static class EmployeeProfileRequest {
        private String department;
        private String jobTitle;
        private Long managerId;
        private LocalDate hireDate;
        private BigDecimal salary;
        private String employmentType;
        private String emergencyContactName;
        private String emergencyContactPhone;
        private String addressLine1;
        private String addressLine2;
        private String city;
        private String state;
        private String postalCode;
        private String country;
    }
}