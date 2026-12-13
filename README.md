# Skylark Tasks — Internal Task Management System

Two native Kotlin / Jetpack Compose Android applications sharing one **Supabase Free Tier** backend:

1. **Skylark Tasks (`:app`)** — Phone & tablet app with role-based routing (`admin` / `user`), responsive `WindowSizeClass` navigation, and offline-first **Room + WorkManager** sync.
2. **Skylark Tasks TV (`:tv`)** — Read-only 10-foot Android TV / generic TV box dashboard with **Supabase Realtime** live updates, **6-digit admin-approved pairing**, auto-pagination, overscan margins, keep-awake, and boot auto-start.

## Project Structure

- `:core:common` — Pure Kotlin `OrgClock`, `AppError`, `Resource`.
- `:core:model` — Pure Kotlin domain models & enums (`Task`, `UserProfile`, `Category`, `AppConfig`, `TvDevice`, `DashboardSummary`).
- `:core:designsystem` — Skylark Material 3 light/dark theme tokens & shared Compose components.
- `:core:data` — `supabase-kt` client, Room cache + outbox queue, `SyncPendingMutationsWorker`, repositories, Hilt DI.
- `:app` — Mobile/tablet app (`dev` / `prod` flavors).
- `:tv` — Android TV app (`minSdk = 24`, Leanback launcher, `dev` / `prod` flavors).
- `supabase/` — PostgreSQL migrations, least-privilege RLS policies, seed data, and Deno/TypeScript Edge Functions.

## Quick Setup (Supabase Free Tier)

1. Create a free project at [supabase.com](https://supabase.com) (recommended region: `ap-south-1` Mumbai).
2. Disable public signups in **Authentication → Providers → Email**.
3. Run the SQL files in order inside the **Supabase SQL Editor** (or via `supabase db push`):
   - `supabase/migrations/0001_schema.sql`
   - `supabase/migrations/0002_rls.sql`
   - `supabase/migrations/0003_realtime_and_views.sql`
   - `supabase/seed.sql`
4. Create the **first Admin user** manually in **Authentication → Users**, then insert their profile row:
   ```sql
   insert into public.profiles (id, email, display_name, role, is_active)
   values ('<AUTH_USER_UUID>', 'admin@skylarkembedded.com', 'Skylark Admin', 'admin', true);
   ```
5. Deploy Edge Functions (`supabase functions deploy`):
   - `admin-create-employee`
   - `admin-set-employee-active`
   - `tv-request-pairing`
   - `tv-check-pairing`
   - `tv-approve-pairing`
   - `tv-heartbeat`
6. Copy `local.properties.example` → `local.properties` and fill in your `SUPABASE_DEV_URL` / `SUPABASE_DEV_ANON_KEY` (and `PROD` values).

## Build & Test

Open this folder in **Android Studio** (JDK 17, Android SDK 35) — Android Studio will generate/sync the Gradle wrapper automatically. Or with Gradle installed:

```powershell
gradle :core:common:test :core:model:test
gradle :app:assembleDevDebug :tv:assembleDevDebug
```

## Pairing Skylark Tasks TV

1. Install `:tv` APK on your Android TV or generic Android TV box (via ADB or USB).
2. Launch **Skylark Tasks TV** — a large 6-digit pairing code appears.
3. Open **Skylark Tasks (`:app`)** as an **Admin** → **Settings → Pair Skylark Tasks TV**, enter the code, name the display, and tap **Approve & Pair TV**.
4. The TV signs in automatically and streams today's tasks in real time. To lock/revoke a display anytime, tap **Revoke** in Settings.

## Free Tier Keep-Alive

Add `SUPABASE_PROD_URL` and `SUPABASE_PROD_ANON_KEY` to GitHub Repository Secrets so `.github/workflows/supabase-keepalive.yml` pings the project twice weekly and prevents inactivity pausing.
