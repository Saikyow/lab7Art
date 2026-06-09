package lab6.common.model;

import java.io.Serializable;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.Objects;

/**
 * Город, хранимый в коллекции.
 * <p>{@code id} выдаётся БД (sequence). Поле {@code ownerLogin} хранит логин
 * пользователя, создавшего этот объект — модифицировать объект может только он.
 */
public final class City implements Serializable, Comparable<City> {
    private static final long serialVersionUID = 2L;

    private static final Comparator<City> NATURAL = Comparator
            .comparing((City c) -> c.name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(c -> c.area)
            .thenComparing(c -> c.population)
            .thenComparing(c -> c.id);

    private final int id;
    private final String name;
    private final Coordinates coordinates;
    private final ZonedDateTime creationDate;
    private final Double area;
    private final Long population;
    private final int metersAboveSeaLevel;
    private final double timezone;
    private final int carCode;
    private final StandardOfLiving standardOfLiving;
    private final Human governor;
    private final String ownerLogin;

    public City(int id,
                String name,
                Coordinates coordinates,
                ZonedDateTime creationDate,
                Double area,
                Long population,
                int metersAboveSeaLevel,
                double timezone,
                int carCode,
                StandardOfLiving standardOfLiving,
                Human governor,
                String ownerLogin) {
        if (id <= 0) throw new IllegalArgumentException("id должен быть больше 0");
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("name не может быть пустым");
        if (coordinates == null) throw new IllegalArgumentException("coordinates не может быть null");
        if (creationDate == null) throw new IllegalArgumentException("creationDate не может быть null");
        if (area == null || area <= 0) throw new IllegalArgumentException("area должно быть больше 0");
        if (population == null || population <= 0) throw new IllegalArgumentException("population должно быть больше 0");
        if (timezone <= -13 || timezone > 15) throw new IllegalArgumentException("timezone должен быть в (-13; 15]");
        if (carCode <= 0 || carCode > 1000) throw new IllegalArgumentException("carCode должен быть в (0; 1000]");
        if (governor == null) throw new IllegalArgumentException("governor не может быть null");
        if (ownerLogin == null || ownerLogin.isBlank()) throw new IllegalArgumentException("ownerLogin не может быть пустым");

        this.id = id;
        this.name = name.trim();
        this.coordinates = coordinates;
        this.creationDate = creationDate;
        this.area = area;
        this.population = population;
        this.metersAboveSeaLevel = metersAboveSeaLevel;
        this.timezone = timezone;
        this.carCode = carCode;
        this.standardOfLiving = standardOfLiving;
        this.governor = governor;
        this.ownerLogin = ownerLogin;
    }

    /**
     * Фабрика: создаёт {@code City} из пользовательской формы и серверных автогенерируемых полей.
     */
    public static City of(int id, ZonedDateTime creationDate, CityData data, String ownerLogin) {
        return new City(
                id,
                data.getName(),
                data.getCoordinates(),
                creationDate,
                data.getArea(),
                data.getPopulation(),
                data.getMetersAboveSeaLevel(),
                data.getTimezone(),
                data.getCarCode(),
                data.getStandardOfLiving(),
                data.getGovernor(),
                ownerLogin
        );
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public Coordinates getCoordinates() { return coordinates; }
    public ZonedDateTime getCreationDate() { return creationDate; }
    public Double getArea() { return area; }
    public Long getPopulation() { return population; }
    public int getMetersAboveSeaLevel() { return metersAboveSeaLevel; }
    public double getTimezone() { return timezone; }
    public int getCarCode() { return carCode; }
    public StandardOfLiving getStandardOfLiving() { return standardOfLiving; }
    public Human getGovernor() { return governor; }
    public String getOwnerLogin() { return ownerLogin; }

    @Override
    public int compareTo(City other) {
        return NATURAL.compare(this, other);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof City)) return false;
        return id == ((City) o).id;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "City{id=" + id
                + ", name='" + name + '\''
                + ", coordinates=" + coordinates
                + ", creationDate=" + creationDate
                + ", area=" + area
                + ", population=" + population
                + ", metersAboveSeaLevel=" + metersAboveSeaLevel
                + ", timezone=" + timezone
                + ", carCode=" + carCode
                + ", standardOfLiving=" + standardOfLiving
                + ", governor=" + governor
                + ", ownerLogin='" + ownerLogin + '\''
                + '}';
    }
}
