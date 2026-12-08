# Shop Registration Lifecycle

This document describes the shop-registration flow after the registration fixes.
It supersedes older notes about the single-page form and the immediate owner role.

## Roles and approval

- A user who submits a shop application stays `CUSTOMER` while the application is
  `PENDING`, `CHANGES_REQUESTED`, or `REJECTED`. The application link is stored on the
  user as `pendingShopId`.
- Approval is the only step that converts the user to `OWNER`, sets `shopId`, clears
  `pendingShopId`, and updates the Firebase custom claims.
- Platform administrators review applications at `/admin/shops`. All registration
  rules are enforced by the backend; the frontend only mirrors them.

## Statuses

| Status | Meaning | Who acts next |
| --- | --- | --- |
| `PENDING` | Submitted, waiting for platform review | Platform admin |
| `CHANGES_REQUESTED` | Admin asked for edits; the applicant can edit fields and documents, then resubmit | Applicant |
| `ACTIVE` | Approved and operational | Owner |
| `REJECTED` | Final decision for this application | Applicant (resubmit, or start a new application) |
| `DEACTIVATED` | Approved shop turned off by an admin; shown to the owner as "Suspended" | Platform admin |
| `WITHDRAWN` | Applicant withdrew before a decision; the record is archived | Applicant |

`DRAFT` exists only in the browser (local draft saved in `localStorage`); it is never
stored on the server.

## Transitions

```text
                 submit (Valid ID + Business Permit + terms)
  (none) ───────────────────────────────────────────────▶ PENDING
                                                             │
             request changes (reason) ◀──────────────────────┤
                     │                                       │ approve
                     ▼                                       ▼
             CHANGES_REQUESTED ── resubmit ──▶ PENDING     ACTIVE ── deactivate ──▶ DEACTIVATED
                     │                                       ▲                          │
                     │ withdraw                              └────── reactivate ────────┘
                     ▼
                WITHDRAWN  (archived)

  PENDING / CHANGES_REQUESTED ── withdraw ──▶ WITHDRAWN
  PENDING / CHANGES_REQUESTED ── reject (reason) ──▶ REJECTED
  REJECTED ── start-new ──▶ old record archived, account freed for a new application
  REJECTED / CHANGES_REQUESTED ── resubmit ──▶ PENDING (legacy-compatible path)
```

Every transition writes a `shopReviewHistory` row (`SUBMITTED`, `RESUBMITTED`,
`CHANGES_REQUESTED`, `APPROVED`, `REJECTED`, `DEACTIVATED`, `REACTIVATED`,
`WITHDRAWN`, `DOCUMENT_REPLACED`, `REAPPLIED`). Applicants read their history from
`GET /api/shops/mine/registration/history`; admins read it from
`GET /api/admin/shops/{id}/history`.

## Document types

| Type | Label | Requirement |
| --- | --- | --- |
| `VALID_ID` | Valid government ID | Required |
| `BUSINESS_PERMIT` | Business permit / Mayor's permit | Required |
| `DTI_SEC` | DTI or SEC registration | Optional |
| `BIR_2303` | BIR Certificate of Registration 2303 | Optional |
| `SHOP_PHOTO_OR_ADDRESS` | Shop photo or proof of address | Optional |
| `OTHER` | Unlabeled (legacy rows only) | Readable, never accepted for new files |

Limits: at most five files per application, 5 MB per file, JPG/PNG/PDF only, and
magic-byte validation. Files are private: they are streamed through authenticated API
endpoints and never given public URLs. Approval is blocked with a 409 unless both
required types are on file. During `CHANGES_REQUESTED`/`REJECTED` an applicant can
replace a single document in place (the old file is deleted) or remove it.

## Terms

Submission requires `acceptedTerms: true` and stores `termsAcceptedAt` plus
`termsVersion` (currently `2026-12-08`) on the shop. Legacy shops without consent are
labelled "Not recorded (legacy application)" in the admin view.

## Duplicate prevention

A normalized key (`lowercase`, punctuation collapsed) of shop name plus address is
stored as `registrationKey`. An exact match against a live application returns 409.
The same name at a different address is allowed but flagged `possibleDuplicate` for the
platform admin.

## Public visibility

A shop is publicly listed (directory, nearby map, Welcome page, detail endpoint) only
when it is `ACTIVE` **and** has at least one active service. The shared helper
`PublicShopDirectoryService.shopIdsWithActiveServices` applies this rule to both search
and nearby results; the detail endpoint returns 404 otherwise. The owner dashboard shows
a banner plus an onboarding checklist while the shop is approved but incomplete.

## Notifications

Registration events enqueue templated rows in the existing `notificationOutbox`
(`template = SHOP_REGISTRATION`) and write in-app rows to the `notifications`
collection. The bell in the top bar lists `/api/me/notifications` and marks rows read at
`POST /api/me/notifications/{id}/read`. Notification failures never roll back the
status change; failures are logged and retried by the outbox dispatcher.

## Migration for existing data

Run the admin-only, idempotent backfill dry-run first:

```bash
# dry run (default) - prints a summary, writes nothing
POST /api/admin/registration-migration?dryRun=true

# apply
POST /api/admin/registration-migration?dryRun=false
```

The backfill only fills missing fields:

- `registrationKey` for shops without one (name + address).
- `documentCount` for shops without one (count of `shopDocuments` rows).

It never deletes records, never changes roles, and never changes statuses. Decisions for
legacy data:

- `ACTIVE` / `DEACTIVATED` shops and their owners are untouched.
- `PENDING` shops whose user is already `OWNER` stay `OWNER`; owners can still read
  their registration status and wait for approval, while shop operations stay blocked
  until the shop is `ACTIVE`.
- `REJECTED` shops stay `REJECTED`. The applicant can resubmit, or archive the old
  application and start a new one; the old shop and history are retained.
- Legacy `OTHER` documents remain readable as "Unlabeled"; a resubmission must include
  the labeled required types.
- Shops without coordinates stay allowed but are flagged in the onboarding checklist.

The report lists shops scanned, keys and counts backfilled, pending shops with an owner,
rejected shops, unlabeled documents, shops missing coordinates, and unknown statuses.

## Accepted limitations

- No phone OTP verification.
- No malware scanning of uploaded files.
- No server-side drafts (browser `localStorage` only).
- Email delivery depends on Brevo configuration; failed sends are retried by the outbox.
