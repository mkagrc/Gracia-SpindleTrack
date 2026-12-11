# Branch Ownership

Each role branch is branched from `develop` so it contains the whole working system, while all new role-specific changes are committed strictly inside that role's folders.

| Branch | Frontend folder (`frontend/src/`) | Backend package (`com.spindletrack.`) |
| --- | --- | --- |
| `feature/welcome-page` | `features/welcome` | `welcome` |
| `feature/customer` | `features/customer` | `customer` |
| `feature/staff` | `features/staff` | `staff` |
| `feature/owner` | `features/owner` | `owner` |
| `feature/admin` | `features/admin` | `admin` |
| `feature/payment-method` | `features/payment` | `payment` |

## Rules

1. **Role-only commits:** Role branches commit only inside their own folders (`frontend/src/features/<role>/` and `backend/src/(main|test)/java/com/spindletrack/<role>/`).
2. **Shared code via separate PR:** Shared code (`shared/`, `common/`, `config/`, `security/`, `App.jsx`, `index.css`) changes only through a small separate PR to `develop`, never bundled inside a role branch PR.
3. **Sync before starting work:** Always run `git merge develop` into your role branch before starting new work.
4. **Target `develop`, never `main`:** Always open pull requests into `develop`, never directly into `main`.
5. **Pre-PR diff check:** Verify your branch changes stay within your role folders before opening a PR:

```bash
git diff --name-only origin/develop...feature/<role>
```
