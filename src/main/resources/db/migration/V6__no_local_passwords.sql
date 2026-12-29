-- Single sign-on: people sign in at auth-server only. This API keeps no password hashes any more.
UPDATE app_user SET password = '{sso}';
