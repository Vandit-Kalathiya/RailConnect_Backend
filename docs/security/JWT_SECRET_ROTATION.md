# JWT Secret Rotation Runbook

Applies to `api-gateway`, `user-service`, and `notification-service` — the three services that
consume the HS512 signing key.

## Why this exists

A production-looking JWT signing secret was previously committed to `.env.example` and to
several test resources. It was published in a public repository across four commits, so it must
be treated as **compromised**. Replacing it in the working tree does not un-expose it: anyone who
cloned, forked, or scraped the repo may already hold it.

**Rotating the key is therefore mandatory and is the only step that actually restores security.**
Rewriting git history is optional secondary hygiene and does not undo the disclosure.

## How the mechanism works

All three services read the same three variables:

| Variable | Purpose |
| :--- | :--- |
| `JWT_SIGNING_SECRET` | The key used to sign new tokens. Required. |
| `JWT_PREVIOUS_SECRET` | Retired key, still accepted for validation during a grace period. |
| `JWT_SECRET_VERSION` | Claim stamped into new tokens; bump on every rotation. |

Validation tries **every** accepted key (`JwtUtils.extractAllClaims`,
`JwtTokenProvider.extractClaims`), so tokens signed with the previous key keep working until they
expire. Without this, every rotation would instantly log out all active users.

Keys must decode to **at least 64 bytes** for HS512. A base64 value that decodes to fewer bytes
falls back to the UTF-8 bytes of the string itself, then to padding — so a short key still
"works", but with less entropy than intended. Always generate 64 random bytes.

## Procedure

1. **Generate a new key** (never reuse a value from any file in this repo):

   ```bash
   # Linux / macOS
   openssl rand -base64 64
   ```

   ```powershell
   # PowerShell
   $b = New-Object byte[] 64
   [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
   [Convert]::ToBase64String($b)
   ```

2. **Move the current key to previous, install the new key, and bump the version:**

   ```
   JWT_PREVIOUS_SECRET=<the key that was JWT_SIGNING_SECRET>
   JWT_SIGNING_SECRET=<the newly generated key>
   JWT_SECRET_VERSION=v2      # or v3, v4, ... on each rotation
   ```

3. **Restart all three services together.** They must agree, or tokens issued by one will be
   rejected by another mid-rotation.

4. **Wait out the longest token TTL**, then clear the grace key:

   ```
   JWT_PREVIOUS_SECRET=
   ```

   After this, tokens signed with the retired key are rejected. Leaving it set indefinitely keeps
   a compromised key alive.

5. **Invalidate existing sessions if the old key was ever exposed** (as it was here). Changing
   `JWT_SECRET_VERSION` alone does not revoke already-issued tokens while the old key is still
   accepted — clear `refresh_tokens` in `railconnect_users`, or rotate again once all clients
   have re-authenticated.

## Verification

Rotation is covered by tests that fail if the grace period breaks:

- `api-gateway` — `JwtRotationGracePeriodTest` (5 tests): gateway accepts tokens signed with the
  retired key during grace, accepts the new key, rejects unknown keys, rejects the retired key
  once grace ends, and preserves identity claims throughout.
- `user-service` — `JwtRotationGracePeriodTest` (4 tests): the same guarantees for the token
  issuer.

Run them with:

```powershell
mvn -f api-gateway/pom.xml test -Dtest=JwtRotationGracePeriodTest
mvn -f user-service/pom.xml test -Dtest=JwtRotationGracePeriodTest
```

## Local development

`backend/.env` is gitignored and holds a separate local-only key. Rotating it invalidates any
locally issued tokens; sign in again. A backup of the pre-rotation file is kept at
`.env.bak-rotation` (also gitignored) — delete it once you no longer need the old value.
