package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class AuthValidatorTest {

    @Test
    @DisplayName("Valid register requests pass validation")
    void testValidRegisterRequests() {
        // Complete payload
        assertDoesNotThrow(() -> AuthValidator.validateRegister(new RegisterRequestDto(
                "john_doe.123", "SecretPass123", "John Doe", "Nam", "1995-12-01"
        )));

        // Default gender and null dob
        assertDoesNotThrow(() -> AuthValidator.validateRegister(new RegisterRequestDto(
                "jane-doe", "StrongPass88", "Jane Doe", null, null
        )));

        // Blank gender defaults to 'Chưa cập nhật'
        assertDoesNotThrow(() -> AuthValidator.validateRegister(new RegisterRequestDto(
                "user.test", "StrongPass88", "User Test", "  ", ""
        )));

        // Today's date is valid for dob
        assertDoesNotThrow(() -> AuthValidator.validateRegister(new RegisterRequestDto(
                "today_baby", "StrongPass88", "Baby Today", "Khác", LocalDate.now().toString()
        )));
    }

    @Test
    @DisplayName("Register rejects invalid username constraints")
    void testRegisterRejectsInvalidUsername() {
        // Too short (< 3)
        assertThrowsFieldDiagnostic("ab", "ValidPass123", "Full Name", "username");

        // Too long (> 32)
        assertThrowsFieldDiagnostic("a".repeat(33), "ValidPass123", "Full Name", "username");

        // Disallowed characters & whitespace (no trim transformation)
        assertThrowsFieldDiagnostic("user@domain", "ValidPass123", "Full Name", "username");
        assertThrowsFieldDiagnostic("user#123", "ValidPass123", "Full Name", "username");
        assertThrowsFieldDiagnostic("user name", "ValidPass123", "Full Name", "username");
        assertThrowsFieldDiagnostic(" user_test", "ValidPass123", "Full Name", "username");
        assertThrowsFieldDiagnostic("user_test ", "ValidPass123", "Full Name", "username");
        assertThrowsFieldDiagnostic("user$dollar", "ValidPass123", "Full Name", "username");
    }

    @Test
    @DisplayName("Register rejects invalid password constraints without trimming or truncating")
    void testRegisterRejectsInvalidPassword() {
        // Too short (< 8)
        assertThrowsFieldDiagnostic("valid_user", "1234567", "Full Name", "password");

        // Too long (> 128)
        assertThrowsFieldDiagnostic("valid_user", "a".repeat(129), "Full Name", "password");

        // Spaces are not trimmed; a password of 8 characters with spaces is valid
        assertDoesNotThrow(() -> AuthValidator.validateRegister(new RegisterRequestDto(
                "valid_user", "  pass  ", "Full Name", "Nam", null
        )));
    }

    @Test
    @DisplayName("Register rejects invalid fullName")
    void testRegisterRejectsInvalidFullName() {
        assertThrowsFieldDiagnostic("valid_user", "ValidPass123", "", "fullName");
        assertThrowsFieldDiagnostic("valid_user", "ValidPass123", "   ", "fullName");
        assertThrowsFieldDiagnostic("valid_user", "ValidPass123", "a".repeat(101), "fullName");
        // Whitespace padding bypass rejected
        assertThrowsFieldDiagnostic("valid_user", "ValidPass123", "a" + " ".repeat(101), "fullName");
    }

    @Test
    @DisplayName("Register rejects invalid gender")
    void testRegisterRejectsInvalidGender() {
        AuthException ex = assertThrows(AuthException.class, () ->
                AuthValidator.validateRegister(new RegisterRequestDto(
                        "valid_user", "ValidPass123", "Full Name", "InvalidGender", null
                )));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
        assertTrue(ex.getDetails().stream().anyMatch(d -> "gender".equals(d.field())));
    }

    @Test
    @DisplayName("Register rejects invalid or future dob")
    void testRegisterRejectsInvalidOrFutureDob() {
        // Malformed date
        AuthException ex1 = assertThrows(AuthException.class, () ->
                AuthValidator.validateRegister(new RegisterRequestDto(
                        "valid_user", "ValidPass123", "Full Name", "Nam", "20-05-1995"
                )));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex1.getErrorCode());
        assertTrue(ex1.getDetails().stream().anyMatch(d -> "dob".equals(d.field())));

        // Future date
        String futureDate = LocalDate.now().plusDays(1).toString();
        AuthException ex2 = assertThrows(AuthException.class, () ->
                AuthValidator.validateRegister(new RegisterRequestDto(
                        "valid_user", "ValidPass123", "Full Name", "Nam", futureDate
                )));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex2.getErrorCode());
        assertTrue(ex2.getDetails().stream().anyMatch(d -> "dob".equals(d.field())));
    }

    @Test
    @DisplayName("Username normalization uses Locale.ROOT lowercase")
    void testUsernameNormalization() {
        assertEquals("alice.nguyen", AuthValidator.normalizeUsername("Alice.Nguyen"));
        assertEquals("test-user_99", AuthValidator.normalizeUsername("TEST-USER_99"));
        assertNull(AuthValidator.normalizeUsername(null));
    }

    @Test
    @DisplayName("Login validation checks username and password")
    void testLoginValidation() {
        assertDoesNotThrow(() -> AuthValidator.validateLogin(new LoginRequestDto("user123", "Password123")));

        AuthException ex1 = assertThrows(AuthException.class, () ->
                AuthValidator.validateLogin(new LoginRequestDto("u", "Password123")));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex1.getErrorCode());

        AuthException ex2 = assertThrows(AuthException.class, () ->
                AuthValidator.validateLogin(new LoginRequestDto("user123", "short")));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex2.getErrorCode());
    }

    @Test
    @DisplayName("Profile update validation checks fullName, gender, and dob")
    void testProfileUpdateValidation() {
        assertDoesNotThrow(() -> AuthValidator.validateProfileUpdate(new ProfileUpdateRequestDto(
                "Updated Name", "Nữ", "1998-08-15"
        )));

        // Empty fullName rejected
        assertThrows(AuthException.class, () ->
                AuthValidator.validateProfileUpdate(new ProfileUpdateRequestDto("", "Nam", null)));

        // Invalid gender rejected
        assertThrows(AuthException.class, () ->
                AuthValidator.validateProfileUpdate(new ProfileUpdateRequestDto("Valid Name", "Unknown", null)));
        assertThrows(AuthException.class, () ->
                AuthValidator.validateProfileUpdate(new ProfileUpdateRequestDto("Valid Name", "InvalidGender", null)));

        // Future dob rejected
        String future = LocalDate.now().plusDays(2).toString();
        assertThrows(AuthException.class, () ->
                AuthValidator.validateProfileUpdate(new ProfileUpdateRequestDto("Valid Name", "Nam", future)));
    }

    @Test
    @DisplayName("Password change validation enforces 8..128 chars on both current and new passwords, and rejects identical current and new passwords")
    void testPasswordChangeValidation() {
        assertDoesNotThrow(() -> AuthValidator.validatePasswordChange(new PasswordChangeRequestDto(
                "OldPass123", "NewSecretPass456"
        )));

        assertThrows(AuthException.class, () ->
                AuthValidator.validatePasswordChange(new PasswordChangeRequestDto("short", "NewSecretPass456")));

        assertThrows(AuthException.class, () ->
                AuthValidator.validatePasswordChange(new PasswordChangeRequestDto("OldPass123", "short")));

        // Same password rejected
        AuthException exSame = assertThrows(AuthException.class, () ->
                AuthValidator.validatePasswordChange(new PasswordChangeRequestDto("ExactSamePass123", "ExactSamePass123")));
        assertEquals(ErrorCode.VALIDATION_FAILED, exSame.getErrorCode());
        assertTrue(exSame.getDetails().stream().anyMatch(d -> "newPassword".equals(d.field())));
    }

    @Test
    @DisplayName("Password verify validation enforces 8..128 chars")
    void testPasswordVerifyValidation() {
        assertDoesNotThrow(() -> AuthValidator.validatePasswordVerify(new com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto(
                "OldPass123"
        )));

        assertThrows(AuthException.class, () ->
                AuthValidator.validatePasswordVerify(new com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto("short")));

        assertThrows(AuthException.class, () ->
                AuthValidator.validatePasswordVerify(null));
    }

    @Test
    @DisplayName("Email link send validation enforces valid email and current password")
    void testEmailLinkSendValidation() {
        assertDoesNotThrow(() -> AuthValidator.validateEmailLinkSend(
                new com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto("user@example.com", "CurrentPass123")));

        // Invalid email format
        AuthException exEmail = assertThrows(AuthException.class, () ->
                AuthValidator.validateEmailLinkSend(new com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto("invalid-email", "CurrentPass123")));
        assertEquals(ErrorCode.VALIDATION_FAILED, exEmail.getErrorCode());
        assertTrue(exEmail.getDetails().stream().anyMatch(d -> "candidateEmail".equals(d.field())));

        // Short password
        AuthException exPass = assertThrows(AuthException.class, () ->
                AuthValidator.validateEmailLinkSend(new com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto("user@example.com", "short")));
        assertEquals(ErrorCode.VALIDATION_FAILED, exPass.getErrorCode());
        assertTrue(exPass.getDetails().stream().anyMatch(d -> "currentPassword".equals(d.field())));
    }

    @Test
    @DisplayName("OTP code validation enforces exactly 6 ASCII digits")
    void testOtpCodeValidation() {
        assertDoesNotThrow(() -> AuthValidator.validateEmailLinkVerify(
                new com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyRequestDto("123456")));
        assertDoesNotThrow(() -> AuthValidator.validatePasswordChangeOtpVerify(
                new com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyRequestDto("000000")));

        // Non-digit
        assertThrows(AuthException.class, () ->
                AuthValidator.validateEmailLinkVerify(new com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyRequestDto("12a456")));

        // Less than 6 digits
        assertThrows(AuthException.class, () ->
                AuthValidator.validatePasswordChangeOtpVerify(new com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyRequestDto("12345")));

        // More than 6 digits
        assertThrows(AuthException.class, () ->
                AuthValidator.validateEmailLinkVerify(new com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyRequestDto("1234567")));
    }

    private void assertThrowsFieldDiagnostic(String username, String password, String fullName, String expectedField) {
        AuthException ex = assertThrows(AuthException.class, () ->
                AuthValidator.validateRegister(new RegisterRequestDto(username, password, fullName, "Nam", null)));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
        List<FieldDiagnosticDto> details = ex.getDetails();
        assertFalse(details.isEmpty());
        assertTrue(details.stream().anyMatch(d -> expectedField.equals(d.field())),
                "Expected diagnostic for field: " + expectedField);
    }
}
