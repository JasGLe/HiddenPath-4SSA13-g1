# Restore the app users into the Docker Keycloak

The user-reputation database was copied into Docker, but Keycloak started from the realm file only.
Users who registered on the old Keycloak are in the app database but not in Keycloak, so their login
fails with `user_not_found`. The old Keycloak kept its data inside its container (no volume), so that
data, passwords included, was deleted with the container: the users are rebuilt from the app database.

`restore_users.py` compares the app's `users` table with the realm `hiddenpath`
(link: `users.keycloak_id` = Keycloak user id = JWT `sub`):

| Result | Meaning | What happens |
|--------|---------|--------------|
| OK     | Keycloak already has a user with that id | nothing |
| RELINK | Keycloak has the same email with another id (traveler1, guide1, admin1 from the realm file) | `relink.sql` updates `users.keycloak_id` |
| CREATE | not in Keycloak | created with the **same id**, username = email, role `guide` if their guide application is APPROVED, temporary password `ChangeMe123!` that must be changed at first login |
| SKIP   | no `keycloak_id` in the app database | listed only |

Passwords can't be recovered (the app never stored them, the old Keycloak is gone). Each restored
user signs in with the temporary password and Keycloak asks for a new one right away.
"Forgot password" also works (the email goes to Mailpit, http://localhost:8025).

## Run it (zsh, from the repo root, whole stack up)

```zsh
mkdir -p "$HOME/hiddenpath-kc-restore"

# 1. Backup of the app database
docker exec hiddenpath-postgres-user-reputation pg_dump -U hiddenpath -d user_reputation_db \
  > "$HOME/hiddenpath-kc-restore/user_reputation_db-before.sql"

# 2. Export the app users as JSON
docker exec hiddenpath-postgres-user-reputation psql -U hiddenpath -d user_reputation_db -At -c "
  SELECT coalesce(json_agg(json_build_object(
    'id', u.id, 'keycloak_id', u.keycloak_id, 'email', u.email,
    'first_name', u.first_name, 'last_name', u.last_name,
    'approved_guide', EXISTS (SELECT 1 FROM guide_applications g
                              WHERE g.applicant_id = u.id AND g.status = 'APPROVED'))), '[]')
  FROM users u" > "$HOME/hiddenpath-kc-restore/app-users.json"

# 3. Dry run: shows OK / RELINK / CREATE / SKIP, writes a Keycloak users backup + relink.sql, changes nothing
docker run --rm --network hiddenpath-net \
  -v "$PWD/infra/keycloak/restore-users:/app:ro" -v "$HOME/hiddenpath-kc-restore:/work" -w /work \
  python:3.13-alpine python -I /app/restore_users.py

# 4. Apply: creates the missing users in Keycloak
docker run --rm --network hiddenpath-net \
  -v "$PWD/infra/keycloak/restore-users:/app:ro" -v "$HOME/hiddenpath-kc-restore:/work" -w /work \
  python:3.13-alpine python -I /app/restore_users.py --apply

# 5. Relink the realm-file users (only if the dry run listed RELINK lines)
docker exec -i hiddenpath-postgres-user-reputation psql -U hiddenpath -d user_reputation_db \
  < "$HOME/hiddenpath-kc-restore/relink.sql"
```

Options: `--temp-password 'Other123!'` (single quotes in zsh because of `!`),
`-e KEYCLOAK_ADMIN=... -e KEYCLOAK_ADMIN_PASSWORD=...` after `docker run` if the Keycloak admin is not admin/admin.
Running it again is safe (redo step 2 first so the export is fresh): users already present are reported OK and skipped.

## Check

Log in on http://localhost:4200 with a restored email and `ChangeMe123!`: Keycloak asks for a new
password, then the app opens with the user's existing profile, reviews and reputation.

## Undo

- App database: only `relink.sql` changes it, and each line's comment keeps the old id.
  The full dump from step 1 is in `user_reputation_db-before.sql`.
- Keycloak: delete the CREATE users in the console (Users), the state before is in `keycloak-users-backup-*.json`.
