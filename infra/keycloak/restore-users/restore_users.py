"""
Put every user of the user-reputation database back into the Keycloak realm "hiddenpath".

Why: users who registered on the old Keycloak (container without a volume) exist in the
app database but not in the Docker Keycloak, so their login fails with "user_not_found".

How each app user is handled (the link between both is users.keycloak_id == Keycloak user id == JWT "sub"):
  OK      a Keycloak user already has that id                      -> nothing to do
  RELINK  a Keycloak user has the same email but another id        -> relink.sql updates users.keycloak_id
          (e.g. traveler1/guide1/admin1, re-created by the realm import with new ids)
  CREATE  not in Keycloak at all                                    -> created with the SAME id (partial import),
          username = email, realm role "guide" if their guide application was APPROVED,
          temporary password (must be changed at first login)
  SKIP    no keycloak_id in the app database                        -> listed only

Standard library only. Dry run by default; --apply to write to Keycloak.
Run it in a container on the hiddenpath-net network (see README.md next to this file).
"""
import argparse
import datetime
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

REALM = "hiddenpath"


def http(method, url, token=None, body=None, form=None):
    headers = {}
    data = None
    if token:
        headers["Authorization"] = "Bearer " + token
    if form is not None:
        data = urllib.parse.urlencode(form).encode()
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    elif body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            raw = resp.read()
            return json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        sys.exit(f"ERROR {method} {url} -> HTTP {e.code}: {e.read().decode(errors='replace')[:500]}")
    except urllib.error.URLError as e:
        sys.exit(f"ERROR cannot reach {url}: {e.reason}")


def admin_token(kc, user, password):
    res = http("POST", f"{kc}/realms/master/protocol/openid-connect/token",
               form={"grant_type": "password", "client_id": "admin-cli",
                     "username": user, "password": password})
    return res["access_token"]


def keycloak_users(kc, token):
    users, first = [], 0
    while True:
        page = http("GET", f"{kc}/admin/realms/{REALM}/users?briefRepresentation=false&first={first}&max=200",
                    token=token)
        users += page
        if len(page) < 200:
            return users
        first += 200


def sql_str(value):
    return "'" + str(value).replace("'", "''") + "'"


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--users", default="app-users.json", help="JSON exported from the app database")
    p.add_argument("--out", default=".", help="folder for the backup, relink.sql and report")
    p.add_argument("--keycloak", default=os.getenv("KC_URL", "http://keycloak:8080"))
    p.add_argument("--admin", default=os.getenv("KEYCLOAK_ADMIN", "admin"))
    p.add_argument("--admin-password", default=os.getenv("KEYCLOAK_ADMIN_PASSWORD", "admin"))
    p.add_argument("--temp-password", default=os.getenv("TEMP_PASSWORD", "ChangeMe123!"),
                   help="temporary password of the created users (changed at first login)")
    p.add_argument("--apply", action="store_true", help="really create the users (default: dry run)")
    args = p.parse_args()

    with open(args.users, encoding="utf-8") as f:
        app_users = json.load(f) or []

    token = admin_token(args.keycloak, args.admin, args.admin_password)
    kc_users = keycloak_users(args.keycloak, token)

    os.makedirs(args.out, exist_ok=True)
    stamp = datetime.datetime.now().strftime("%Y%m%d-%H%M%S")
    backup = os.path.join(args.out, f"keycloak-users-backup-{stamp}.json")
    with open(backup, "w", encoding="utf-8") as f:
        json.dump(kc_users, f, indent=2)

    by_id = {u["id"]: u for u in kc_users}
    by_email = {u["email"].lower(): u for u in kc_users if u.get("email")}

    ok, relink, create, skip = [], [], [], []
    for u in app_users:
        email = (u.get("email") or "").strip()
        if not u.get("keycloak_id"):
            skip.append(u)
        elif u["keycloak_id"] in by_id:
            ok.append(u)
        elif email.lower() in by_email:
            relink.append((u, by_email[email.lower()]["id"]))
        else:
            create.append(u)

    to_import = []
    for u in create:
        roles = ["default-roles-hiddenpath"]          # includes "traveler"
        if u.get("approved_guide"):
            roles.append("guide")
        to_import.append({
            "id": u["keycloak_id"],
            "username": u["email"].lower(),
            "email": u["email"],
            "firstName": u.get("first_name") or "",
            "lastName": u.get("last_name") or "",
            "enabled": True,
            "emailVerified": True,
            "realmRoles": roles,
            "credentials": [{"type": "password", "value": args.temp_password, "temporary": True}],
            "requiredActions": ["UPDATE_PASSWORD"],
        })

    relink_sql = os.path.join(args.out, "relink.sql")
    with open(relink_sql, "w", encoding="utf-8") as f:
        f.write("-- Points users.keycloak_id at the current Keycloak user with the same email.\n")
        f.write("BEGIN;\n")
        for u, new_id in relink:
            f.write(f"UPDATE users SET keycloak_id = {sql_str(new_id)} WHERE id = {sql_str(u['id'])};"
                    f"  -- {u['email']} (was {u['keycloak_id']})\n")
        f.write("COMMIT;\n")

    print(f"Keycloak realm '{REALM}': {len(kc_users)} users (backup: {backup})")
    print(f"App database: {len(app_users)} users\n")
    print(f"OK      {len(ok):4}  already in Keycloak with the right id")
    print(f"RELINK  {len(relink):4}  same email in Keycloak, other id -> {relink_sql}")
    for u, new_id in relink:
        print(f"          {u['email']}: {u['keycloak_id']} -> {new_id}")
    print(f"CREATE  {len(create):4}  missing from Keycloak, created with the same id")
    for u in create:
        print(f"          {u['email']}{'  (+ guide role)' if u.get('approved_guide') else ''}")
    print(f"SKIP    {len(skip):4}  no keycloak_id in the app database")
    for u in skip:
        print(f"          {u.get('email')}")

    if not args.apply:
        print("\nDRY RUN: nothing was written to Keycloak. Run again with --apply.")
        return
    if to_import:
        res = http("POST", f"{args.keycloak}/admin/realms/{REALM}/partialImport", token=token,
                   body={"ifResourceExists": "SKIP", "users": to_import})
        print(f"\nKeycloak partial import: added={res.get('added')} skipped={res.get('skipped')}")
        for r in res.get("results", []):
            if r.get("action") != "ADDED":
                print(f"  {r.get('action')}: {r.get('resourceName')}")
    else:
        print("\nNothing to create in Keycloak.")
    if relink:
        print(f"Now run {relink_sql} on the app database (see README.md).")


if __name__ == "__main__":
    main()
