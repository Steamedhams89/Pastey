# Privacy

Pastey does not contain analytics, advertising, accounts, telemetry, or background services.

When you invoke **Create Pastey URL**, the selected or shared text is sent directly over HTTPS to `https://paste.rs/`. Like any web service, `paste.rs` also receives ordinary connection metadata such as the client IP address and Pastey's `Pastey-Android/1.0` User-Agent. The service returns a public URL, which Pastey writes to Android's clipboard. Pastey does not keep a local history or send the text anywhere else.

Android, your keyboard, or a clipboard-sync feature may retain, preview, or sync the copied public URL according to the device's own settings.

`paste.rs` is an independent third-party service with its own operation, retention, availability, and abuse policies. Treat every generated URL as public and do not upload secrets or sensitive personal information.

Pastey requests only `android.permission.INTERNET`.
