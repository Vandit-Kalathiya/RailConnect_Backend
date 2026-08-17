package com.railconnect.notification_service.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

@Service
public class EmailServiceImpl implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailServiceImpl.class);

    private final JavaMailSender mailSender;

    @Value("${railconnect.mail.from:noreply@railconnect.com}")
    private String fromEmail;

    @Value("${railconnect.mail.from-name:RailConnect}")
    private String fromName;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.host:smtp.gmail.com}")
    private String mailHost;

    @Value("${spring.mail.port:587}")
    private int mailPort;

    public EmailServiceImpl(@Autowired(required = false) JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public void sendHtmlEmail(String to, String subject, String htmlContent) {
        log.info(">> [EMAIL] Processing HTML email request for recipient: '{}' | Subject: '{}'", to, subject);

        if (mailSender == null || mailUsername == null || mailUsername.isBlank()) {
            log.info(">> [EMAIL] No SMTP credentials configured (spring.mail.username is empty). Running in LOCAL DEV MODE.");
            log.info("======================= [DEV EMAIL DISPATCH] =======================");
            log.info("TO: {}", to);
            log.info("FROM: {} <{}>", fromName, fromEmail);
            log.info("SUBJECT: {}", subject);
            log.info("HTML BODY:\n{}", htmlContent);
            log.info("====================================================================");
            return;
        }

        try {
            log.info(">> [EMAIL] Dispatching real email via SMTP [{}:{}] with sender '{}' to '{}'", mailHost, mailPort, mailUsername, to);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    StandardCharsets.UTF_8.name()
            );

            helper.setFrom(fromEmail, fromName);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            log.info(">> [EMAIL] Successfully sent HTML email to '{}' [Subject: '{}']", to, subject);
        } catch (MessagingException | UnsupportedEncodingException e) {
            log.error(">> [EMAIL ERROR] Failed to send HTML email to '{}': {}", to, e.getMessage(), e);
            throw new RuntimeException("Failed to dispatch email to " + to, e);
        }
    }

    @Override
    public void sendPlainTextEmail(String to, String subject, String textContent) {
        log.info(">> [EMAIL] Processing plain-text email request for recipient: '{}' | Subject: '{}'", to, subject);

        if (mailSender == null || mailUsername == null || mailUsername.isBlank()) {
            log.info(">> [EMAIL] No SMTP credentials configured. Running in LOCAL DEV MODE.");
            log.info("==================== [DEV PLAIN EMAIL DISPATCH] ====================");
            log.info("TO: {}", to);
            log.info("FROM: {} <{}>", fromName, fromEmail);
            log.info("SUBJECT: {}", subject);
            log.info("BODY:\n{}", textContent);
            log.info("====================================================================");
            return;
        }

        try {
            log.info(">> [EMAIL] Dispatching plain email via SMTP [{}:{}] to '{}'", mailHost, mailPort, to);
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(textContent);

            mailSender.send(message);
            log.info(">> [EMAIL] Successfully sent plain email to '{}' [Subject: '{}']", to, subject);
        } catch (Exception e) {
            log.error(">> [EMAIL ERROR] Failed to send plain email to '{}': {}", to, e.getMessage(), e);
            throw new RuntimeException("Failed to dispatch email to " + to, e);
        }
    }
}
