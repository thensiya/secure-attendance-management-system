import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class UserDAO {
    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final long LOCKOUT_DURATION_SECONDS = 5L * 60L;

    private static final String DEFAULT_URL = "jdbc:sqlite:attendance_system.db";
    private static final String DUMMY_SALT_BASE64 =
            Base64.getEncoder().encodeToString(PasswordUtil.generateSalt());
    private static final String DUMMY_HASH_BASE64 =
            Base64.getEncoder().encodeToString(new byte[PasswordUtil.KEY_LENGTH_BITS / 8]);

    public static final class UserRecord {
        private final int userId;
        private final String username;
        private final Role role;
        private final int failedAttempts;
        private final String lockedUntil;
        private final String createdAt;

        public UserRecord(int userId, String username, Role role,
                          int failedAttempts, String lockedUntil, String createdAt) {
            this.userId = userId;
            this.username = username;
            this.role = role;
            this.failedAttempts = failedAttempts;
            this.lockedUntil = lockedUntil;
            this.createdAt = createdAt;
        }

        public int getUserId() {
            return userId;
        }

        public String getUsername() {
            return username;
        }

        public Role getRole() {
            return role;
        }

        public int getFailedAttempts() {
            return failedAttempts;
        }

        public String getLockedUntil() {
            return lockedUntil;
        }

        public String getCreatedAt() {
            return createdAt;
        }
    }

    public static final class AuthResult {
        public enum Status {
            SUCCESS,
            INVALID_CREDENTIALS,
            LOCKED,
            ERROR
        }

        private final Status status;
        private final long remainingLockSeconds;
        private final int failedAttempts;
        private final Role role;

        public AuthResult(Status status, long remainingLockSeconds, int failedAttempts) {
            this(status, remainingLockSeconds, failedAttempts, null);
        }

        public AuthResult(Status status, long remainingLockSeconds, int failedAttempts, Role role) {
            this.status = status;
            this.remainingLockSeconds = Math.max(0L, remainingLockSeconds);
            this.failedAttempts = Math.max(0, failedAttempts);
            this.role = role;
        }

        public Status getStatus() {
            return status;
        }

        public long getRemainingLockSeconds() {
            return remainingLockSeconds;
        }

        public int getFailedAttempts() {
            return failedAttempts;
        }

        public Role getRole() {
            return role;
        }

        public boolean isSuccess() {
            return status == Status.SUCCESS;
        }
    }

    private final String dbUrl;

    public UserDAO() {
        this(DEFAULT_URL);
    }

    public UserDAO(String dbUrl) {
        this.dbUrl = dbUrl;
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            System.err.println("SQLite JDBC driver not found.");
        }
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(dbUrl);
    }

    public void createUsersTable() {
        String sql = "CREATE TABLE IF NOT EXISTS USERS ("
                + "user_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "username TEXT NOT NULL UNIQUE, "
                + "password_hash TEXT NOT NULL, "
                + "password_salt TEXT NOT NULL, "
                + "iterations INTEGER NOT NULL, "
                + "created_at TEXT NOT NULL, "
                + "failed_attempts INTEGER NOT NULL DEFAULT 0, "
                + "locked_until TEXT, "
                + "role TEXT NOT NULL DEFAULT 'ADMIN'"
                + ");";
        try (Connection conn = connect(); Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
            ensureUserColumns(stmt);
        } catch (SQLException e) {
            System.err.println("Failed to initialize USERS table.");
        }
    }

    private void ensureUserColumns(Statement stmt) throws SQLException {
        Set<String> columns = new HashSet<>();
        try (ResultSet rs = stmt.executeQuery("PRAGMA table_info(USERS)")) {
            while (rs.next()) {
                columns.add(rs.getString("name").toLowerCase());
            }
        }
        if (!columns.contains("failed_attempts")) {
            stmt.execute("ALTER TABLE USERS ADD COLUMN failed_attempts INTEGER NOT NULL DEFAULT 0");
        }
        if (!columns.contains("locked_until")) {
            stmt.execute("ALTER TABLE USERS ADD COLUMN locked_until TEXT");
        }
        if (!columns.contains("role")) {
            stmt.execute("ALTER TABLE USERS ADD COLUMN role TEXT NOT NULL DEFAULT 'ADMIN'");
        }
    }

    public boolean hasAnyUsers() {
        String sql = "SELECT 1 FROM USERS LIMIT 1";
        try (Connection conn = connect();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            return rs.next();
        } catch (SQLException e) {
            System.err.println("Failed to check existing users.");
            return false;
        }
    }

    /**
     * Creates a new ADMIN user (used for initial first-run setup).
     * Clears the provided password array before returning.
     */
    public boolean createUser(String username, char[] password) {
        return createUser(username, password, Role.ADMIN);
    }

    /**
     * Creates a new user with the specified role and a randomly salted PBKDF2-HMAC-SHA256 hash.
     * Clears the provided password array before returning.
     */
    public boolean createUser(String username, char[] password, Role role) {
        try {
            if (username == null || role == null) {
                return false;
            }
            String trimmedUsername = username.trim();
            if (trimmedUsername.length() < 3 || trimmedUsername.length() > 50) {
                return false;
            }
            if (PasswordUtil.validatePasswordStrength(password) != null) {
                return false;
            }

            byte[] salt = PasswordUtil.generateSalt();
            int iterations = PasswordUtil.DEFAULT_ITERATIONS;
            String hashBase64 = PasswordUtil.hashPassword(password, salt, iterations);
            String saltBase64 = Base64.getEncoder().encodeToString(salt);

            String sql = "INSERT INTO USERS("
                    + "username, password_hash, password_salt, iterations, created_at, "
                    + "failed_attempts, locked_until, role"
                    + ") VALUES(?, ?, ?, ?, ?, 0, NULL, ?)";
            try (Connection conn = connect();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, trimmedUsername);
                pstmt.setString(2, hashBase64);
                pstmt.setString(3, saltBase64);
                pstmt.setInt(4, iterations);
                pstmt.setString(5, Instant.now().toString());
                pstmt.setString(6, role.name());
                pstmt.executeUpdate();
                return true;
            } catch (SQLException e) {
                return false;
            }
        } finally {
            PasswordUtil.clearChars(password);
        }
    }

    public List<UserRecord> getAllUsers(Role callerRole) {
        if (callerRole == null || !callerRole.canManageUsers()) {
            throw new SecurityException("Access denied: ADMIN role required to view users.");
        }

        List<UserRecord> users = new ArrayList<>();
        String sql = "SELECT user_id, username, role, failed_attempts, locked_until, created_at "
                + "FROM USERS ORDER BY user_id ASC";
        try (Connection conn = connect();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                Role role = Role.fromString(rs.getString("role"));
                users.add(new UserRecord(
                        rs.getInt("user_id"),
                        rs.getString("username"),
                        role,
                        rs.getInt("failed_attempts"),
                        rs.getString("locked_until"),
                        rs.getString("created_at")
                ));
            }
        } catch (SQLException | IllegalArgumentException e) {
            System.err.println("Failed to load users.");
        }
        return users;
    }

    public boolean updateUserRole(Role callerRole, String targetUsername, Role newRole) {
        if (callerRole == null || !callerRole.canManageUsers()) {
            throw new SecurityException("Access denied: ADMIN role required to update roles.");
        }
        if (targetUsername == null || targetUsername.trim().isEmpty() || newRole == null) {
            return false;
        }

        String trimmedTarget = targetUsername.trim();
        try (Connection conn = connect(); Statement txStmt = conn.createStatement()) {
            txStmt.execute("PRAGMA busy_timeout = 3000;");
            txStmt.execute("BEGIN IMMEDIATE");
            boolean inTx = true;
            try {
                String currentRoleStr = null;
                try (PreparedStatement pstmt = conn.prepareStatement(
                        "SELECT role FROM USERS WHERE username = ?")) {
                    pstmt.setString(1, trimmedTarget);
                    try (ResultSet rs = pstmt.executeQuery()) {
                        if (rs.next()) {
                            currentRoleStr = rs.getString("role");
                        }
                    }
                }
                if (currentRoleStr == null) {
                    txStmt.execute("ROLLBACK");
                    inTx = false;
                    return false;
                }

                Role currentRole = Role.fromString(currentRoleStr);
                if (currentRole == Role.ADMIN && newRole != Role.ADMIN) {
                    try (Statement countStmt = conn.createStatement();
                         ResultSet rs = countStmt.executeQuery(
                                 "SELECT COUNT(*) FROM USERS WHERE role = 'ADMIN'")) {
                        if (rs.next() && rs.getInt(1) <= 1) {
                            txStmt.execute("ROLLBACK");
                            inTx = false;
                            return false;
                        }
                    }
                }

                try (PreparedStatement updateStmt = conn.prepareStatement(
                        "UPDATE USERS SET role = ? WHERE username = ?")) {
                    updateStmt.setString(1, newRole.name());
                    updateStmt.setString(2, trimmedTarget);
                    updateStmt.executeUpdate();
                }

                txStmt.execute("COMMIT");
                inTx = false;
                return true;
            } catch (SQLException | IllegalArgumentException e) {
                if (inTx) {
                    try {
                        txStmt.execute("ROLLBACK");
                    } catch (SQLException ignored) {
                        // Ignore rollback error after failed transaction.
                    }
                }
                return false;
            }
        } catch (SQLException e) {
            System.err.println("Failed to update user role.");
            return false;
        }
    }

    /**
     * Authenticates a user against the stored PBKDF2 hash.
     * Clears the provided password array before returning.
     */
    public boolean authenticate(String username, char[] password) {
        return authenticateWithResult(username, password).isSuccess();
    }

    /**
     * Authenticates a user with failed-attempt tracking, temporary account lockout, and role lookup.
     * Clears the provided password array before returning.
     */
    public AuthResult authenticateWithResult(String username, char[] password) {
        try {
            if (username == null || username.trim().isEmpty()
                    || password == null || password.length == 0) {
                return new AuthResult(AuthResult.Status.INVALID_CREDENTIALS, 0L, 0);
            }

            String trimmedUsername = username.trim();
            boolean userFound = false;
            int userId = -1;
            String storedHash = null;
            String storedSalt = null;
            int iterations = 0;
            int failedAttempts = 0;
            String lockedUntilStr = null;
            String roleStr = null;
            Instant now = Instant.now();

            try (Connection conn = connect(); Statement txStmt = conn.createStatement()) {
                txStmt.execute("PRAGMA busy_timeout = 3000;");
                txStmt.execute("BEGIN IMMEDIATE");
                boolean inTx = true;
                try {
                    String selectSql = "SELECT user_id, password_hash, password_salt, iterations, "
                            + "failed_attempts, locked_until, role FROM USERS WHERE username = ?";
                    try (PreparedStatement pstmt = conn.prepareStatement(selectSql)) {
                        pstmt.setString(1, trimmedUsername);
                        try (ResultSet rs = pstmt.executeQuery()) {
                            if (rs.next()) {
                                userFound = true;
                                userId = rs.getInt("user_id");
                                storedHash = rs.getString("password_hash");
                                storedSalt = rs.getString("password_salt");
                                iterations = rs.getInt("iterations");
                                failedAttempts = rs.getInt("failed_attempts");
                                lockedUntilStr = rs.getString("locked_until");
                                roleStr = rs.getString("role");
                            }
                        }
                    }

                    if (!userFound) {
                        txStmt.execute("COMMIT");
                        inTx = false;
                    } else {
                        if (lockedUntilStr != null && !lockedUntilStr.isBlank()) {
                            Instant lockExpiry = parseInstantSafely(lockedUntilStr);
                            if (lockExpiry != null && now.isBefore(lockExpiry)) {
                                long remainingMs = Duration.between(now, lockExpiry).toMillis();
                                long remainingSeconds = Math.max(1L, (remainingMs + 999L) / 1000L);
                                txStmt.execute("COMMIT");
                                inTx = false;
                                return new AuthResult(AuthResult.Status.LOCKED, remainingSeconds, failedAttempts);
                            }
                            // Lock has expired (or timestamp was invalid): grant fresh attempts.
                            failedAttempts = 0;
                        }

                        boolean passwordValid = PasswordUtil.verifyPassword(
                                password, storedHash, storedSalt, iterations);

                        if (passwordValid) {
                            Role userRole;
                            try {
                                userRole = Role.fromString(roleStr);
                            } catch (IllegalArgumentException e) {
                                // Fail closed if stored role is corrupted or unrecognized.
                                txStmt.execute("COMMIT");
                                inTx = false;
                                return new AuthResult(AuthResult.Status.ERROR, 0L, 0, null);
                            }
                            updateLockoutState(conn, userId, 0, null);
                            txStmt.execute("COMMIT");
                            inTx = false;
                            return new AuthResult(AuthResult.Status.SUCCESS, 0L, 0, userRole);
                        }

                        int nextFailedAttempts = failedAttempts + 1;
                        if (nextFailedAttempts >= MAX_FAILED_ATTEMPTS) {
                            String newLockedUntil = now.plusSeconds(LOCKOUT_DURATION_SECONDS).toString();
                            updateLockoutState(conn, userId, nextFailedAttempts, newLockedUntil);
                            txStmt.execute("COMMIT");
                            inTx = false;
                            return new AuthResult(
                                    AuthResult.Status.LOCKED, LOCKOUT_DURATION_SECONDS, nextFailedAttempts);
                        }

                        updateLockoutState(conn, userId, nextFailedAttempts, null);
                        txStmt.execute("COMMIT");
                        inTx = false;
                        return new AuthResult(AuthResult.Status.INVALID_CREDENTIALS, 0L, nextFailedAttempts);
                    }
                } catch (SQLException e) {
                    if (inTx) {
                        try {
                            txStmt.execute("ROLLBACK");
                        } catch (SQLException ignored) {
                            // Ignore rollback error after failed transaction.
                        }
                    }
                    throw e;
                }
            } catch (SQLException e) {
                System.err.println("Authentication database error.");
                return new AuthResult(AuthResult.Status.ERROR, 0L, 0);
            }

            // Run equivalent PBKDF2 work outside the write lock to reduce timing difference.
            PasswordUtil.verifyPassword(
                    password, DUMMY_HASH_BASE64, DUMMY_SALT_BASE64, PasswordUtil.DEFAULT_ITERATIONS);
            return new AuthResult(AuthResult.Status.INVALID_CREDENTIALS, 0L, 0);
        } finally {
            PasswordUtil.clearChars(password);
        }
    }

    private void updateLockoutState(Connection conn, int userId, int failedAttempts, String lockedUntil)
            throws SQLException {
        String updateSql = "UPDATE USERS SET failed_attempts = ?, locked_until = ? WHERE user_id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(updateSql)) {
            pstmt.setInt(1, failedAttempts);
            if (lockedUntil == null) {
                pstmt.setNull(2, java.sql.Types.VARCHAR);
            } else {
                pstmt.setString(2, lockedUntil);
            }
            pstmt.setInt(3, userId);
            pstmt.executeUpdate();
        }
    }

    private Instant parseInstantSafely(String value) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
