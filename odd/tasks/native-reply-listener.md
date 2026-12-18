# Native reply listener

Objective: Nod's reply notifications reach the phone while the app is in the background, even after Chromium freezes Nod's page.
Branch: `fix/keep-nod-listening`. Delivery: `ask-on-risk`. Test runner: `./gradlew testDebugUnitTest` (JUnit 4), plus `lintDebug` and a run on the Infinix X6730B (Android 15, WebView 159).

## Specs

- S1. Reply notifications reach the phone while the app is in the background, also after Chromium froze Nod's page (measured frozen between 60 s and 210 s in the background). User: "no me llegan las notificaciones de nod al celular".
- S2. A reply is what Nod's page counts as one: a message with `role === 'assistant'` in `/api/state` `messages` whose id was not seen, or a bot whose `latestReply.at` grew. The first state read only remembers what is there; no reply notifies twice.
- S3. No notification during Nod's quiet hours (`/api/preferences`: `quietHoursEnabled`, `quietStart`, `quietEnd`, `timeZone`; same rule as Nod: `start !== end && (start < end ? now >= start && now < end : now >= start || now < end)`), nor while Nod's own notifications are off on this phone (`localStorage` `nod.browser-notifications.<account>` not `enabled`).
- S4. The session cookie goes to `https://nod.davshn.tech` only; redirects are not followed.
- S5. Tapping the notification opens the reply: `/bot/<id>` for a bot's reply, the conversation with the message focused (`nod:focus-message`) for a thread reply. Nod's text: `Nod has a new reply for you.`
- S6. One notification per reply: the page no longer hands its own notifications to Android, so the first minute in the background does not show a reply twice.
- S7. README and help texts describe the listener.

## Tasks

| ID | Specs | Route | Status | Evidence |
| --- | --- | --- | --- | --- |
| T1 | S1-S4 | inline | done | live check: cookie `nod-access-4310` (HttpOnly), `/api/state` needs header `x-nod-account`, events at `/api/events?account=<id>` |
| T2 | S2, S3 | inline | done (a63ca2f) | `RepliesTest` RED (unresolved) then GREEN |
| T3 | S1, S4 | inline | done (a63ca2f) | `NodStreamTest`, `ListeningTest` RED then GREEN; `nod-stream` thread alive on the phone |
| T4 | S3, S5, S6 | inline | done (a63ca2f) | choices reach `nod_choices` on the phone (`local-development = disabled`) |
| T5 | S7 | inline | done (4becda5) | README updated; verifier: no blockers, S2-S6 pass; N1-N4 fixed with `aStateLongerThanTheMemoryIsNotToldAgain` RED then GREEN; lint 39 warnings, none new |
| T6 | S1, S3, S5 | inline | done (screen on) | 11:38 page frozen (MessageChannel task never ran); 11:40:52 log `Nod has 1 new replies: notifications enabled, quiet hours false, on screen false`; notification `tag=bot:e11a4c21-…` on channel `replies`; tap opened `/bot/e11a4c21-…` and cleared it. Screen-off (Doze) run not verified: adb drops when the screen turns off |

Route evidence: one understood change; no parallel units, so the parent writes inline.

## Log

- L1 (2026-12-18): "no me llegan las notificaciones de nod al celular"
- L2: Diagnosis on the phone: the foreground service runs and the network is allowed, but Nod had its notifications `disabled` (fixed in `58a063e`) and Chromium freezes the hidden page; `setRendererPriorityPolicy` and skipping `web.onPause()` did not stop it.
- L3: "Estudia el listener" → plan presented → "Apruebo el plan".
- L4: Live check: `/api/session` gives `user.id` (`local-development`); quiet hours on, 22:00-08:00 America/Bogota.
- L5 (2026-12-18): The phone disconnected 4 min into the background test; no reply was detected yet. User: "Mañana pruebo, apaga el PC". Paused. Next: install 4becda5 on the phone, turn on Nod's notifications, test outside quiet hours with the screen off > 5 min (T6), then ask for push and PR.
- L6 (2026-12-18): Screen-off run at 11:05 showed no notification: Nod's choice was still `disabled`. User: "enciendelas tu" → set `nod.browser-notifications.local-development` to `enabled` and dispatched `nod:browser-notifications`, as Nod's own toggle does; the app stored it. Guided run with the screen on passed (T6). User: "funciono bien".
