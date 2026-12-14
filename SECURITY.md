# Security notes

- Your export is read from the zip you pick, on the phone. The temporary copy is deleted after import.
- Text goes into a SQLCipher database (AES-256, random 256-bit key). Photos/videos/voice notes are encrypted one by one
  with AES-256-GCM. Both keys exist only wrapped by a non-exportable Android Keystore key, so uninstalling makes leftovers unreadable.
- Videos and voice notes are decrypted to private cache only while playing; cleared on exit.
- Network: HTTPS only, system certificate authorities only. Used only for Instagram's embed/sign-in pages.
  WebViews have no file access and no JavaScript bridge; links to other sites open in your browser.
- Sign-in uses Instagram's own login page; Afterglow doesn't read or store credentials. Settings → Sign out clears cookies.
- Android backup and device transfer are disabled. No analytics, no logging of content.
