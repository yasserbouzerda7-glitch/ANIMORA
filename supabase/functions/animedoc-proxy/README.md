# AnimeDoc Supabase Edge Function (`animedoc-proxy`)

## Security Requirements
- **Rotate/Revoke Exposed Keys:** If any `ANIMEDOC_API_KEY` was previously pasted in chat or images, revoke it in the AnimeDoc dashboard and generate a fresh key before production deployment.
- **Server-Side Secret Only:** Never place `ANIMEDOC_API_KEY` in `.env`, `BuildConfig`, Kotlin code, XML resources, logs, or the Android APK.

## Deployment & Secret Configuration
1. Link your Supabase project (if not already linked):
   ```bash
   supabase login
   supabase link --project-ref <YOUR_PROJECT_REF>
   ```
2. Set the rotated `ANIMEDOC_API_KEY` as a Supabase Edge Function secret:
   ```bash
   supabase secrets set ANIMEDOC_API_KEY="your_new_rotated_animedoc_key"
   ```
3. Deploy the proxy function:
   ```bash
   supabase functions deploy animedoc-proxy --no-verify-jwt
   ```
   *(The function validates the caller's Supabase `apikey` / `Authorization` bearer token against `SUPABASE_ANON_KEY` while supporting both signed-in and guest callers.)*
4. Verify the backend status endpoint (uses **0** AnimeDoc daily quota):
   ```bash
   curl -X GET "https://<YOUR_PROJECT_REF>.supabase.co/functions/v1/animedoc-proxy?action=status" \
     -H "apikey: <YOUR_SUPABASE_ANON_KEY>"
   ```
   Expected JSON:
   ```json
   {
     "ok": true,
     "backendReachable": true,
     "keyConfigured": true,
     "endpoint": "status",
     "planDailyQuota": 20
   }
   ```
