-- V4: instant access-token revocation.
-- Every access token carries the user's token_version (claim "ver"). Increasing it - on password change,
-- reset, disable, or a stolen refresh token - makes all of that user's existing access tokens invalid at once.
ALTER TABLE app_user ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;
