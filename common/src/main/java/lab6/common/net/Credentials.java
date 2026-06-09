package lab6.common.net;

import java.io.Serializable;
import java.util.Objects;

/**
 * Учётные данные пользователя, отправляемые с каждым запросом.
 * <p>{@code password} — открытый пароль; на сервере он хэшируется алгоритмом MD2
 * перед сверкой с хранимым в БД хэшем.
 */
public final class Credentials implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String login;
    private final String password;

    public Credentials(String login, String password) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException("login не может быть пустым");
        }
        if (password == null) {
            throw new IllegalArgumentException("password не может быть null");
        }
        this.login = login.trim();
        this.password = password;
    }

    public String getLogin() { return login; }
    public String getPassword() { return password; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Credentials that)) return false;
        return login.equals(that.login) && password.equals(that.password);
    }

    @Override
    public int hashCode() {
        return Objects.hash(login, password);
    }

    @Override
    public String toString() {
        return "Credentials{login='" + login + "'}";
    }
}
