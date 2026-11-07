package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.error.ErrorCode;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Strict server-side semantic validation for authentication operations (PROTOCOL_V1 §5.2, §6, OPERATION_SCHEMAS).
 *
 * Invariants:
 * 1. Username: 3..32 chars ASCII letters, digits, '.', '_', '-'. Evaluated on the actual raw input without
 *    trimming (rejects surrounding or embedded whitespace). Normalized to lowercase using Locale.ROOT without trimming.
 * 2. Password: 8..128 chars. Absolutely NO trimming and NO truncation.
 * 3. Full name: 1..100 chars on the actual field (no oversized whitespace padding bypass), not blank.
 * 4. Register gender/dob: optional for registration (gender defaults to "Chưa cập nhật" if omitted/blank).
 * 5. Profile update gender/dob: gender is REQUIRED and must match allowed enum; dob is nullable.
 * 6. Date of birth: if present, must be strict ISO-8601 (YYYY-MM-DD), valid calendar date, and strictly not in the future.
 * 7. Structured error responses: returns ErrorCode.VALIDATION_FAILED with field diagnostics, zero secrets/SQL leakage.
 */
public final class AuthValidator {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{3,32}$");

    private AuthValidator() {}

    /**
     * Normalizes username to lowercase using Locale.ROOT without trimming.
     */
    public static String normalizeUsername(String username) {
        if (username == null) {
            return null;
        }
        return username.toLowerCase(Locale.ROOT);
    }

