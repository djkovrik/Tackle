# Android push beta

This is a closed, opt-in test. A successful build or fixture run does not establish delivery on a device.

## Configuration

- A normal build requires no Firebase project or relay. Notifications → Push explains when configuration is unavailable. Desktop and iOS keep their existing notifications feed.
- For a device smoke test, use a Firebase Android client for `com.sedsoftware.tackle`. Put its matching `google-services.json` in `composeApp/` locally. Build with `-Ptackle.pushRelay=https://<relay-host>` using the HTTPS origin without a path. The relay needs FCM HTTP v1 access to that same project. Keep server credentials exclusively on the relay.
- Use a device with Play services. Sign in with a Mastodon token with the push scope. In Notifications → Push grant notification permission, select types and policy, and enter the private enrollment code supplied by the relay operator. The code is only sent on creation. No Analytics SDK or automatic initial enrollment is required.
- The relay sees the installation ID, FCM token, server public key, opaque route, encrypted messages and delivery metadata. It never receives Mastodon OAuth credentials or receiver private keys from Tackle. The device stores installation keys in app-private, non-backed-up storage. A separate OAuth token has a separate Mastodon subscription. Enrolling replaces any prior subscription for that same token.

## Delivery and revocation

The app sends a bearer-authenticated PUT to `/v1/installations/{id}` with `fcmToken` and `vapidPublicKey`, adding `X-Enroll-Code` only on creation. It requires a same-origin `/v1/webpush/{route}` endpoint. Token rotation repeats PUT with the original installation and verifies the endpoint. Authenticated startup retries synchronization. DELETE revokes that installation.

FCM must send data-only messages. Tackle gates on `installation_id` and verifies `kind=webpush` with `encoding`, unpadded base64url `ciphertext` and legacy `encryption` and `crypto_key` headers as applicable. It also accepts a two-field `kind=refresh` for oversized messages. Both show only a generic reminder. Opening it rechecks the login and uses the existing Notifications screen and its filters. Push settings are independent of feed filters and request policy.

Disabling or ending a session immediately drops local keys and dismisses the reminder. Remote cleanup is best effort with the old credentials. Offline cleanup or OAuth revocation can leave an unreachable subscription on the server. A subsequent opt-in creates new keys and a new route. An older login without a recoverable public key can still use the feed and may need to sign in again for push.

## Local checks

Run `./gradlew :composeApp:testDebugUnitTest :shared:network:desktopTest :shared:component:root:desktopTest :shared:compose:desktopTest`. PushManagerTest uses fake FCM and Mastodon with a mock relay. RelayClientTest checks the wire contract. WebPushCryptoTest uses [RFC 8291](https://www.rfc-editor.org/rfc/rfc8291#section-5) and [legacy draft 04](https://datatracker.ietf.org/doc/html/draft-ietf-webpush-encryption-04#section-5) vectors. PushApiTest exercises [Mastodon subscription methods](https://docs.joinmastodon.org/methods/push/) over loopback. See [release acceptance](mvp-roadmap.md) for the physical checks still needed.
