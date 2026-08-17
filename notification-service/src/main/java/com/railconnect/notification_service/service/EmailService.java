package com.railconnect.notification_service.service;

public interface EmailService {

    void sendHtmlEmail(String to, String subject, String htmlContent);

    void sendPlainTextEmail(String to, String subject, String textContent);
}
