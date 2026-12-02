# Bebook

Bebook is an early social app MVP built with Angular 22, Angular Material, Java 21, Spring Boot, and PostgreSQL.

## MVP features

- Account registration, login, and logout using HttpOnly authentication cookies.
- Editable profile with a JPG/PNG avatar.
- Up to 20 recent-account friend suggestions, user search, and friend invitations (accept/decline).
- New friends automatically follow each other; either can independently stop or resume following from the profile. Following also works independently of friendship and does not grant access to friends-only posts.
- Persistent notifications for new accounts, friend requests, followed-user activity, and incoming messages; message notifications are removed when the recipient displays those messages.
- Installable PWA with opt-in Web Push alerts for incoming chat messages and activity from followed users.
- Voice messages in one-to-one and group chats, recorded in the browser up to two minutes and 5 MB.
- Replies to text, photo and voice messages show a short quote; anonymous senders and hidden scratch content remain private.
- Reply to a message by swiping it toward the center on touch screens, or by expanding it and
  choosing “Odpowiedz”. Scratch messages keep a separate reply button so scratching still works.
- Search each conversation's message history by text, or filter for photos. Scratch messages are excluded from search.
- Group albums show conversation photos in a paginated gallery, excluding scratch messages.
- Private events are separate from chats: organizers can choose a date, place and cover, invite
  accepted friends, and receive changeable attendance responses. Organizers and confirmed guests
  can publish text and photos; invitations appear in the in-app notification center. The friend
  picker supports searching by name or username and selecting all available friends.
- Scratch messages for text and images: recipients reveal the content by dragging on a shared
  scratch layer and the sender sees the reveal progress live. This is a playful UI layer, not
  encryption; the underlying media is still protected by normal conversation access checks.
- Anonymous group messages: identity is omitted from the public message and activity notifications,
  while the backend retains the sender internally for moderation and abuse handling.
- Group crowns: each group has a named crown and holder; every regular group message participates.
  The author of the message with the most distinct peer reactions holds the crown, with newer
  messages winning ties.
- Group settings approvals: nicknames, group name, group photo and crown title are proposed inside
  the open conversation. The author cannot vote; approval requires at least half of the other
  participants (rounded up), and updates everyone live.
- Group cards: a participant can propose one yellow card for another member per 24 hours after
  their previous approved card. The same group approval rules apply, and a card takes effect only
  after approval. A yellow card
  blocks messages in that group for five minutes; three yellows become a red and block for one
  hour, while every second red blocks for one day. Cards expire individually after 30 days.
- Optional, browser-generated notification sounds (off by default); notification chimes need no separate sound files or system notification permission.
- Role-protected administrator panel for browsing users and posts, removing accounts, and moderating posts.
- Manually selected availability (available, AFK, busy, invisible) and a 30-character status message.
- Session restoration without flashing the login screen. After login, a 30-day refresh session
  automatically renews the shorter-lived access cookie; logout revokes the refresh session.
- Friend-visible posts with image uploads, likes, and paginated comments that can also be liked.
- Persistent one-to-one and group chats with live WebSocket delivery between accepted friends; group messages show which participants have read them.

## Local development (Windows)

Requirements: Node.js/npm, JDK 21, Maven, and Docker Desktop.

1. Start PostgreSQL from the project root:

   ```powershell
   docker compose up -d db
   ```

   Compose defaults (`bebok` / `bebok_dev_only`) are for local development only.

2. Start the backend in a PowerShell window:

   ```powershell
   cd backend
   $env:DATABASE_URL = "jdbc:postgresql://localhost:5432/bebok"
   $env:DATABASE_USERNAME = "bebok"
   $env:DATABASE_PASSWORD = "bebok_dev_only"
   mvn spring-boot:run
   ```

3. Start the frontend in another PowerShell window:

   ```powershell
   cd frontend
   npm install
   npm start
   ```

4. Open <http://localhost:4200>. The Angular dev server proxies `/api` and `/ws` to the backend on port 8080.

The default `npm start` development server does not serve Angular's generated service worker. To test PWA installation and Web Push locally, build and run the production SSR server instead. Stop any server already using port 4200, then run these commands from `frontend`:

```powershell
npm run build
$env:PORT = "4200"
$env:BACKEND_ORIGIN = "http://localhost:8080"
$env:NG_ALLOWED_HOSTS = "localhost,127.0.0.1"
npm run serve:ssr:frontend
```

The production server serves the generated worker files and proxies `/api` and `/ws` to the backend configured by `BACKEND_ORIGIN`. Localhost is treated as a secure context by browsers. Production deployments must use HTTPS. On iPhone, install Bebook to the Home Screen before enabling Web Push.

The production PWA rechecks Angular Service Worker updates at startup, whenever the page becomes
visible, and every 15 minutes. A ready update is activated and the page reloads automatically, so
users do not need to clear cookies or reinstall the PWA. HTML, manifest and service-worker control
files are served with `no-cache`; fingerprinted JS/CSS assets retain long-lived caching.

