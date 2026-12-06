# Users SQL queries

[Português (Brasil)](consultas-sql.md)

These queries use the `user_accounts` PostgreSQL table. The examples are for
diagnostics and administration; avoid sharing results because they may contain
personal data. None of the queries requires the `password_hash` field.

## Connect to the development database

With the `db` service started by Docker Compose, run from the project root:

```bash
docker compose exec db psql -U users -d users
```

Run the commands below inside `psql`. To exit, use `\q`. In other environments,
connect to the Users database with the appropriate credentials and permissions;
do not use production data in shared examples.

## Queries

### List recent accounts

```sql
SELECT id, email, role, status, created_at, updated_at
FROM user_accounts
ORDER BY created_at DESC
LIMIT 50;
```

### Find an account by email

Change the value of `email` before running the query. The search normalises
surrounding spaces and uppercase letters, as in registration.

```sql
\set email 'artist@example.com'

SELECT id, email, role, status, created_at, updated_at
FROM user_accounts
WHERE email = lower(btrim(:'email'));
```

### Check the artist account

```sql
SELECT id, email, status, created_at, updated_at
FROM user_accounts
WHERE role = 'ARTIST';
```

An account can publish when it exists, has the `ARTIST` role and is `ACTIVE`.
For authorisation decisions, Catalogue must use the endpoint documented in
the [README](../README.md#artist-authorisation-for-catalogue), not direct
database access.

### Count accounts by role and status

```sql
SELECT role, status, count(*) AS total
FROM user_accounts
GROUP BY role, status
ORDER BY role, status;
```

## Status changes

Direct database changes bypass application rules and any auditing. Only make
them with authorisation, preferably in development, and verify the account ID
and current status before executing them. In production, follow the
environment's operational and backup procedures.

In `psql`, replace the value below with the confirmed account ID:

```sql
\set account_id '00000000-0000-0000-0000-000000000000'

SELECT id, email, role, status, updated_at
FROM user_accounts
WHERE id = :'account_id'::uuid;
```

### Disable an account

```sql
UPDATE user_accounts
SET status = 'DISABLED', updated_at = CURRENT_TIMESTAMP
WHERE id = :'account_id'::uuid AND status <> 'DISABLED'
RETURNING id, role, status, updated_at;
```

### Reactivate an account

```sql
UPDATE user_accounts
SET status = 'ACTIVE', updated_at = CURRENT_TIMESTAMP
WHERE id = :'account_id'::uuid AND status <> 'ACTIVE'
RETURNING id, role, status, updated_at;
```

If no row is returned, the ID does not exist or the account is already in the
requested state. After a change, the authorisation check consults the current
database status, including for previously issued tokens.
