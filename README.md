# Ledger (native Android khata app)

Real native app (Kotlin + Jetpack Compose). No WebView. Talks to a small PHP + MySQL API.

## 1. Server (once)
1. phpMyAdmin > your database > SQL tab > paste `backend/schema.sql` > Go. (Tables start with `lk_`, so nothing else is touched.)
2. Edit `backend/config.php` with your database details.
3. Upload `api.php` and `config.php` to a folder on your site, e.g. `https://yourdomain.com/ledger-api/`.
4. Open `https://yourdomain.com/ledger-api/api.php?r=parties` in a browser. You should see `{"error":"Please sign in again.","ok":false}`. That means the API is alive.
5. After you and your team have signed up, set `REGISTRATION_OPEN` to `false` in `config.php` if you do not want strangers to sign up.

## 2. Build the APK (no Android Studio)
1. Create a **private** GitHub repo and upload everything in this folder. If your upload token cannot write workflow files, add `docs/build.yml.txt` by hand as `.github/workflows/build.yml` in the GitHub web editor and delete the old `build-apk.yml` and `unzip.yml`.
2. Actions > **Build Android APK** > Run workflow. Enter the API folder address (with https and the trailing slash), version name and version code.
3. Download the `Ledger-APK` artifact, unzip, install the `.apk`.

### Release signing (do before real use)
Without these secrets the workflow builds a **debug** APK, which can't be updated in place later.
```
keytool -genkeypair -keystore ledger.jks -alias ledger -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 ledger.jks
```
Repo > Settings > Secrets > Actions: `KEYSTORE_BASE64` (output above), `KEYSTORE_PASSWORD` (same password for store and key), `KEY_ALIAS` (`ledger`). Keep `ledger.jks` safe. Lose it and you can never update the app.

## What the app does (v1.0)
- Sign up / sign in (phone + password), stays signed in
- Customers and suppliers, search, running balance per party
- "You gave" / "You got" entries with note and date, delete entry
- Totals: You will get / You will give
- Share statement (text), call party, one-tap WhatsApp payment reminder
- Light and dark mode follow the phone

## Server API already ahead of the app (Phase 2, tested)
`party_update`, `entry_update`, `cash_add`, `cash_update`, `cash_delete`, `cash_list`, `report` (income/expense totals by category, plus khata totals). Re-run `backend/schema.sql` once to add the `lk_cash` table; it is safe to run again. The app screens for these come after the first APK builds.

## Not in v1.0
Offline use (needs internet), receipt photos, PDF export, income/expense pages, edit party/entry, change password.