The frontend version is sourced from `frontend/package.json` and published as the non-cached
`/app-version.json` during every build. The PWA stores the last version in local storage and forces
an activation/reload when the server version changes. Before a release, run `npm run release:patch`
from `frontend` to advance the patch version in both `package.json` and the lockfile.

## Administration

When the backend starts, it promotes the existing `munio` account to administrator if no administrator has been assigned yet. If that account has not been created, register `munio` first and restart the backend; then sign in again to load the administrator role. Admin-only API endpoints enforce the role on the server. Account removal also removes that user's posts, profile photo, friendships, notifications, and chat data; an administrator cannot delete their own account or another administrator. Administrators can reset non-admin users' passwords after confirming their own password; this revokes their refresh sessions, while previously issued access cookies remain valid until they expire. Existing passwords cannot be viewed.

## Configuration

The backend reads `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `JWT_SECRET`, `JWT_EXPIRATION_MS`, `COOKIE_SECURE`, `FRONTEND_ORIGINS`, and `UPLOAD_DIR` from the environment. `FRONTEND_ORIGINS` is a comma-separated list of exact browser origins; the legacy `FRONTEND_ORIGIN` remains supported for a single origin. The frontend production SSR server optionally reads `BACKEND_ORIGIN` to proxy API and WebSocket traffic. The configured JWT secret is a development-only fallback; set a unique, long secret and `COOKIE_SECURE=true` when deploying over HTTPS. Do not expose the development database credentials or JWT key in a public deployment.

Refresh sessions expire 30 days after login, are stored as hashes in the database, and are
revoked on logout or password changes. Their HttpOnly, SameSite=Strict cookie uses `COOKIE_SECURE`
like the access cookie. Existing sessions receive a refresh cookie on their next login.
Already-issued access cookies remain valid until their configured expiry (24 hours by default).

### Testing through a VS Code Dev Tunnel

For phone and local testing, include both `http://localhost:4200` and the current public HTTPS frontend tunnel in `FRONTEND_ORIGINS`. The current temporary tunnel is `https://06n6l3tj-4200.eun1.devtunnels.ms`; when its hostname changes, update that list, `PUSH_VAPID_SUBJECT`, and `security.allowedHosts` in `frontend/angular.json` (or the runtime `NG_ALLOWED_HOSTS` override), then rebuild and restart both servers. The frontend SSR server should continue proxying to the local backend with `BACKEND_ORIGIN=http://localhost:8080`. `NG_TRUST_PROXY_HEADERS` allows only the headers supplied by the Dev Tunnel proxy; keep this list explicit rather than trusting every forwarded header.

The frontend retries transient failures once for safe API reads and the CSRF/session checks. A request rejected with HTTP 401 is retried once after refreshing the session; other write failures are not retried automatically.

```powershell
# Backend process
$env:FRONTEND_ORIGINS = "http://localhost:4200,https://06n6l3tj-4200.eun1.devtunnels.ms"
$env:PUSH_VAPID_SUBJECT = "https://06n6l3tj-4200.eun1.devtunnels.ms"

# Frontend SSR process
$env:BACKEND_ORIGIN = "http://localhost:8080"
$env:NG_ALLOWED_HOSTS = "localhost,127.0.0.1,[::1],06n6l3tj-4200.eun1.devtunnels.ms"
$env:NG_TRUST_PROXY_HEADERS = "x-forwarded-for,x-forwarded-host,x-forwarded-port,x-forwarded-proto,x-forwarded-scheme"
```

Web Push requires a VAPID key pair. Generate it once with `npx --yes web-push generate-vapid-keys`, then set the values in the same PowerShell window used to start the backend:

```powershell
$env:PUSH_VAPID_PUBLIC_KEY = "<public key>"
$env:PUSH_VAPID_PRIVATE_KEY = "<private key>"
$env:PUSH_VAPID_SUBJECT = "https://06n6l3tj-4200.eun1.devtunnels.ms"
```

Use the current tunnel's HTTPS origin for Dev Tunnel phone tests, and set `FRONTEND_ORIGIN` to the same origin as documented above. For other environments, replace it with a publicly valid `mailto:` address or HTTPS URL; local addresses such as `admin@localhost` are rejected when VAPID keys are configured. Keep the private key secret and stable across restarts; do not commit it. The public key is served to authenticated clients by the backend. Without both keys configured, the PWA still works, but its push controls explain that server-side setup is required. Push alerts contain the sender's display name and a preview of the message (up to 150 characters), which may be visible on a locked screen; alerts are skipped while the recipient is viewing that conversation in a visible session.

Uploaded profile photos are written to `backend/uploads` by default. This is local development storage, not a production object-storage solution. Flyway applies versioned fixes to existing schemas, baselining older databases at version 0; Hibernate still creates and updates other schema objects for the MVP.

