# Web Component — Next.js Website

Public marketing website. Deployed on Vercel automatically on push to main.
No backend logic lives here — this is a static informational site.

## Pages
- `index.js` — landing page with hero, features, comparison, and CTA.
- `download.js` — direct .exe download from Cloudflare R2 via own domain.
- `pricing.js` — plan comparison table. Upgrade button links to LemonSqueezy.
- `faq.js` — installation, models, API keys, payments, limits.
- `support.js` — support email and bug report form.

## Components
- `Navbar.js` — top navigation bar
- `Footer.js` — footer with links
- `PricingCard.js` — individual plan card for the pricing page
- `DownloadButton.js` — download button that points to Cloudflare R2

## Key Rules
- **No login, registration, or user dashboard.** That lives in the desktop app.
- **No payment processing.** All payment links redirect to LemonSqueezy.
- **The .exe download URL always points to Cloudflare R2 via the own domain.**
  Never link directly to GitHub releases or any external technical URL.
- The user never sees GitHub, Railway, Supabase, or any infrastructure page.
- `DownloadButton` must always read the download URL from a central config
  constant — never hardcode it inline in a page.

## Download URL
The .exe is distributed from Cloudflare R2 via the project's own domain.
Store the base URL in a single config constant and reference it everywhere:

```javascript
// config/constants.js
export const DOWNLOAD_URL = "https://download.mangatl.com/MangaTL-latest.exe";
```

## Pricing Plans (for display only — no payment logic here)
```
Free          10 pages/day    no credit card required
Pro Monthly   $8/month        upgrade button → LemonSqueezy
Pro Lifetime  $25–35          upgrade button → LemonSqueezy
```

## Building and Testing
```bash
# Install dependencies
npm install

# Run in development
npm run dev

# Production build
npm run build

# Check for lint errors
npm run lint
```

## Troubleshooting Common Errors
- **`npm run build` fails with module not found:** run `npm install` first.
- **Download button points to wrong URL:** check `config/constants.js` —
  the URL must point to Cloudflare R2, not GitHub.
- **Vercel deploy fails:** check the build log in the Vercel dashboard.
  Most failures are caused by lint errors — run `npm run lint` locally first.

## Review Checklist
- No login or registration UI anywhere.
- No payment processing code — only redirect links to LemonSqueezy.
- Download URL comes from the central config constant, not hardcoded inline.
- Download URL points to Cloudflare R2 via own domain, not GitHub.
- `npm run build` passes without errors.
- `npm run lint` passes without errors.
