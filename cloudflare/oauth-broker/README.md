# AirCode OAuth broker (Cloudflare Workers)

This Worker is a narrowly scoped token-exchange relay for the official GitHub and Slack OAuth clients used by AirCode. It does not host CIMD metadata and it does not handle the browser callback; the Android app continues to receive `aircode://oauth/callback`.

## Deploy

1. Create a Cloudflare API token with **Account / Workers Scripts / Edit** and the minimum account access needed for this Worker.
2. Add these GitHub Actions repository secrets:
   - `CLOUDFLARE_API_TOKEN`
   - `CLOUDFLARE_ACCOUNT_ID`
3. In Cloudflare Workers & Pages, open the deployed Worker and add these **Worker Secrets** (not plain-text vars):
   - `GITHUB_CLIENT_ID`
   - `GITHUB_CLIENT_SECRET`
   - `SLACK_CLIENT_ID`
   - `SLACK_CLIENT_SECRET`
4. Push this directory to `main` or run **Deploy OAuth broker to Cloudflare Workers** manually.
5. Verify `https://aircode-oauth-broker.<your-subdomain>.workers.dev/health` returns `{"service":"aircode-oauth-broker","ok":true}`.
6. Set `AIRCODE_OAUTH_BROKER_URL` in AirCode's build Secrets to the Worker origin, e.g. `https://aircode-oauth-broker.<your-subdomain>.workers.dev` (no trailing slash).

## Request contract

AirCode's existing Pi fetch relay POSTs JSON containing `providerId`, `tokenEndpoint`, and `formBody`. The Worker accepts only exact GitHub and Slack token endpoint URLs, checks the submitted public client ID and grant type, validates the callback URI when present, strips any client-supplied secret, adds the matching server-side secret, and forwards the form to the fixed provider endpoint.

The Worker never returns or logs client secrets. Responses are marked `no-store`. Do not add client secrets to the Android project, GitHub source, Actions variables, or the APK.

## Important

- This broker does not register OAuth apps for you. GitHub and Slack client IDs/secrets must come from their respective developer app registrations.
- Keep provider redirect URI settings aligned with the URI actually used by AirCode. GitHub's support for the custom Android URI scheme must be confirmed before registering it; this Worker does not solve redirect-URI compatibility.
- The broker currently supports GitHub and Slack only. Add a provider only after confirming its official token endpoint and OAuth requirements.
