package lab6.common.net;

import lab6.common.model.CityData;
import lab6.common.model.StandardOfLiving;

import java.io.Serializable;

/**
 * Объект сетевого запроса от клиента к серверу.
 * Хранит тип команды, типизированный набор аргументов и учётные данные пользователя.
 * <p>Учётные данные ({@link Credentials}) отправляются с каждым запросом: сервер при
 * каждом обращении сверяет логин и MD2-хэш пароля с записью в БД.
 */
public final class Request implements Serializable {
    private static final long serialVersionUID = 2L;

    private final CommandName command;
    private final Integer id;
    private final CityData cityData;
    private final Double timezone;
    private final StandardOfLiving standardOfLiving;
    private final Credentials credentials;

    private Request(CommandName command,
                    Integer id,
                    CityData cityData,
                    Double timezone,
                    StandardOfLiving standardOfLiving,
                    Credentials credentials) {
        this.command = command;
        this.id = id;
        this.cityData = cityData;
        this.timezone = timezone;
        this.standardOfLiving = standardOfLiving;
        this.credentials = credentials;
    }

    public static Request simple(CommandName command, Credentials credentials) {
        return new Request(command, null, null, null, null, credentials);
    }

    public static Request withCity(CommandName command, CityData data, Credentials credentials) {
        return new Request(command, null, data, null, null, credentials);
    }

    public static Request withId(CommandName command, int id, Credentials credentials) {
        return new Request(command, id, null, null, null, credentials);
    }

    public static Request withIdAndCity(CommandName command, int id, CityData data, Credentials credentials) {
        return new Request(command, id, data, null, null, credentials);
    }

    public static Request withTimezone(CommandName command, double timezone, Credentials credentials) {
        return new Request(command, null, null, timezone, null, credentials);
    }

    public static Request withStandardOfLiving(CommandName command, StandardOfLiving sol, Credentials credentials) {
        return new Request(command, null, null, null, sol, credentials);
    }

    public CommandName getCommand() { return command; }
    public Integer getId() { return id; }
    public CityData getCityData() { return cityData; }
    public Double getTimezone() { return timezone; }
    public StandardOfLiving getStandardOfLiving() { return standardOfLiving; }
    public Credentials getCredentials() { return credentials; }
}
