CREATE TABLE IF NOT EXISTS photo_sessions (
    id           SERIAL PRIMARY KEY,
    client_id    INTEGER NOT NULL,
    session_type TEXT NOT NULL,
    photographer TEXT NOT NULL,
    minutes      INTEGER NOT NULL DEFAULT 0,
    paid         BOOLEAN NOT NULL DEFAULT FALSE
);
