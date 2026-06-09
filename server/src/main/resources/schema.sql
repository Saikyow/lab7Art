CREATE SEQUENCE IF NOT EXISTS city_id_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS users (
    login VARCHAR(64) PRIMARY KEY,
    password_hash VARCHAR(64) NOT NULL
);

CREATE TABLE IF NOT EXISTS cities (
    id INTEGER PRIMARY KEY DEFAULT nextval('city_id_seq'),
    name VARCHAR(255) NOT NULL CHECK (length(trim(name)) > 0),
    coord_x BIGINT NOT NULL CHECK (coord_x > -690),
    coord_y REAL NOT NULL,
    creation_date TIMESTAMP WITH TIME ZONE NOT NULL,
    area DOUBLE PRECISION NOT NULL CHECK (area > 0),
    population BIGINT NOT NULL CHECK (population > 0),
    meters_above_sea_level INTEGER NOT NULL,
    timezone DOUBLE PRECISION NOT NULL CHECK (timezone > -13 AND timezone <= 15),
    car_code INTEGER NOT NULL CHECK (car_code > 0 AND car_code <= 1000),
    standard_of_living VARCHAR(32),
    governor_name VARCHAR(255) NOT NULL CHECK (length(trim(governor_name)) > 0),
    owner_login VARCHAR(64) NOT NULL REFERENCES users(login)
);

ALTER SEQUENCE city_id_seq OWNED BY cities.id;
