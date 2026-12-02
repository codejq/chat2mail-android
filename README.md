# Chat2Mail – forward WhatsApp messages to email (Android, open source)

Chat2Mail reads **WhatsApp** and **WhatsApp Business** notifications on your phone and emails the messages that match your rules, through **your own** email account (Gmail, Outlook, Yahoo, Zoho or any SMTP server).

> Chat2Mail is an independent open-source project. It is not affiliated with, endorsed or sponsored by WhatsApp LLC or Meta Platforms, Inc. "WhatsApp" is a trademark of WhatsApp LLC.

## Rules
Each rule can combine (all filled-in conditions must match; commas = any of these words):
- **Chat type** – any, personal chats, or groups
- **From contact** – name or number contains …
- **In group** – group name contains …
- **Message contains** – words/phrases …
- **Only messages with a link**
- **Send to** – one or more email addresses

Messages that match no rule can optionally go to your default address.

## How it works
- `ChatListener` (a `NotificationListenerService`) is called by Android when a notification arrives – no polling, no background service, battery friendly. Only `com.whatsapp` and `com.whatsapp.w4b` notifications are read; everything else is ignored.
- Messages are taken from the notification's `MessagingStyle` (group name, sender, text, time) and de-duplicated (chat apps re-post the same messages).
- Matching messages are queued and sent by WorkManager when online, with retries. SMTP passwords are encrypted with the Android Keystore.
- Limits: only what WhatsApp shows in notifications (muted chats or long media captions may be missing); media files are not forwarded.

## Build
`gradle :app:assembleDebug` (JDK 17, Android SDK 36). CI: `.github/workflows/android.yml` builds signed release AAB/APK; run manually with *screenshots* to capture store screenshots and a demo video on an emulator (the debug build also accepts `adb shell cmd notification post` for testing).

## Privacy
No servers, no ads, no analytics. See https://codejq.github.io/chat2mail-android/privacy.html

## License
MIT © Quantum Billing, LLC (published on Google Play by **quantum-billing.com**).
