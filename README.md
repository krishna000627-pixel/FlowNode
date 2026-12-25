# FlowNode

A non-root Android workflow automation app in the spirit of n8n, Tasker and MacroDroid: you build flows out of small nodes — a trigger, some logic, an action — and the app runs them on the phone. Kotlin + Jetpack Compose, no root, no ADB shell tricks, no Shizuku.

## What's in it

- **110 nodes in 7 categories** — Triggers, Logic & Constraints, Data/Files/Crypto, Messaging & AI Responder, Device Control, UI & Accessibility, Web & n8n integrations. No duplicates.
- **WhatsApp/chat AI auto-reply** — a real `NotificationListenerService` + `RemoteInput` bridge that can answer WhatsApp notifications directly, paired with Gemini/OpenAI-compatible HTTP nodes.
- **Incoming SMS can drive the phone** — an `SMS_RECEIVED` trigger wired to find-my-phone alarm, torch, battery/GPS auto-reply, volume/DND, lock screen and app launch.
- **Reliability hub** — lists every special permission the nodes need, verifies which ones are actually granted, and deep-links to the right Android settings page. Notification access, accessibility, overlay, usage access, exact alarms, battery-optimisation exemption and the rest (17 checks in total).
- **Schedules and webhooks** — the engine includes a scheduler and a small local webhook server, so flows can start on a timer or from an HTTP call, not just from events on the device.

## How it works

FlowNode stays non-root by using the same access any normal app can ask for:

- a notification listener service (reads notifications, sends `RemoteInput` replies without opening the other app),
- an accessibility service (UI actions for nodes that need them),
- broadcast receivers for SMS and boot,
- an overlay service, a Quick Settings tile, and a keep-alive foreground service so running flows survive battery savers and restarts.

If a flow stops running, it is almost always one of those permissions — which is why the reliability hub exists.

## Permissions

Nothing here needs root, ADB or Shizuku. But automation is permission-hungry by nature. The manifest declares permissions for every node type (SMS, contacts, location, camera, files, and so on because nodes exist for them). Android only grants what you approve, and the reliability hub shows you, per permission, whether it is on and how to fix it. Read that list before installing; grant only what your flows actually use.

## Build

Standard Android/Gradle project: Kotlin 2.0.21, AGP 8.7.3, `compileSdk`/`targetSdk` 35, `minSdk` 26, JDK 17. There is no committed `gradlew` script (the wrapper properties pin Gradle 8.11.1); generate one locally with `gradle wrapper`, then:

```bash
./gradlew assembleRelease
```

CI is how releases are normally built. `.github/workflows/build.yml` runs on pushes to `main` and manual dispatch, decodes the `KEYSTORE_BASE64` secret into `app/release.keystore`, builds the signed release APK with the `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` secrets, and publishes it as a `build-<run number>` GitHub Release.

## Project layout

```
app/src/main/java/com/krishna/flownode/
  model/      NodeCatalog (the 110 nodes) and workflow models
  engine/     WorkflowEngine, expression evaluator, scheduler,
              webhook server, self-tester, layout engine
  service/    Notification listener, accessibility, broadcast receiver,
              overlay, quick tile, keep-alive, reply bridge
  ui/         Canvas editor, workflow list, executions, settings
  data/       Workflow repository, starter templates, credentials vault
  permissions/ PermissionManager behind the reliability hub
```

Personal project, built and tested on a phone. The permission list is the honest price of non-root automation — check the reliability hub first if something doesn't trigger.
