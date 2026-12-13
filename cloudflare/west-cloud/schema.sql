CREATE TABLE IF NOT EXISTS accounts (
  id TEXT PRIMARY KEY,
  google_subject TEXT UNIQUE NOT NULL
);
CREATE TABLE IF NOT EXISTS records (
  owner TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  kind TEXT NOT NULL,
  record_id TEXT NOT NULL,
  revision INTEGER NOT NULL,
  operation TEXT NOT NULL,
  payload TEXT,
  PRIMARY KEY(owner,kind,record_id)
);
