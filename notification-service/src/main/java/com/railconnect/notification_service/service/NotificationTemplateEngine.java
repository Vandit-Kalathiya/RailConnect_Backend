package com.railconnect.notification_service.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class NotificationTemplateEngine {

    @Value("${railconnect.mail.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Value("${railconnect.mail.api-gateway-url:http://localhost:4000}")
    private String apiGatewayUrl;

    public String render(String templateName, Map<String, Object> params) {
        if (params == null) {
            params = Map.of();
        }

        switch (templateName) {
            case "USER_REGISTERED":
            case "EMAIL_VERIFICATION":
                return renderEmailVerification(params);

            case "PASSWORD_RESET":
            case "PASSWORD_RESET_REQUESTED":
                return renderPasswordReset(params);

            case "OTP_REQUESTED":
            case "LOGIN_OTP":
                return renderLoginOtp(params);

            case "BOOKING_CONFIRMATION":
                return renderBookingConfirmation(params);

            case "PAYMENT_RECEIPT":
                return renderPaymentReceipt(params);

            case "BOOKING_CANCELLED":
                return renderBookingCancelled(params);

            default:
                return renderDefault(templateName, params);
        }
    }

    private String renderEmailVerification(Map<String, Object> params) {
        String token = (String) params.getOrDefault("verificationToken", "");
        String name = (String) params.getOrDefault("name", "RailConnect Traveler");
        String verifyUrl = apiGatewayUrl + "/api/v1/auth/verify-email?token=" + token;

        return wrapHtml(
                "Verify Your Email Address",
                "<h2 style='color: #1e3a8a; margin-top: 0;'>Welcome to RailConnect!</h2>" +
                "<p>Hello <strong>" + escape(name) + "</strong>,</p>" +
                "<p>Thank you for registering with RailConnect. Please verify your email address to activate your account and start booking train tickets seamlessly.</p>" +
                "<div style='text-align: center; margin: 30px 0;'>" +
                "  <a href='" + verifyUrl + "' style='background: linear-gradient(135deg, #2563eb, #1d4ed8); color: #ffffff; padding: 14px 28px; font-weight: bold; text-decoration: none; border-radius: 8px; display: inline-block; box-shadow: 0 4px 6px rgba(0, 0, 0, 0.1);'>Verify Email Address</a>" +
                "</div>" +
                "<p style='font-size: 13px; color: #64748b;'>Or copy and paste this verification link in your browser:</p>" +
                "<p style='font-size: 12px; word-break: break-all; background: #f1f5f9; padding: 10px; border-radius: 6px; color: #0f172a;'><a href='" + verifyUrl + "'>" + verifyUrl + "</a></p>" +
                "<p style='font-size: 12px; color: #94a3b8;'>This link will expire in 24 hours. If you did not register for an account, you can safely ignore this email.</p>"
        );
    }

    private String renderPasswordReset(Map<String, Object> params) {
        String token = (String) params.getOrDefault("resetToken", "");
        String name = (String) params.getOrDefault("name", "User");
        String resetUrl = frontendUrl + "/reset-password?token=" + token;

        return wrapHtml(
                "Reset Your RailConnect Password",
                "<h2 style='color: #1e3a8a; margin-top: 0;'>Password Reset Request</h2>" +
                "<p>Hello <strong>" + escape(name) + "</strong>,</p>" +
                "<p>We received a request to reset your password for your RailConnect account.</p>" +
                "<div style='text-align: center; margin: 30px 0;'>" +
                "  <a href='" + resetUrl + "' style='background: #dc2626; color: #ffffff; padding: 14px 28px; font-weight: bold; text-decoration: none; border-radius: 8px; display: inline-block;'>Reset Password</a>" +
                "</div>" +
                "<p style='font-size: 13px; color: #64748b;'>Or use this reset link:</p>" +
                "<p style='font-size: 12px; word-break: break-all; background: #f1f5f9; padding: 10px; border-radius: 6px;'><a href='" + resetUrl + "'>" + resetUrl + "</a></p>" +
                "<p style='font-size: 12px; color: #94a3b8;'>This password reset link expires in 30 minutes. If you did not make this request, please change your password immediately.</p>"
        );
    }

    private String renderLoginOtp(Map<String, Object> params) {
        String otp = (String) params.getOrDefault("otp", "------");
        String name = (String) params.getOrDefault("name", "User");

        return wrapHtml(
                "Your RailConnect One-Time Password (OTP)",
                "<h2 style='color: #1e3a8a; margin-top: 0;'>Your One-Time Password</h2>" +
                "<p>Hello <strong>" + escape(name) + "</strong>,</p>" +
                "<p>Use the following verification code to complete your RailConnect sign-in:</p>" +
                "<div style='text-align: center; margin: 25px 0;'>" +
                "  <span style='font-size: 32px; font-weight: 800; letter-spacing: 6px; color: #1e40af; background: #eff6ff; padding: 12px 24px; border: 2px dashed #3b82f6; border-radius: 8px; display: inline-block;'>" + escape(otp) + "</span>" +
                "</div>" +
                "<p style='font-size: 13px; color: #64748b;'>This code is valid for <strong>5 minutes</strong>. Never share your OTP with anyone.</p>"
        );
    }

    private String renderBookingConfirmation(Map<String, Object> params) {
        String pnr = String.valueOf(params.getOrDefault("pnr", "N/A"));
        String trainNumber = String.valueOf(params.getOrDefault("trainNumber", "N/A"));
        String totalFare = String.valueOf(params.getOrDefault("totalFare", "0.00"));
        String name = String.valueOf(params.getOrDefault("name", "Passenger"));

        return wrapHtml(
                "Booking Confirmed - PNR: " + pnr,
                "<h2 style='color: #16a34a; margin-top: 0;'>Booking Confirmed!</h2>" +
                "<p>Dear <strong>" + escape(name) + "</strong>,</p>" +
                "<p>Your train ticket reservation is confirmed. Here are your booking details:</p>" +
                "<table style='width: 100%; border-collapse: collapse; margin: 20px 0; background: #f8fafc; border-radius: 8px; overflow: hidden;'>" +
                "  <tr style='border-bottom: 1px solid #e2e8f0;'><td style='padding: 12px; font-weight: bold; color: #475569;'>PNR Number</td><td style='padding: 12px; font-weight: bold; color: #0f172a;'>" + escape(pnr) + "</td></tr>" +
                "  <tr style='border-bottom: 1px solid #e2e8f0;'><td style='padding: 12px; font-weight: bold; color: #475569;'>Train</td><td style='padding: 12px; color: #0f172a;'>" + escape(trainNumber) + "</td></tr>" +
                "  <tr><td style='padding: 12px; font-weight: bold; color: #475569;'>Total Fare</td><td style='padding: 12px; color: #16a34a; font-weight: bold;'>INR " + escape(totalFare) + "</td></tr>" +
                "</table>" +
                "<p style='color: #334155;'>Have a safe and pleasant journey with RailConnect!</p>"
        );
    }

    private String renderPaymentReceipt(Map<String, Object> params) {
        String pnr = String.valueOf(params.getOrDefault("pnr", "N/A"));
        String amount = String.valueOf(params.getOrDefault("amount", "0.00"));
        String paymentId = String.valueOf(params.getOrDefault("paymentId", "N/A"));
        String gateway = String.valueOf(params.getOrDefault("paymentGateway", "RailConnect Pay"));

        return wrapHtml(
                "Payment Receipt - PNR: " + pnr,
                "<h2 style='color: #1e3a8a; margin-top: 0;'>Payment Receipt</h2>" +
                "<p>Thank you for your payment. Your transaction has been processed successfully.</p>" +
                "<table style='width: 100%; border-collapse: collapse; margin: 20px 0; background: #f8fafc; border-radius: 8px;'>" +
                "  <tr style='border-bottom: 1px solid #e2e8f0;'><td style='padding: 10px; color: #64748b;'>Amount Paid</td><td style='padding: 10px; font-weight: bold; color: #0f172a;'>INR " + escape(amount) + "</td></tr>" +
                "  <tr style='border-bottom: 1px solid #e2e8f0;'><td style='padding: 10px; color: #64748b;'>PNR</td><td style='padding: 10px; color: #0f172a;'>" + escape(pnr) + "</td></tr>" +
                "  <tr style='border-bottom: 1px solid #e2e8f0;'><td style='padding: 10px; color: #64748b;'>Payment Method</td><td style='padding: 10px; color: #0f172a;'>" + escape(gateway) + "</td></tr>" +
                "  <tr><td style='padding: 10px; color: #64748b;'>Transaction ID</td><td style='padding: 10px; color: #0f172a; font-family: monospace;'>" + escape(paymentId) + "</td></tr>" +
                "</table>"
        );
    }

    private String renderBookingCancelled(Map<String, Object> params) {
        String pnr = String.valueOf(params.getOrDefault("pnr", "N/A"));
        String refundAmount = String.valueOf(params.getOrDefault("refundAmount", "0.00"));

        return wrapHtml(
                "Booking Cancelled - PNR: " + pnr,
                "<h2 style='color: #dc2626; margin-top: 0;'>Booking Cancellation Notice</h2>" +
                "<p>Your booking with PNR <strong>" + escape(pnr) + "</strong> has been cancelled.</p>" +
                "<p>A refund of <strong>INR " + escape(refundAmount) + "</strong> has been initiated and will be credited to your original payment source within 3-5 business days.</p>"
        );
    }

    private String renderDefault(String templateName, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder();
        sb.append("<p>Notification for event: <strong>").append(escape(templateName)).append("</strong></p><ul>");
        params.forEach((k, v) -> sb.append("<li><strong>").append(escape(k)).append(":</strong> ").append(escape(String.valueOf(v))).append("</li>"));
        sb.append("</ul>");
        return wrapHtml("RailConnect Alert", sb.toString());
    }

    private String wrapHtml(String title, String bodyContent) {
        return "<!DOCTYPE html>" +
                "<html>" +
                "<head>" +
                "  <meta charset='utf-8'>" +
                "  <meta name='viewport' content='width=device-width, initial-scale=1.0'>" +
                "  <title>" + escape(title) + "</title>" +
                "</head>" +
                "<body style='font-family: -apple-system, BlinkMacSystemFont, \"Segoe UI\", Roboto, Helvetica, Arial, sans-serif; background-color: #f8fafc; margin: 0; padding: 20px; line-height: 1.6; color: #1e293b;'>" +
                "  <div style='max-width: 580px; margin: 0 auto; background: #ffffff; border-radius: 12px; overflow: hidden; box-shadow: 0 4px 12px rgba(0,0,0,0.06); border: 1px solid #e2e8f0;'>" +
                "    <div style='background: #0f172a; padding: 24px; text-align: center; border-bottom: 3px solid #2563eb;'>" +
                "      <h1 style='color: #ffffff; margin: 0; font-size: 24px; letter-spacing: 1px;'>🚆 RailConnect</h1>" +
                "    </div>" +
                "    <div style='padding: 32px 28px;'>" +
                bodyContent +
                "    </div>" +
                "    <div style='background: #f1f5f9; padding: 18px; text-align: center; font-size: 12px; color: #64748b; border-top: 1px solid #e2e8f0;'>" +
                "      <p style='margin: 0;'>&copy; 2026 RailConnect Transit Systems. All rights reserved.</p>" +
                "      <p style='margin: 4px 0 0 0;'>This is an automated notification, please do not reply directly to this email.</p>" +
                "    </div>" +
                "  </div>" +
                "</body>" +
                "</html>";
    }

    private String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
