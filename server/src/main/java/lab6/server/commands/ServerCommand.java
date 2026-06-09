package lab6.server.commands;

import lab6.common.net.Request;
import lab6.common.net.Response;
import lab6.server.core.CollectionManager;

/**
 * Команда, выполняемая на стороне сервера.
 * <p>{@code ownerLogin} — логин уже аутентифицированного пользователя; для команд
 * модификации это владелец, от чьего имени совершается операция.
 */
@FunctionalInterface
public interface ServerCommand {
    Response execute(Request request, CollectionManager manager, String ownerLogin);
}
