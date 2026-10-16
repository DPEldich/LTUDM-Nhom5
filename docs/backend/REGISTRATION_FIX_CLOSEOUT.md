# Registration feedback fix — 2026-10-09

User screenshot: accented username Nhàn rejected with generic registration error. Server contract accepts ASCII usernames 3–32 characters, full names accept Vietnamese; password must be 8–128 characters. Screenshot password is cleared after request, so its original validity cannot be inferred.

Root cause of poor feedback: ClientSessionCoordinator.register dropped ErrorPayload.details when creating ProtocolSyntaxException, and ClientErrorMapper ignored field diagnostics. Fixed client to preserve details and display ERROR messages for VALIDATION_FAILED; login credential errors remain generic. Registration prompts in login/auth modal now state username/password rules. Server validation/DB/crypto unchanged; no account created on behalf of user, no password accessed.

Verification: targeted reactor command for ClientRegistrationErrorTest, ClientRemoteAdapterIntegrationTest and ClientJavaFxSmokeTest exited0. 32 tests PASS (2 mapper,25 encrypted TCP/PostgreSQL adapter,5 FX smoke), zero failures/errors/skips. New actual TCP test confirms accented username + short password both produce field messages while accented full name remains valid; existing successful registration/login cases pass. Log REGISTRATION_FIX_TEST.log ignored. No new full-reactor count claimed.

User action: restart client, choose an ASCII username such as nhan2003, keep full name Nhàn, choose a password of 8–128 characters. Existing running client retains old code until restarted; server restart unnecessary for this client-only fix.
