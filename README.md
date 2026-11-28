# FlowNode v1.0.0 — Unified Non-Root n8n + Tasker + MacroDroid for Mobile

A 100% non-root Android visual workflow automation engine combining the deduplicated libraries of **n8n**, **Tasker**, and **MacroDroid** in a touch-first Kotlin + Jetpack Compose app.

## Key Capabilities
- **110 Unique Non-Root Nodes** across 7 categories (Triggers, Logic & Constraints, Data/Files/Crypto, Messaging & AI Responder, Device Control, UI & Accessibility, Web & n8n Integrations) — zero duplicates, zero `su`/ADB/UID 2000 required.
- **WhatsApp & Chat AI Auto-Responder**: Real `NotificationListenerService` + `RemoteInput` direct-reply bridge paired with Gemini / OpenAI HTTP nodes.
- **Message-to-Access-Mobile**: `SMS_RECEIVED` broadcast trigger wired to Find My Phone alarm, Torch, Battery/GPS reply, Volume/DND, Lock Screen, and App Launch.
- **17-Permission Reliability Hub**: Live verification and 1-tap deep links for every non-root runtime and special Android permission (Notification Listener, Accessibility, Overlay, Write Settings, DND, Usage Access, All Files, Exact Alarms, Battery Optimization).
- **App Hub CI Ready**: Signed release APK build in `.github/workflows/build.yml`.
