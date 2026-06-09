package lab6.server.auth;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * MD2-хэширование паролей (требование ТЗ).
 * <p>Алгоритм MD2 криптографически слаб; используется по требованию задания.
 */
public final class PasswordHasher {

    private PasswordHasher() {}

    /** @return шестнадцатеричное представление MD2-хэша пароля */
    public static String hash(String password) {
        if (password == null) throw new IllegalArgumentException("password не может быть null");
        try {
            MessageDigest md = MessageDigest.getInstance("MD2");
            byte[] digest = md.digest(password.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return toHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Алгоритм MD2 не поддерживается JVM", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
