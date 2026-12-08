# Keyboard sync bridge

Deploy blue/green on Oracle behind Caddy `keyboard.zayi.my.id`.
Two instances, health `/health`, atomic upstream switch,
instant rollback. Env: `AUTH_URL`, `SERVICE_SECRET` (same
service secret pattern as recipes bridge), `DATA_DIR`, `PORT`.

Blob is client-side encrypted (PBKDF2 + AES-GCM in app).
Server cannot read learned words. TLS via Caddy/tunnel.
Delete endpoint removes the server copy.