    /**
     * Validates AUTH_REGISTER payload.
     *
     * @throws AuthException with ErrorCode.VALIDATION_FAILED if input is invalid
     */
    public static void validateRegister(RegisterRequestDto req) {
        List<FieldDiagnosticDto> diagnostics = new ArrayList<>();

        if (req == null) {
            throw new AuthException(ErrorCode.BAD_REQUEST, "Payload yêu cầu đăng ký không được để trống.");
        }

        // 1. Username validation: evaluate actual input without trimming
        String username = req.getUsername();
        if (username == null || !USERNAME_PATTERN.matcher(username).matches()) {
            diagnostics.add(new FieldDiagnosticDto(
                    "username",
                    "ERROR",
                    "Tên đăng nhập phải từ 3 đến 32 ký tự ASCII, chỉ bao gồm chữ cái, chữ số, '.', '_' hoặc '-' (không chứa khoảng trắng)."
            ));
        }

        // 2. Password validation (NO trimming, NO truncation!)
        String password = req.getPassword();
        if (password == null || password.length() < 8 || password.length() > 128) {
            diagnostics.add(new FieldDiagnosticDto(
                    "password",
                    "ERROR",
                    "Mật khẩu phải có độ dài từ 8 đến 128 ký tự."
            ));
        }

        // 3. Full name validation: actual field length <= 100
        String fullName = req.getFullName();
        if (fullName == null || fullName.length() > 100 || fullName.trim().isEmpty()) {
            diagnostics.add(new FieldDiagnosticDto(
                    "fullName",
                    "ERROR",
                    "Họ và tên phải có độ dài từ 1 đến 100 ký tự và không được để trống."
            ));
        }

        // 4. Gender validation: optional for register, defaults to "Chưa cập nhật" if omitted
        String gender = req.getGender();
        if (gender != null && !gender.isBlank() && !PublicProfileDto.ALLOWED_GENDERS.contains(gender.trim())) {
            diagnostics.add(new FieldDiagnosticDto(
                    "gender",
                    "ERROR",
                    "Giới tính không hợp lệ. Phải là một trong: 'Nam', 'Nữ', 'Khác', 'Chưa cập nhật'."
            ));
        }

        // 5. Date of birth validation: optional for register
        validateDob(req.getDob(), diagnostics);

        if (!diagnostics.isEmpty()) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Dữ liệu đăng ký tài khoản không hợp lệ.", diagnostics);
        }
    }

    /**
     * Validates AUTH_LOGIN payload.
     *
     * @throws AuthException with ErrorCode.VALIDATION_FAILED if input is invalid
     */
    public static void validateLogin(LoginRequestDto req) {
        List<FieldDiagnosticDto> diagnostics = new ArrayList<>();

        if (req == null) {
            throw new AuthException(ErrorCode.BAD_REQUEST, "Payload yêu cầu đăng nhập không được để trống.");
        }

        String username = req.getUsername();
        if (username == null || !USERNAME_PATTERN.matcher(username).matches()) {
            diagnostics.add(new FieldDiagnosticDto(
                    "username",
                    "ERROR",
                    "Tên đăng nhập không đúng định dạng (3-32 ký tự ASCII chữ, số, '.', '_', '-')."
            ));
        }

        String password = req.getPassword();
        if (password == null || password.length() < 8 || password.length() > 128) {
            diagnostics.add(new FieldDiagnosticDto(
                    "password",
                    "ERROR",
                    "Mật khẩu phải có độ dài từ 8 đến 128 ký tự."
            ));
        }

        if (!diagnostics.isEmpty()) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Dữ liệu đăng nhập không hợp lệ.", diagnostics);
        }
    }

    /**
     * Validates PROFILE_UPDATE payload.
     * Invariant: gender is REQUIRED; dob is nullable.
     *
     * @throws AuthException with ErrorCode.VALIDATION_FAILED if input is invalid
     */
    public static void validateProfileUpdate(ProfileUpdateRequestDto req) {
        List<FieldDiagnosticDto> diagnostics = new ArrayList<>();

        if (req == null) {
            throw new AuthException(ErrorCode.BAD_REQUEST, "Payload cập nhật thông tin không được để trống.");
        }

        String fullName = req.getFullName();
        if (fullName == null || fullName.length() > 100 || fullName.trim().isEmpty()) {
            diagnostics.add(new FieldDiagnosticDto(
                    "fullName",
                    "ERROR",
                    "Họ và tên phải có độ dài từ 1 đến 100 ký tự và không được để trống."
            ));
        }

        // Gender is REQUIRED for PROFILE_UPDATE per schema
        String gender = req.getGender();
        if (gender == null || gender.isBlank() || !PublicProfileDto.ALLOWED_GENDERS.contains(gender.trim())) {
            diagnostics.add(new FieldDiagnosticDto(
                    "gender",
                    "ERROR",
                    "Giới tính là trường bắt buộc trong cập nhật hồ sơ. Phải là một trong: 'Nam', 'Nữ', 'Khác', 'Chưa cập nhật'."
            ));
        }

        // Date of birth is nullable for PROFILE_UPDATE (may clear dob or update)
        validateDob(req.getDob(), diagnostics);

        if (!diagnostics.isEmpty()) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Dữ liệu cập nhật hồ sơ không hợp lệ.", diagnostics);
        }
    }

    /**
     * Validates PASSWORD_CHANGE payload.
     *
     * @throws AuthException with ErrorCode.VALIDATION_FAILED if input is invalid
     */
    public static void validatePasswordChange(PasswordChangeRequestDto req) {
        List<FieldDiagnosticDto> diagnostics = new ArrayList<>();

        if (req == null) {
            throw new AuthException(ErrorCode.BAD_REQUEST, "Payload đổi mật khẩu không được để trống.");
        }

        String currentPassword = req.getCurrentPassword();
        if (currentPassword == null || currentPassword.length() < 8 || currentPassword.length() > 128) {
            diagnostics.add(new FieldDiagnosticDto(
                    "currentPassword",
                    "ERROR",
                    "Mật khẩu hiện tại phải có độ dài từ 8 đến 128 ký tự."
            ));
        }

        String newPassword = req.getNewPassword();
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 128) {
            diagnostics.add(new FieldDiagnosticDto(
                    "newPassword",
                    "ERROR",
                    "Mật khẩu mới phải có độ dài từ 8 đến 128 ký tự."
            ));
        }

        if (currentPassword != null && currentPassword.equals(newPassword)) {
            diagnostics.add(new FieldDiagnosticDto(
                    "newPassword",
                    "ERROR",
                    "Mật khẩu mới không được trùng với mật khẩu hiện tại."
            ));
        }

        if (!diagnostics.isEmpty()) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Dữ liệu đổi mật khẩu không hợp lệ.", diagnostics);
        }
    }

    /**
     * Validates PASSWORD_VERIFY payload.
     *
     * @throws AuthException with ErrorCode.VALIDATION_FAILED if input is invalid
     */
    public static void validatePasswordVerify(PasswordVerifyRequestDto req) {
        List<FieldDiagnosticDto> diagnostics = new ArrayList<>();

        if (req == null) {
            throw new AuthException(ErrorCode.BAD_REQUEST, "Payload xác thực mật khẩu không được để trống.");
        }

        String currentPassword = req.getCurrentPassword();
        if (currentPassword == null || currentPassword.length() < 8 || currentPassword.length() > 128) {
            diagnostics.add(new FieldDiagnosticDto(
                    "currentPassword",
                    "ERROR",
                    "Mật khẩu hiện tại phải có độ dài từ 8 đến 128 ký tự."
            ));
        }

        if (!diagnostics.isEmpty()) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Dữ liệu xác thực mật khẩu không hợp lệ.", diagnostics);
        }
    }

    public static void validateEmailLinkSend(com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto req) {
        List<FieldDiagnosticDto> diagnostics = new ArrayList<>();
        if (req == null) {
            throw new AuthException(ErrorCode.BAD_REQUEST, "Payload yêu cầu liên kết email không được để trống.");
        }
        validateEmail(req.getCandidateEmail(), "candidateEmail", diagnostics);
        String currentPassword = req.getCurrentPassword();
        if (currentPassword == null || currentPassword.length() < 8 || currentPassword.length() > 128) {
            diagnostics.add(new FieldDiagnosticDto(
                    "currentPassword",
                    "ERROR",
                    "Mật khẩu hiện tại phải có độ dài từ 8 đến 128 ký tự."
            ));
        }
        if (!diagnostics.isEmpty()) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Dữ liệu liên kết email không hợp lệ.", diagnostics);
        }
    }

    public static void validateEmailLinkVerify(com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyRequestDto req) {
        if (req == null || req.getCode() == null || !req.getCode().matches("^\\d{6}$")) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Mã OTP phải gồm đúng 6 chữ số.");
        }
    }

    public static void validatePasswordChangeOtpVerify(com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyRequestDto req) {
        if (req == null || req.getCode() == null || !req.getCode().matches("^\\d{6}$")) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Mã OTP phải gồm đúng 6 chữ số.");
        }
    }

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$");

    public static void validateEmail(String email, String fieldName, List<FieldDiagnosticDto> diagnostics) {
        if (email == null || email.isBlank()) {
            diagnostics.add(new FieldDiagnosticDto(fieldName, "ERROR", "Email không được để trống."));
            return;
        }
        String trimmed = email.trim();
        if (trimmed.length() < 5 || trimmed.length() > 255 || !EMAIL_PATTERN.matcher(trimmed).matches()) {
            diagnostics.add(new FieldDiagnosticDto(fieldName, "ERROR", "Định dạng email không hợp lệ."));
        }
    }

    private static void validateDob(String dob, List<FieldDiagnosticDto> diagnostics) {
        if (dob != null && !dob.isBlank()) {
            try {
                LocalDate parsedDob = LocalDate.parse(dob.trim());
                if (parsedDob.isAfter(LocalDate.now())) {
                    diagnostics.add(new FieldDiagnosticDto(
                            "dob",
                            "ERROR",
                            "Ngày sinh không được ở thời điểm tương lai."
                    ));
                }
            } catch (DateTimeParseException e) {
                diagnostics.add(new FieldDiagnosticDto(
                        "dob",
                        "ERROR",
                        "Ngày sinh không đúng định dạng chuẩn ISO-8601 (YYYY-MM-DD)."
                ));
            }
        }
    }
}
