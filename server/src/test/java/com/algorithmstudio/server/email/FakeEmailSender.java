package com.algorithmstudio.server.email;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-memory test double for EmailSender.
 */
public class FakeEmailSender implements EmailSender {

    public record SentMessage(String to, String subject, String body, String htmlBody) {}

    private final List<SentMessage> sentMessages = new CopyOnWriteArrayList<>();
    private volatile boolean configured = true;
    private volatile EmailException nextFailure = null;

    @Override
    public boolean isConfigured() {
        return configured;
    }

    public void setConfigured(boolean configured) {
        this.configured = configured;
    }

    public void setNextFailure(EmailException ex) {
        this.nextFailure = ex;
    }

    @Override
    public void sendEmail(String to, String subject, String body, String htmlBody) throws EmailException {
        if (!configured) {
            throw new EmailException("Dịch vụ gửi email chưa được cấu hình trên máy chủ.");
        }
        if (nextFailure != null) {
            EmailException ex = nextFailure;
            nextFailure = null;
            throw ex;
        }
        sentMessages.add(new SentMessage(to, subject, body, htmlBody));
    }

    public List<SentMessage> getSentMessages() {
        return sentMessages;
    }

    public void clear() {
        sentMessages.clear();
        nextFailure = null;
    }
}
