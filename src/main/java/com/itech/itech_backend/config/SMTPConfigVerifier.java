package com.itech.itech_backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;
import org.springframework.boot.ApplicationArguments;

@Component
@Slf4j
public class SMTPConfigVerifier implements ApplicationRunner {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired(required = false)
    private JavaMailSender javaMailSender;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        log.error("🔍 SMTP CONFIGURATION VERIFICATION STARTING...");
        log.error("🏃 Current active profiles: {}", String.join(", ", 
            System.getProperty("spring.profiles.active", "none").split(",")));
        
        // Check environment variables
        String envUsername = System.getenv("SMTP_USERNAME");
        String envPassword = System.getenv("SMTP_PASSWORD");
        
        log.error("🌍 Environment Variables:");
        log.error("   SMTP_USERNAME: '{}'", envUsername);
        log.error("   SMTP_PASSWORD exists: {}", envPassword != null && !envPassword.isEmpty());
        
        // Check if our custom JavaMailSender is loaded
        if (javaMailSender != null) {
            log.error("✅ JavaMailSender bean found: {}", javaMailSender.getClass().getName());
            
            if (javaMailSender instanceof JavaMailSenderImpl) {
                JavaMailSenderImpl impl = (JavaMailSenderImpl) javaMailSender;
                log.error("📧 JavaMailSender Configuration:");
                log.error("   Host: {}", impl.getHost());
                log.error("   Port: {}", impl.getPort());
                log.error("   Username: '{}'", impl.getUsername());
                log.error("   Password set: {}", impl.getPassword() != null && !impl.getPassword().isEmpty());
                
                // Critical check
                if ("your-email@gmail.com".equals(impl.getUsername())) {
                    log.error("❌❌❌ CRITICAL: JavaMailSender is using fallback username!");
                    log.error("❌❌❌ SMTP emails will fail in production!");
                } else {
                    log.error("✅✅✅ SUCCESS: JavaMailSender using correct username from environment!");
                }
            }
        } else {
            log.error("❌ NO JavaMailSender bean found!");
        }
        
        // Check all JavaMailSender beans
        String[] beanNames = applicationContext.getBeanNamesForType(JavaMailSender.class);
        log.error("🔍 Found {} JavaMailSender bean(s):", beanNames.length);
        for (String beanName : beanNames) {
            JavaMailSender bean = applicationContext.getBean(beanName, JavaMailSender.class);
            log.error("   Bean: {} -> {}", beanName, bean.getClass().getName());
            if (bean instanceof JavaMailSenderImpl) {
                JavaMailSenderImpl impl = (JavaMailSenderImpl) bean;
                log.error("     Username: '{}'", impl.getUsername());
            }
        }
        
        log.error("🔍 SMTP CONFIGURATION VERIFICATION COMPLETED");
    }
}