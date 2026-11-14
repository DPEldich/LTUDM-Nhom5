package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpSendRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpSendResponseDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;
import com.algorithmstudio.server.email.FakeEmailSender;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

final class EmailOtpTcpTestSupport {
    static final String TEST_EMAIL = "tester@example.test";
    private static final Pattern CODE = Pattern.compile("\\b[0-9]{6}\\b");

    private EmailOtpTcpTestSupport() {}

    static AlgoVisualServer server(ServerConfig config, ServerKeyManager keys,
                                   DatabaseConnectionPool pool, FakeEmailSender sender) {
        return new AlgoVisualServer(config, keys, new OperationDispatcher(), pool, null, null, sender);
    }

    static <T> ResponseEnvelope<T> rpc(ClientAsyncTransport client, OperationType operation, Object payload) throws Exception {
        return client.<T>send(RequestEnvelope.of(operation, payload), operation).get(10, TimeUnit.SECONDS);
    }

    static String lastCode(FakeEmailSender sender) {
        List<FakeEmailSender.SentMessage> messages = sender.getSentMessages();
        assertFalse(messages.isEmpty());
        FakeEmailSender.SentMessage message = messages.get(messages.size() - 1);
        assertEquals(TEST_EMAIL, message.to());
        assertFalse(CODE.matcher(message.subject()).find(), "Code belongs in the email body");
        Matcher matcher = CODE.matcher(message.body());
        assertTrue(matcher.find(), "The email body must contain a 6-digit OTP");
        assertTrue(message.htmlBody().contains(matcher.group()), "Text and HTML versions must contain the same OTP");
        return matcher.group();
    }

    static void link(ClientAsyncTransport client, FakeEmailSender sender, String password) throws Exception {
        ResponseEnvelope<?> sent = rpc(client, OperationType.EMAIL_LINK_SEND, new EmailLinkSendRequestDto(TEST_EMAIL, password));
        assertTrue(sent.isOk(), () -> String.valueOf(sent.getError()));
        ResponseEnvelope<?> verified = rpc(client, OperationType.EMAIL_LINK_VERIFY, new EmailLinkVerifyRequestDto(lastCode(sender)));
        assertTrue(verified.isOk(), () -> String.valueOf(verified.getError()));
    }

    static String sendPasswordCode(ClientAsyncTransport client, FakeEmailSender sender) throws Exception {
        ResponseEnvelope<PasswordChangeOtpSendResponseDto> sent = rpc(client,
                OperationType.PASSWORD_CHANGE_OTP_SEND, new PasswordChangeOtpSendRequestDto());
        assertTrue(sent.isOk(), () -> String.valueOf(sent.getError()));
        assertNotEquals(TEST_EMAIL, sent.getData().getMaskedEmail());
        return lastCode(sender);
    }

    static String verifyPasswordCode(ClientAsyncTransport client, String code) throws Exception {
        ResponseEnvelope<PasswordChangeOtpVerifyResponseDto> verified = rpc(client,
                OperationType.PASSWORD_CHANGE_OTP_VERIFY, new PasswordChangeOtpVerifyRequestDto(code));
        assertTrue(verified.isOk(), () -> String.valueOf(verified.getError()));
        return verified.getData().getGrant();
    }
}
