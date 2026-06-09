package lab6.server.auth;

import lab6.common.net.Credentials;
import lab6.server.db.UserRepository;

import java.util.Optional;

/**
 * Регистрация и аутентификация пользователей.
 * <p>Пароли хэшируются {@link PasswordHasher} (MD2) и сравниваются с записью в БД
 * через {@link UserRepository}.
 */
public final class AuthService {

    private final UserRepository users;

    public AuthService(UserRepository users) {
        this.users = users;
    }

    /**
     * Регистрирует нового пользователя.
     *
     * @return {@code true}, если пользователь успешно создан;
     *         {@code false}, если логин уже занят
     */
    public boolean register(String login, String password) {
        validate(login, password);
        return users.register(login, PasswordHasher.hash(password));
    }

    /**
     * @return {@code true}, если учётные данные совпадают с сохранёнными
     */
    public boolean authenticate(Credentials credentials) {
        if (credentials == null) return false;
        Optional<String> stored = users.findPasswordHash(credentials.getLogin());
        if (stored.isEmpty()) return false;
        String provided = PasswordHasher.hash(credentials.getPassword());
        return stored.get().equals(provided);
    }

    private static void validate(String login, String password) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException("login не может быть пустым");
        }
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("password не может быть пустым");
        }
        if (login.length() > 64) {
            throw new IllegalArgumentException("login не длиннее 64 символов");
        }
    }
}
