# SpindleTrack

SpindleTrack is a multi-shop laundry management system for walk-in laundry businesses. Staff record orders and move them through the wash-dry-fold-claim pipeline, customers track and pay their orders, and owners manage their catalog, staff, and reports from one web application.

## Stack

- **Frontend:** React 19 with Vite 7, React Router, Axios, Tailwind CSS, Leaflet, Recharts, and the Firebase Web SDK. Firebase Analytics is not used.
- **Backend:** Java 21, Spring Boot 3.5.6, Spring Security (stateless bearer authentication), Spring Validation, and the Firebase Admin Java SDK 9.12.0.
- **Database:** Cloud Firestore through the Spring Boot Firebase Admin SDK is the only database. There is no relational database and no migration tool.
- **Authentication:** Firebase Authentication (Google and email/password). Sign-in is completed at `POST /api/auth/session`, and the backend requires a verified email before it creates a session.
- **Presence:** Firebase Realtime Database stores online/offline presence only. Order data is never stored there.
- **Payments:** PayPal Orders v2 Sandbox (`PHP` currency, `CAPTURE` intent).
- **File storage:** Verification documents are stored in a private folder on the server disk (`FILE_STORAGE_PATH`), outside the repository, and served only through authenticated download endpoints.

## Features by role

**Customer**

- Sign in with Google or email/password after verifying the email.
- Browse active shops and open a shop page.
- View own orders with stage history and the invoice after payment.
- Start and complete PayPal Sandbox payment from My orders.
- Look up any order on the public tracker.
- Register a shop; new registrations start as `PENDING`.
- View and edit the profile, change the password, and use the forgot-password flow.
- Accept a staff invitation from a shop.

**Staff**

- Create walk-in or customer-linked orders using the shop's active services and add-ons, with the price computed by the server.
- Advance an order through the laundry stages and change the price while the order is not locked by a pending payment.
- Record cash payments, create or share the PayPal payment link, confirm an approved PayPal payment, and cancel a pending link.
- View the order list and order detail for the shop, the pickup queue, and unclaimed orders.

**Owner**

- Maintain the shop profile, profile image, services, and add-ons.
- Invite, deactivate, and remove staff, and view staff presence.
- View shop orders read-only, the pickup queue, unclaimed orders, and reports (daily and monthly income with timezone support).
- Manage registration documents and resubmit when a registration is rejected.

**Platform admin**

- Review shop registrations and approve, reject, activate, or deactivate shops.
- Manage user roles.
- Use the operations recovery endpoints.

**Public visitor (no account)**

- Browse the public shop directory and shop pages.
- Track an order with the order code and mobile number.
- Pay the remaining balance of an order through the public PayPal page.

## Order lifecycle

Orders move in one direction through:

`RECEIVED -> WASHING -> DRYING -> FOLDING -> READY -> CLAIMED`

- Each stage change writes an entry to the order stage history.
- An order can only move to the next stage; claimed orders cannot advance.
- `CLAIMED` is blocked until the order is fully paid (cash or captured PayPal payment).
- A pending PayPal payment locks the order price until it is paid or cancelled.
- All order operations are restricted to the staff member's own shop.

## Repository layout

```
backend/    Spring Boot API (Firebase Admin SDK, Firestore, PayPal)
frontend/   React + Vite application
docs/       Project documents (SRS, diagrams, reports)
firestore.rules, firestore.indexes.json, database.rules.json
```

## Environment variables (names only)

Never commit `.env` files, the Firebase service-account JSON, or any secret value. Copy `backend/.env.example` and `frontend/.env.example` and fill in values locally.

Backend (`backend/.env`):

```
SERVER_PORT
FIREBASE_SERVICE_ACCOUNT_PATH
FIREBASE_DATABASE_URL
ADMIN_EMAIL
FRONTEND_BASE_URL
CORS_ALLOWED_ORIGINS
FILE_STORAGE_PATH
PAYPAL_CLIENT_ID
PAYPAL_CLIENT_SECRET
PAYPAL_BASE_URL
PAYPAL_RETURN_URL
PAYPAL_CANCEL_URL
TRUSTED_PROXY_CIDRS
BREVO_API_KEY
BREVO_SENDER_EMAIL
BREVO_SENDER_NAME
NOTIFICATION_POLL_MS
UNCLAIMED_SCAN_CRON
NEARBY_RADIUS_KM
NOMINATIM_USER_AGENT
```

