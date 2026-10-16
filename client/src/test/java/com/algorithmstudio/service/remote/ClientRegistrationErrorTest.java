package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

class ClientRegistrationErrorTest {
    @Test
    void showsFieldDiagnosticsThroughAsyncFailure() {
        var error = new ProtocolSyntaxException(ErrorCode.VALIDATION_FAILED,
                "Dữ liệu đăng ký tài khoản không hợp lệ.", List.of(
                FieldDiagnosticDto.error("username", "Tên đăng nhập chỉ dùng chữ không dấu."),
                FieldDiagnosticDto.error("password", "Mật khẩu phải từ 8 đến 128 ký tự.")));
        assertEquals("Tên đăng nhập chỉ dùng chữ không dấu.\nMật khẩu phải từ 8 đến 128 ký tự.",
                ClientErrorMapper.toUserFriendlyMessage(new CompletionException(error)));
    }

    @Test
    void fallsBackWhenNoFieldErrorAndKeepsLoginErrorsGeneric() {
        assertEquals("Dữ liệu không hợp lệ.", ClientErrorMapper.toUserFriendlyMessage(
                new ProtocolSyntaxException(ErrorCode.VALIDATION_FAILED, "Dữ liệu không hợp lệ.",
                        List.of(FieldDiagnosticDto.warning("username", "Cảnh báo")))));
        assertEquals("Tên đăng nhập hoặc mật khẩu không chính xác.",
                ClientErrorMapper.toUserFriendlyMessage(new ProtocolSyntaxException(
                        ErrorCode.INVALID_CREDENTIALS, "Thông tin nội bộ",
                        List.of(FieldDiagnosticDto.error("password", "Không hiển thị")))));
    }
}
