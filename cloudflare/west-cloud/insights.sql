CREATE TABLE IF NOT EXISTS insight_plays (
 seq INTEGER PRIMARY KEY AUTOINCREMENT,
 owner TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
 identity TEXT NOT NULL,
 payload TEXT NOT NULL,
 UNIQUE(owner,identity)
);
CREATE INDEX IF NOT EXISTS insight_delta ON insight_plays(owner,seq);
CREATE TABLE IF NOT EXISTS insight_taste (
 owner TEXT PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
 moods TEXT NOT NULL
);
