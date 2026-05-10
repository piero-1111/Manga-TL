# Server Component — FastAPI Backend

Python FastAPI backend. PostgreSQL via Supabase. JWT authentication.
Deployed on Railway with Docker.

## Structure
- `routers/auth.py` — register, login, email verification, token refresh
- `routers/license.py` — plan validation, device registration
- `routers/pages.py` — page counting and limit enforcement
- `routers/updates.py` — latest version endpoint
- `routers/webhooks.py` — LemonSqueezy payment webhooks
- `services/auth_service.py` — JWT creation and validation
- `services/email_service.py` — verification email sending
- `services/license_service.py` — plan and device management
- `models/user.py` — User model
- `models/device.py` — Device fingerprint model
- `models/page_usage.py` — daily page usage model
- `database.py` — Supabase connection

## Required Environment Variables
```
SUPABASE_URL          Supabase project URL
SUPABASE_KEY          Supabase service role key
JWT_SECRET            Secret key for signing JWT tokens
LEMONSQUEEZY_SECRET   Webhook signing secret from LemonSqueezy
EMAIL_HOST            SMTP host for sending verification emails
EMAIL_PORT            SMTP port
EMAIL_USER            SMTP username
EMAIL_PASSWORD        SMTP password
```

## Key Rules
- **Page counting always happens here, never in the app.** Never trust
  the page count sent by the client — always read it from the database.
- **Validate the JWT on every protected endpoint.** Use a shared
  dependency so this cannot be accidentally skipped.
- **Filter all queries by the authenticated user's ID.** Never expose
  one user's data to another.
- **Maximum 2 devices per account.** Enforce this on device registration
  and reject the request if the limit is already reached.
- **Maximum 1 active session simultaneously.** Invalidate the previous
  session token on new login.
- When a PRO plan is cancelled, benefits persist until end of paid period,
  then automatically downgrade to FREE.

## Plans and Limits
```
FREE          10 pages/day    counter resets 24 hours after first page of the day
PRO_MONTHLY   unlimited       $8/month via LemonSqueezy
PRO_LIFETIME  unlimited       $25–35 one-time via LemonSqueezy
```

## Building and Testing
```bash
# Install dependencies
pip install -r requirements.txt

# Run in development
uvicorn main:app --reload

# Run tests
pytest tests/

# Run a specific test
pytest tests/test_auth.py::test_login -xvs

# Run with Docker
docker build -t mangatl-server .
docker run -p 8000:8000 --env-file .env mangatl-server
```

## Troubleshooting Common Errors
- **Cannot connect to Supabase:** check that `SUPABASE_URL` and `SUPABASE_KEY`
  are set in `.env`. Never hardcode these values in the code.
- **JWT validation failing:** the `JWT_SECRET` in `.env` must match the one
  used to generate the token. Rotating this secret invalidates all active sessions.
- **LemonSqueezy webhook returning 400:** the `LEMONSQUEEZY_SECRET` does not
  match the one configured in the LemonSqueezy dashboard.
- **Email verification not sending:** check `EMAIL_HOST`, `EMAIL_PORT`,
  `EMAIL_USER`, and `EMAIL_PASSWORD` in `.env`.

## Review Checklist
- Page counting logic is only here, not in `app/`.
- JWT validated on every protected endpoint via shared dependency.
- All queries filtered by authenticated user ID.
- Device limit (2) enforced on registration.
- Session limit (1) enforced on login.
- No secrets or credentials in the code — environment variables only.
- Docstrings present on every function and class.
- New endpoints have corresponding tests.
