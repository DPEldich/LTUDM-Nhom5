package com.algorithmstudio.server.email;

/**
 * Interface for server email delivery.
 */
public interface EmailSender {
    void sendEmail(String to, String subject, String body, String htmlBody) throws EmailException;
    boolean isConfigured();
}