## Production deployment on Oracle Cloud Free

The production stack targets an Oracle Cloud ARM64 Ubuntu VM and keeps the app on one HTTPS origin:

- Caddy terminates HTTPS and forwards requests, including WebSocket upgrades, to Angular SSR.
- Angular SSR proxies `/api` and `/ws` to Spring Boot over the private Docker network.
- PostgreSQL is not published to the VM's public ports. The database and uploaded files use persistent Docker volumes.
- GitHub Actions runs frontend and backend checks on pull requests and deploys `main` over SSH after both jobs pass. The VM builds the ARM64 Docker images locally; no container registry credentials are needed.

### 1. Prepare the Oracle VM

Create an Always Free `VM.Standard.A1.Flex` instance with an Ubuntu 24.04 ARM64 image, assign a reserved public IPv4 address, and point a DNS A record (for example, `bebook.example.org`) to it. Always Free capacity is not guaranteed and does not include an availability SLA.

Install Docker Engine and the Docker Compose plugin using Docker's official Ubuntu instructions. Add the account used for deployment to the `docker` group, then reconnect and verify `docker compose version` works without `sudo`. In the VCN security list or network security group, allow inbound TCP 80 and 443 from the internet; restrict SSH (TCP 22) to trusted IP addresses. Do not open PostgreSQL port 5432.

Create a dedicated deploy account (or use the Ubuntu account) with Docker access and prepare the deployment directory:

```bash
sudo install -d -o "$USER" -g "$USER" /opt/bebok/releases
```

### 2. Configure production secrets on the VM

From the project directory on your computer, copy the example to the VM (replace the SSH user and host):

```bash
scp .env.production.example <OCI_USER>@<OCI_HOST>:/tmp/bebok.env.production.example
ssh <OCI_USER>@<OCI_HOST> "install -m 600 /tmp/bebok.env.production.example /opt/bebok/.env.production && rm /tmp/bebok.env.production.example"
```

Edit `/opt/bebok/.env.production` on the VM and replace the sample domain and credentials. This file must stay on the VM and must not be committed.

Generate a unique database password and JWT secret (for example, `openssl rand -base64 48`). `PUBLIC_DOMAIN` must match the DNS record and `ACME_EMAIL` must be a working email address so Caddy can issue and renew the HTTPS certificate. For Web Push, generate a VAPID key pair with `npx --yes web-push generate-vapid-keys` on a trusted machine and copy both keys into this VM-only file; keep the private key stable and secret. Set `PUSH_VAPID_SUBJECT` to the production HTTPS origin. Leaving the VAPID keys empty disables server-side push while the rest of the app remains available.

### 3. Configure GitHub Actions

This workspace is not currently connected to a Git repository, so first initialize or connect it to the GitHub repository and push the `main` branch. Then create a GitHub Environment named `production` and add these Environment secrets:

| Secret                | Value                                                             |
| --------------------- | ----------------------------------------------------------------- |
| `OCI_HOST`            | Reserved public IP address or SSH hostname of the VM              |
| `OCI_USER`            | VM account that can run Docker and write to `/opt/bebok`          |
| `OCI_SSH_PRIVATE_KEY` | Private SSH key whose public key is installed for that VM account |
| `OCI_KNOWN_HOSTS`     | Verified SSH host-key line for the VM                             |

Generate a dedicated deploy key pair (for example, with `ssh-keygen -t ed25519`), install its public key for the VM account, and save the private key as `OCI_SSH_PRIVATE_KEY`. Obtain the `known_hosts` line with `ssh-keyscan -H <OCI_HOST>`, but verify the VM's SSH host-key fingerprint out of band before saving it as `OCI_KNOWN_HOSTS`. The deployment workflow does not run on pull requests and receives no SSH secrets there.

Once `/opt/bebok/.env.production` is configured, merging or pushing to `main` runs tests, uploads a source release, builds the containers on the Oracle VM, and waits for the backend and frontend health checks. The workflow retains release source directories under `/opt/bebok/releases` for manual recovery. Confirm HTTPS at `https://<PUBLIC_DOMAIN>` after the first deployment; certificate issuance requires correct DNS and reachable ports 80/443.

To redeploy a retained release manually, run `docker compose --parallel 1 --env-file /opt/bebok/.env.production -p bebok -f compose.production.yaml up -d --build --remove-orphans --wait` from that release's directory.

### Operations and persistence

The production Compose file is `compose.production.yaml`; it deliberately does not publish the database or backend ports. Persistent data lives in the `bebok_postgres_data` and `bebok_uploads_data` Docker volumes. Back up PostgreSQL and uploaded files off the VM regularly; a Docker volume is not a backup. Flyway applies versioned migrations on startup, while other schema changes still use Hibernate `ddl-auto=update`; migrate those schema objects to managed migrations before relying on production data.
