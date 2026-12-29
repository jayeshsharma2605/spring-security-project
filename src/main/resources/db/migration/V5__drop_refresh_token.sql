-- Logins, sessions and refresh tokens are handled by auth-server now (single sign-on).
-- This API only checks auth-server's access tokens, so its own refresh-token table is no longer used.
DROP TABLE IF EXISTS refresh_token;
