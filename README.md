# Afterglow

A private, read-only Android viewer for your Instagram "Download your information" export (HTML format).
Pick the zip once; Afterglow reads it on the phone and stores it encrypted. Nothing is uploaded.

**What you get**
- **Messages** – every chat and message request, in order, with photos, voice notes, shared links, reactions, search in chat.
- **Saved** – saved posts and reels as a Home feed and a grid, plus your collections.
- **Reels** – swipe through saved and watched reels.
- **Music** – saved audio, with one-tap search on YouTube Music / Spotify.
- **Stories** – your own stories (photos, HEIC and video) in a full-screen viewer.
- **Activity** – posts and videos you viewed, stories viewed, comments, profile searches, following and other lists.
- **Search** across chats, captions, hashtags, accounts and music.

**How posts appear.** The export only holds a link, caption and owner for each saved post. Afterglow shows the
picture or video through Instagram's official public embed page, loaded live and never saved. Optionally you can
sign in on Instagram's own page (Settings → Sign in) so embeds load for that account; the app never sees your password.

**Security.** SQLCipher (AES-256) database and AES-256-GCM media vault, keys wrapped by Android Keystore; no backups;
HTTPS only with system CAs; optional app lock and screenshot blocking. Not affiliated with Instagram or Meta.

**Build.** GitHub Actions builds and signs `app-release.apk` on every push to `main` and publishes it as a release.
The signing key is stored encrypted (`signing/release.jks.enc`) and needs the `SIGNING_PASSWORD` secret.
Parser tests: `./gradlew :core:test`.
