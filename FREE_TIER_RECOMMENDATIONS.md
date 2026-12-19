# Free-Tier Infrastructure Recommendations for Skylark Tasks

Based on the `ripienaar/free-for-dev` README, compared specifically against **Skylark Tasks** (`:app` mobile + `:tv` 24/7 Android TV wallboard, currently on Supabase Free Tier with Auth, Postgres/RLS, Realtime, Edge Functions, and `avatars` Storage).

## Bottom-Line Recommendation

**Do not migrate off Supabase right now.** Your app already depends on Supabase Auth, RLS policies, Realtime, Storage, and Edge Functions — moving to another DB would mean rewriting your sync layer (`Repositories.kt`, `SkylarkDatabase.kt`, Edge Functions).

Instead, **keep Supabase Free Tier as the core backend and close every gap** (storage, durability/backups, 7-day inactivity pause, email rate limit, crash reporting, APK distribution) using free services from `free-for-dev`.

---

## 1. Best Free Stack to Pair with Supabase (Zero Rewrite)

| Need in Skylark Tasks | Best Pick from `free-for-dev` | Free Quota & Why It Fits |
| :--- | :--- | :--- |
| **Profile Photos & File Storage** *(more space than Supabase's 1 GB)* | **[Cloudflare R2](https://developers.cloudflare.com/r2/)** *(1st)* or **[Backblaze B2](https://www.backblaze.com/b2/)** / **[Tigris](https://www.tigrisdata.com/)** | **R2:** 10 GB/mo, 1M Class A & 10M Class B ops/mo. **B2:** 10 GB S3-compatible forever. **Tigris:** 5 GB S3-compatible, **no egress fees, no card required**, 10k writes & 100k reads/mo. |
| **Image Optimization / Low-Latency Delivery** *(for TV & mobile avatars)* | **[ImageKit](https://imagekit.io)** or **[Gumlet](https://www.gumlet.com/)** | **ImageKit:** 20 GB bandwidth/mo + on-the-fly resizing/optimization. **Gumlet:** 30 GB/mo images + 250 GB/mo video. Fast CDN delivery for 76dp TV avatars. |
| **Database Durability & Verified Backups** | **[ReviveDB](https://revivedb.dev/)** *(1st)* + **[BackupDrill](https://backupdrill.com)** | Both are **built specifically for Supabase**: **ReviveDB** backs up DB + Auth + Storage + Edge Functions (weekly, 3 recovery points, restore-verified). **BackupDrill** backs up to your own S3/R2/B2 bucket (weekly + 1 restore drill). |
| **Reliability (Stop 7-Day Pause) & Uptime Alerts** | **[UptimeRobot](https://uptimerobot.com/)** or **[Pingzen](https://pingzen.dev)** or **[hypermonitors.com](https://hypermonitors.com)** | Keep your Supabase project active & alert on outages. **Pingzen:** 55 monitors (1-min checks). **UptimeRobot:** 50 monitors (5-min). **hypermonitors:** 5 monitors checked from **Singapore (SG)**, Zurich, and NYC — good proxy for India latency. |
| **Custom SMTP** *(fixes Supabase's `email rate limit exceeded`)* | **[Resend](https://resend.com)**, **[Maileroo](https://maileroo.com)**, **[Mailjet](https://www.mailjet.com/)**, or **[OneSignal](https://onesignal.com/)** | **Resend:** 3,000/mo (100/day, 3 custom domains). **Maileroo:** 5,000/mo, unlimited domains. **Mailjet:** 6,000/mo (200/day). **OneSignal:** 10,000/mo, no card required. Plug straight into Supabase Custom SMTP settings. |
| **Push Notifications** *(task assignments / overdue alerts)* | **[OneSignal](https://onesignal.com/)** or **[Pusher Beams](https://pusher.com/beams)** | **OneSignal:** Unlimited free push notifications. **Pusher Beams:** Unlimited push for up to 2,000 MAU. |
| **Crash Reporting (Mobile + Android TV)** | **[Everframe](https://everframe.dev/)** *(best TV fit)* or **[Bugsink](https://www.bugsink.com/)** / **[Sentry](https://sentry.io/)** | **Everframe:** Explicitly supports **mobile, web, TV, and Roku** — 1,000 monthly active installs, unlimited crash reports, unlimited seats. **Bugsink:** 15k errors/mo (Sentry SDK compatible). **Sentry:** 5k errors/mo (1 user). |
| **APK Distribution** *(push `:app` & `:tv` builds to devices)* | **[Loadly](https://loadly.io)** or **[DistApp](https://distapp.app)** | **Loadly:** Completely free Android/iOS beta uploads & unlimited downloads. **DistApp:** 2 apps, 100 MB storage, unlimited downloads (fits both `:app` and `:tv`). |
| **Edge / Always-On API Proxy (Low Latency)** | **[Cloudflare Workers](https://developers.cloudflare.com/workers/)** | 100k requests/day on Cloudflare's global edge network (plus **D1:** 1 GB SQLite, 5M reads/day; **KV:** 1 GB, 100k reads/day) — useful for caching read-heavy TV snapshots. |

> **Skip for Durability:** **Ente** (free tier keeps only a **single replica** of data) and temp-host services (`file.cafe`, `GoFile.io`).

---

## 2. If You Outgrow Supabase's DB Limits (Alternatives Compared)

If you ever need **more than 500 MB DB storage**, **no 7-day pause**, or **higher throughput** (and are willing to migrate or self-host):

| Service | Free Storage | Compute / Reliability | Durability & Latency Notes | Fit for Skylark Tasks |
| :--- | :--- | :--- | :--- | :--- |
| **[Oracle Cloud Always Free](https://www.oracle.com/cloud/free/)** | **2 × 20 GB DBs** + **200 GB** block + **10 GB** object | 2 AMD VMs (1/8 OCPU, 1 GB RAM) + **2 ARM Ampere A1 cores / 12 GB RAM**, **10 TB/mo egress** | Huge storage & bandwidth; can self-host full Supabase/Postgres. **Caveat:** README explicitly warns idle instances are **reclaimed**. | Best *raw capacity* if self-hosting Supabase/Postgres with active traffic. |
| **[CockroachDB Cloud](https://www.cockroachlabs.com/pricing/)** | **10 GiB** | 50M RUs/month | Distributed SQL — strongest durability & multi-node reliability. No built-in Auth/Storage/Realtime. | Best if you need huge, resilient Postgres-compatible SQL storage. |
| **[Turso](https://turso.tech/)** | **9 GB total** | Up to 500 DBs, **1B row reads/mo** | Edge SQLite (libSQL), up to 3 locations → **very low read latency**. | Great read-heavy edge mirror, not a drop-in Postgres replacement. |
| **[Couchbase Capella](https://www.couchbase.com/products/capella/)** / **[CrateDB](https://cratedb.com/)** | **8 GB** each | Capella: 1 node forever free. CrateDB: 2 CPU / 2 GiB RAM, no card | Good capacity, NoSQL (Capella) or analytics SQL (CrateDB). | Overkill/mismatch vs Postgres unless pivoting architecture. |
| **[Nile](https://www.thenile.dev/)** | **1 GB** | **Always available, no shutdown**, 50M query tokens | 2× Supabase storage and **never pauses** on idle. | Strongest managed **always-on** Postgres upgrade. |
| **[Prisma Postgres](https://prisma.io/postgres)** | **1.01 GB** | PG 17, **zero cold starts**, 200k ops/mo, 50 DBs, no card | Bare-metal unikernels → low latency, no wake-up delay. | Great fast Postgres, though 200k ops/mo can be hit fast by TV polling. |
| **[Aiven](https://aiven.io/)** | **1 GB** | 1 CPU, 1 GB RAM (Postgres + Valkey) | Reliable managed Postgres + Redis-compatible cache. | Solid small production Postgres alternative. |
| **[Neon](https://neon.com)** | **0.5 GB DB + 5 GB S3 storage** | 100 CU-hrs/mo, scales to zero after **5 min** | Database branching + S3 storage included; **cold-start delay** when waking from zero. | Worse for 24/7 TV than always-on DBs unless TV keeps it warm. |
| **[Raff](https://rafftechnologies.com/products/managed-databases)** | **2 GB** | 1 vCPU, 1 GB RAM, 200 pooled conns, **no egress fees** | **Pauses after 7 days** without connections (same caveat as Supabase). | Good 4× storage, same idle-pause behavior. |
| **[Cloud Firestore (GCP)](https://cloud.google.com/firestore)** | **1 GB** | 50k reads, 20k writes, 20k deletes/day | Excellent native Android offline + realtime listeners, but requires full rewrite to NoSQL. *(Note: GCP `e2-micro` & Cloud Run free 1 GB egress is from North America only.)* | Viable alternative only if rebuilding without SQL/Postgres. |
| **[DynamoDB (AWS)](https://aws.amazon.com/dynamodb/)** / **[Cosmos DB (Azure)](https://azure.microsoft.com/services/cosmos-db/)** | **25 GB** each | Cosmos: 1,000 RUs/s. AWS also gives CloudFront **1 TB/mo egress** | Highest managed NoSQL free storage & durability, but requires full backend rewrite. | Best only if building a brand-new serverless API (no SQL). |
| **[Convex](https://convex.dev/)** | **Up to 1M records** | **5M function calls/mo**, built-in **WebSockets** + ACID | Strongest **real-time BaaS** alternative to Supabase for live task boards. | Best non-Supabase BaaS if you ever rebuild from scratch. |

---

## 3. Practical Priority Order for Skylark Tasks (Highest Impact, Free)

1. **Add [ReviveDB](https://revivedb.dev/)** *(weekly verified Supabase backups of DB + Auth + Storage + Edge Functions)* — fixes your biggest durability risk in ~5 minutes with zero app changes.
2. **Add [UptimeRobot](https://uptimerobot.com/) or [Pingzen](https://pingzen.dev)** — prevents Supabase's 7-day inactivity pause and alerts you if the API drops.
3. **Configure Custom SMTP with [Resend](https://resend.com) or [Maileroo](https://maileroo.com)** — eliminates Supabase's ~2 emails/hr limit permanently.
4. **Integrate [Everframe](https://everframe.dev/)** — gives you crash reporting across **both** `:app` (mobile) and `:tv` (Android TV) for free.
5. **Move media/backups to [Cloudflare R2](https://developers.cloudflare.com/r2/) (10 GB) or [Tigris](https://www.tigrisdata.com/) (5 GB, no egress fees)** *only when* you approach Supabase's 1 GB storage limit — and use **[ImageKit](https://imagekit.io)** (20 GB/mo) if you add more high-res employee photos.
6. **Use [Loadly](https://loadly.io) or [DistApp](https://distapp.app)** to share updated `:app` and `:tv` APKs with your team.
