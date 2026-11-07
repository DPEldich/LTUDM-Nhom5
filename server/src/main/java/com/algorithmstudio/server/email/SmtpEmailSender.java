package com.algorithmstudio.server.email;

import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Properties;

/**
 * Production SMTP email sender compatible with Gmail.
 * Enforces STARTTLS, hostname verification, bounded timeouts, and strict UTF-8 encoding.
 * Never logs raw provider exceptions, credentials, codes, or email addresses.
 */
public class SmtpEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);
    private final SmtpEmailConfig config;

    public SmtpEmailSender(SmtpEmailConfig config) {
        this.config = config != null ? config : new SmtpEmailConfig("", 587, "", "", "", 5000, 5000, 5000);
    }

    @Override
    public boolean isConfigured() {
        return config != null && config.isConfigured();
    }

    @Override
    public void sendEmail(String to, String subject, String body) throws EmailException {
        if (!isConfigured()) {
            throw new EmailException("Dịch vụ gửi email chưa được cấu hình trên máy chủ. Vui lòng liên hệ quản trị viên.");
        }

        Properties props = new Properties();
        props.put("mail.smtp.host", config.getHost());
        props.put("mail.smtp.port", String.valueOf(config.getPort()));
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        props.put("mail.smtp.ssl.checkserveridentity", "true");
        props.put("mail.smtp.connectiontimeout", String.valueOf(config.getConnectionTimeoutMs()));
        props.put("mail.smtp.timeout", String.valueOf(config.getTimeoutMs()));
        props.put("mail.smtp.writetimeout", String.valueOf(config.getWriteTimeoutMs()));

        Authenticator auth = new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(config.getUsername(), config.getPassword());
            }
        };

        try {
            Session session = Session.getInstance(props, auth);
            MimeMessage msg = new MimeMessage(session);
            msg.setFrom(new InternetAddress(config.getFrom()));
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to));
            msg.setSubject(subject, "UTF-8");
            msg.setText(body, "UTF-8");

            Transport.send(msg);
            log.info("Email sent successfully via SMTP.");
        } catch (Exception e) {
            log.error("Failed to send email via SMTP, error type: {}", e.getClass().getSimpleName());
            throw new EmailException("Không thể gửi email xác thực qua máy chủ SMTP. Vui lòng thử lại sau.", e);
        }
    }
}