Frontend (`frontend/.env`):

```
VITE_API_BASE_URL
VITE_FIREBASE_API_KEY
VITE_FIREBASE_AUTH_DOMAIN
VITE_FIREBASE_PROJECT_ID
VITE_FIREBASE_APP_ID
VITE_FIREBASE_DATABASE_URL
```

`FIREBASE_SERVICE_ACCOUNT_PATH` points to the service-account JSON file on disk; the JSON contents never belong in `.env`. `FILE_STORAGE_PATH` must be an absolute private folder outside the repository. `ADMIN_EMAIL` is promoted to `PLATFORM_ADMIN` on its first successful session.

## Local run

Backend (PowerShell):

```powershell
Set-Location backend
.\mvnw.cmd spring-boot:run
```

The API listens at `http://localhost:8080`; the health endpoint is `http://localhost:8080/api/health`.

Frontend (second terminal, PowerShell):

```powershell
Set-Location frontend
npm.cmd run dev
```

The app is served at `http://localhost:5173`. `npm.cmd` is used because PowerShell may block the `npm.ps1` shim under the local execution policy.

## Tests

Backend:

```powershell
Set-Location backend
.\mvnw.cmd test
```

Frontend:

```powershell
Set-Location frontend
npm.cmd test
```

Production build of the frontend:

```powershell
Set-Location frontend
npm.cmd run build
```

## Branching strategy

- `main` holds stable, releasable code only. No direct commits.
- `develop` is the integration branch. Feature and fix pull requests merge into `develop`.
- Every feature or fix uses its own branch created from `develop`, named `feature/<name>` or `fix/<name>`.
- A pull request is opened from the branch into `develop` and reviewed before merging.
- `main` receives code only through a release pull request from `develop`.

## Branch ownership

Each role branch contains the whole working system from `develop`, while new work for that role is committed only inside its own folders (see [docs/branches.md](docs/branches.md) for full details):

| Branch | Frontend folder | Backend package |
| --- | --- | --- |
| `feature/welcome-page` | `frontend/src/features/welcome` | `com.spindletrack.welcome` |
| `feature/customer` | `frontend/src/features/customer` | `com.spindletrack.customer` |
| `feature/staff` | `frontend/src/features/staff` | `com.spindletrack.staff` |
| `feature/owner` | `frontend/src/features/owner` | `com.spindletrack.owner` |
| `feature/admin` | `frontend/src/features/admin` | `com.spindletrack.admin` |
| `feature/payment-method` | `frontend/src/features/payment` | `com.spindletrack.payment` |

Rules:
- Role branches commit only inside their own frontend feature folder and backend role package (plus `docs/` when documenting that role).
- Shared code (`frontend/src/shared/`, `frontend/src/app/App.jsx`, `frontend/src/shared/styles/index.css`, `com.spindletrack.common`, `com.spindletrack.config`, `com.spindletrack.security`) changes only through a small separate PR to `develop`.
- Always run `git merge develop` into your role branch before starting new work.
- Open pull requests into `develop`, never directly into `main`.
- Check changed files before opening a PR: `git diff --name-only origin/develop...feature/<role>`.

## Manual checks

After both applications start:

1. Sign in with Google and confirm the expected role. Sign in with the `ADMIN_EMAIL` account and confirm `PLATFORM_ADMIN`. Confirm an unverified email/password account is rejected.
2. As a customer, register a shop with 1-5 JPG, PNG, or PDF documents and confirm it becomes `PENDING`.
3. As the owner of an active shop, create an order, advance it through every stage, and confirm `CLAIMED` is blocked until the order is paid.
4. Pay with PayPal Sandbox from My orders and confirm the order becomes `PAID`.
5. Track an order publicly with the order code and mobile number.
