CREATE TABLE IF NOT EXISTS clients (
    id        SERIAL PRIMARY KEY,
    full_name TEXT NOT NULL,
    phone     TEXT NOT NULL
);
