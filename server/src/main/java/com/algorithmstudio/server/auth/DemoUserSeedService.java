package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.server.persistence.model.UserRecord;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.UserRepository;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;
import java.util.Properties;

/**
 * Opt-in demo account seeding service (PROTOCOL_V1 §5.2, §6, BE-06).
 *
 * Invariants:
 * 1. Opt-in only: disabled by default (seed.demo_enabled=false).
 * 2. Never seeds automatically without explicit configuration flag.
 * 3. Never updates or overwrites existing accounts in the database.
 * 4. Password and fields validated strictly via AuthValidator.
 * 5. Passwords and SQL details are never logged, printed, or exposed in toString().
 * 6. Password memory hygiene: clears char[] arrays in finally blocks.
 */
public final class DemoUserSeedService {

    private DemoUserSeedService() {}

    /**
     * Seeds a demo account if and only if explicitly enabled in configuration.
     *
     * @param props server properties
     * @param dbPool database connection pool
     * @return true if seeded; false if disabled, already exists, or skipped
     */
    public static boolean seedIfEnabled(Properties props, DatabaseConnectionPool dbPool) {
        if (props == null || dbPool == null) {
            return false;
        }

        String enabledStr = props.getProperty("seed.demo_enabled",
                props.getProperty("seed.demo.enabled", "false"));
        if (!"true".equalsIgnoreCase(enabledStr.trim())) {
            return false;
        }

        String rawUsername = props.getProperty("seed.demo_username",
                props.getProperty("seed.demo.username", "demo"));
        if (rawUsername == null || rawUsername.isBlank()) {
            rawUsername = "demo";
        }

        String passProp = props.getProperty("seed.demo_password",
                props.getProperty("seed.demo.password", ""));
        if (passProp == null || passProp.isBlank() || passProp.contains("replace_with")) {
            System.err.println("[WARN] seed.demo_enabled=true nhưng mật khẩu mẫu chưa được cấu hình hợp lệ. Bỏ qua seed.");
            return false;
        }

        String fullName = props.getProperty("seed.demo_fullname",
                props.getProperty("seed.demo.fullname", "Demo Account"));
        String gender = props.getProperty("seed.demo_gender",
                props.getProperty("seed.demo.gender", "Chưa cập nhật"));
        String dobStr = props.getProperty("seed.demo_dob",
                props.getProperty("seed.demo.dob", "2000-01-01"));

        char[] passwordChars = passProp.toCharArray();
        try {
            RegisterRequestDto seedDto = new RegisterRequestDto(rawUsername, new String(passwordChars), fullName, gender, dobStr);
            try {
                AuthValidator.validateRegister(seedDto);
            } catch (AuthException ve) {
                System.err.println("[WARN] Cấu hình tài khoản mẫu không hợp lệ theo chính sách xác thực. Bỏ qua seed.");
                return false;
            }
            String normalizedUsername = AuthValidator.normalizeUsername(rawUsername);

            UserRepository userRepo = new UserRepository();
            try (Connection conn = dbPool.getConnection()) {
                Optional<UserRecord> existing = userRepo.findByUsername(conn, normalizedUsername);
                if (existing.isPresent()) {
                    System.out.println("[INFO] Tài khoản mẫu '" + normalizedUsername + "' đã tồn tại trong CSDL. Không ghi đè.");
                    return false;
                }
            } catch (SQLException e) {
                System.err.println("[ERROR] Lỗi kiểm tra tài khoản mẫu trong CSDL.");
                return false;
            }

            PasswordHashService hasher = new PasswordHashService();
            PasswordHashResult hashResult = hasher.hashNewPassword(new String(passwordChars));

            LocalDate dob = null;
            if (dobStr != null && !dobStr.isBlank()) {
                dob = LocalDate.parse(dobStr.trim());
            }

            final LocalDate finalDob = dob;
            try {
                dbPool.executeInTransaction(conn -> {
                    Optional<UserRecord> existing = userRepo.findByUsername(conn, normalizedUsername);
                    if (existing.isPresent()) {
                        return null;
                    }
                    UserRecord demoUser = UserRecord.createNew(
                            normalizedUsername,
                            hashResult.algorithm(),
                            hashResult.iterations(),
                            hashResult.salt(),
                            hashResult.hash(),
                            fullName.trim(),
                            gender.trim(),
                            finalDob
                    );
                    return userRepo.create(conn, demoUser);
                });
                System.out.println("[INFO] Đã khởi tạo thành công tài khoản mẫu '" + normalizedUsername + "' (opt-in seed).");
                return true;
            } catch (SQLException e) {
                System.err.println("[ERROR] Khởi tạo tài khoản mẫu thất bại do lỗi cơ sở dữ liệu.");
                return false;
            }
        } finally {
            Arrays.fill(passwordChars, '\0');
        }
    }
}
