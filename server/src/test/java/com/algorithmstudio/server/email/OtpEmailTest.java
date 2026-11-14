package com.algorithmstudio.server.email;

import com.algorithmstudio.server.auth.EmailOtpStore;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class OtpEmailTest {
    @Test void bothPurposesHaveReadableMatchingVersionsAndUseTheActualExpiry() throws Exception {
        long minutes = TimeUnit.MILLISECONDS.toMinutes(EmailOtpStore.OTP_TTL_MS);
        Path previews = Path.of("target", "email-previews");
        Files.createDirectories(previews);
        for (var purpose : Map.of("password-change", "đổi mật khẩu", "email-link", "liên kết email").entrySet()) {
            OtpEmail email = OtpEmail.create(purpose.getValue(), "987051", minutes);
            assertFalse(email.subject().contains("987051"), "OTP belongs only in the email body");
            for (String body : new String[]{email.textBody(), email.htmlBody()}) {
                assertTrue(body.contains(purpose.getValue()));
                assertTrue(body.contains("987051"));
                assertTrue(body.contains("Mã có hiệu lực trong " + minutes + " phút."));
                assertTrue(body.contains("Nếu bạn không thực hiện yêu cầu này"));
                assertTrue(body.contains("Không chia sẻ mã này"));
            }
            assertTrue(email.textBody().contains("\n\n987051\n\n"), "The code must be easy to select in plain text");
            assertTrue(email.htmlBody().contains("lang=\"vi\""));
            Files.writeString(previews.resolve(purpose.getKey() + ".html"), email.htmlBody());
        }
    }

    @Test void htmlEscapesInsertedText() {
        OtpEmail email = OtpEmail.create("<script>&\"'", "<123456>", 5);
        assertFalse(email.htmlBody().contains("<script>"));
        assertFalse(email.htmlBody().contains("<123456>"));
        assertTrue(email.htmlBody().contains("&lt;script&gt;&amp;&quot;&#39;"));
        assertTrue(email.htmlBody().contains("&lt;123456&gt;"));
    }

    @Test void smtpMessageSurvivesMimeSerializationWithUtf8AndBothAlternatives() throws Exception {
        OtpEmail email = OtpEmail.create("đổi mật khẩu", "012345", 5);
        SmtpEmailConfig config = new SmtpEmailConfig("smtp.example.test", 587, "sender@example.test",
                "unused-test-password", "sender@example.test", 5000, 5000, 5000);
        SmtpEmailSender sender = new SmtpEmailSender(config);
        Session session = Session.getInstance(new Properties());
        MimeMessage message = sender.createMessage(session, "recipient@example.test", email.subject(), email.textBody(), email.htmlBody());
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        message.writeTo(wire);
        MimeMessage parsed = new MimeMessage(session, new ByteArrayInputStream(wire.toByteArray()));
        assertEquals(email.subject(), parsed.getSubject());
        assertEquals("AlgoVisual", ((InternetAddress) parsed.getFrom()[0]).getPersonal());
        assertEquals("sender@example.test", ((InternetAddress) parsed.getFrom()[0]).getAddress());
        assertEquals("recipient@example.test", ((InternetAddress) parsed.getAllRecipients()[0]).getAddress());
        assertTrue(parsed.isMimeType("multipart/alternative"));
        MimeMultipart alternatives = (MimeMultipart) parsed.getContent();
        assertEquals(2, alternatives.getCount());
        assertTrue(alternatives.getBodyPart(0).isMimeType("text/plain"));
        assertTrue(alternatives.getBodyPart(1).isMimeType("text/html"));
        assertEquals(email.textBody(), ((String) alternatives.getBodyPart(0).getContent()).replace("\r\n", "\n"));
        assertEquals(email.htmlBody(), ((String) alternatives.getBodyPart(1).getContent()).replace("\r\n", "\n"));
        assertNotNull(parsed.getSentDate());
    }
}
