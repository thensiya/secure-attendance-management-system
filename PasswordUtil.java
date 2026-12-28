import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Arrays;
import java.util.Base64;

public final class PasswordUtil {
    public static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    public static final int SALT_LENGTH_BYTES = 16;
    public static final int KEY_LENGTH_BITS = 256;
    public static final int DEFAULT_ITERATIONS = 120_000;
    public static final int MIN_PASSWORD_LENGTH = 8;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private PasswordUtil() {
    }

    public static byte[] generateSalt() {
        byte[] salt = new byte[SALT_LENGTH_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        return salt;
    }

    public static String hashPassword(char[] password, byte[] salt, int iterations) {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("Password must not be empty.");
        }
        if (salt == null || salt.length == 0) {
            throw new IllegalArgumentException("Salt must not be empty.");
        }
        if (iterations <= 0) {
            throw new IllegalArgumentException("Iterations must be positive.");
        }

        byte[] derivedKey = deriveKey(password, salt, iterations, KEY_LENGTH_BITS);
        try {
            return Base64.getEncoder().encodeToString(derivedKey);
        } finally {
            Arrays.fill(derivedKey, (byte) 0);
        }
    }

    public static boolean verifyPassword(char[] password, String storedHashBase64,
                                         String storedSaltBase64, int iterations) {
        if (password == null || password.length == 0
                || storedHashBase64 == null || storedSaltBase64 == null
                || iterations <= 0) {
            return false;
        }

        byte[] expectedHash = null;
        byte[] salt = null;
        byte[] actualHash = null;
        try {
            expectedHash = Base64.getDecoder().decode(storedHashBase64);
            salt = Base64.getDecoder().decode(storedSaltBase64);
            if (expectedHash.length == 0 || salt.length == 0) {
                return false;
            }
            actualHash = deriveKey(password, salt, iterations, expectedHash.length * 8);
            return MessageDigest.isEqual(actualHash, expectedHash);
        } catch (IllegalArgumentException e) {
            return false;
        } finally {
            if (expectedHash != null) {
                Arrays.fill(expectedHash, (byte) 0);
            }
            if (salt != null) {
                Arrays.fill(salt, (byte) 0);
            }
            if (actualHash != null) {
                Arrays.fill(actualHash, (byte) 0);
            }
        }
    }

    public static String validatePasswordStrength(char[] password) {
        if (password == null || password.length == 0) {
            return "Password is required.";
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            return "Password must be at least " + MIN_PASSWORD_LENGTH + " characters long.";
        }
        boolean hasNonWhitespace = false;
        for (char c : password) {
            if (!Character.isWhitespace(c)) {
                hasNonWhitespace = true;
                break;
            }
        }
        if (!hasNonWhitespace) {
            return "Password cannot contain only whitespace.";
        }
        return null;
    }

    public static void clearChars(char[] chars) {
        if (chars != null) {
            Arrays.fill(chars, '\0');
        }
    }

    private static byte[] deriveKey(char[] password, byte[] salt, int iterations, int keyLengthBits) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyLengthBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("Password hashing algorithm unavailable.", e);
        } finally {
            spec.clearPassword();
        }
    }
}
