# Air Code OAuth Client Metadata Document (CIMD)

This directory contains Air Code's publish-ready OAuth Client ID Metadata Document (`client.json`).

## Hosting via HTTPS (GitHub Pages)

1. Publish the contents of `public/oauth/` over HTTPS (for example via GitHub Pages at `https://levilyf.github.io/aircode/oauth/client.json`).
2. Confirm the hosted JSON returns `200 OK` with `Content-Type: application/json`.
3. Configure `AIRCODE_CIMD_BASE_URL` in your build Secrets panel (without a trailing slash):
   ```
   AIRCODE_CIMD_BASE_URL=https://levilyf.github.io/aircode/oauth
   ```

## Note on RFC 9207 (`iss` parameter)

Pi 1.12.0 automatically handles both CIMD modes:
- **Servers supporting RFC 9207 (`authorization_response_iss_parameter_supported: true`)**: uses `https://<base>/client.json` and callback URI `aircode://oauth/callback`.
- **Servers without RFC 9207**: uses server-specific `https://<base>/<callbackId>/client.json` and callback URI `aircode://oauth/callback/<callbackId>` to prevent mix-up attacks.

## Providers Requiring Pre-Registered OAuth Apps

CIMD only works with authorization servers that advertise `client_id_metadata_document_supported: true` and public client auth (`token_endpoint_auth_methods_supported` including `"none"`).

For providers that do **not** support DCR or CIMD (such as GitHub, Slack, and Google Drive):
- Register Air Code's own OAuth App once per provider with redirect URI `aircode://oauth/callback`.
- Add only the **public** client ID to the build Secrets panel:
  - `AIRCODE_GITHUB_OAUTH_CLIENT_ID`
  - `AIRCODE_SLACK_OAUTH_CLIENT_ID`
  - `AIRCODE_GOOGLE_OAUTH_CLIENT_ID`
- **Never** embed a private `client_secret` in the Android APK or commit it to Git. If a provider enforces a confidential `client_secret` on token exchange (e.g., GitHub OAuth Apps), deploy a minimal HTTPS token-exchange broker that holds the secret server-side and set `AIRCODE_OAUTH_BROKER_URL`.
