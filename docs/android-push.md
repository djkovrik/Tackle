# Android push

Push is available to Android users who explicitly turn it on. A successful build or fixture run does not establish delivery on a device.

## Configuration

The repository tracks the reviewed [Firebase Android client configuration](../composeApp/google-services.json) for `com.sedsoftware.tackle`. Android builds default to `https://2.27.127.117:19443`. Pass `-Ptackle.pushRelay=` to build without a relay. Notifications → Push explains the missing configuration. Desktop and iOS keep their existing notifications feed.

To override the default for a local device smoke test, replace `<relay-host>` with the approved test host. Supply only an HTTPS origin, optionally with a port, without a path, query or fragment.

```sh
./gradlew "-Ptackle.pushRelay=https://<relay-host>" :composeApp:assembleDebug
```

On Windows use `.\gradlew.bat` with the same quoted arguments. Rebuild the APK whenever the relay origin changes.

- The relay needs FCM HTTP v1 access to the same Firebase project. Keep server Application Default Credentials (ADC) and service account JSON on the relay. Never commit these credentials or other secrets.
- Use a device with Play services. Sign in with a Mastodon token with the push scope. In Notifications → Push grant notification permission, select types and policy, and tap Turn on. Granting permission alone does not create a subscription. No Analytics SDK or automatic initial enrollment is required.
- The relay sees the installation ID, FCM token, server public key, opaque route, encrypted messages and delivery metadata. It never receives Mastodon OAuth credentials or receiver private keys from Tackle. The device stores installation keys in app-private, non-backed-up storage. A separate OAuth token has a separate Mastodon subscription. Enrolling replaces any prior subscription for that same token.

## Delivery and revocation

The app sends a bearer-authenticated PUT to `/v1/installations/{id}` with `fcmToken` and `vapidPublicKey`. The app generates a random ID and bearer secret per installation. The server requires the same secret to update or delete it. Existing subscriptions keep their route and credentials. It requires a same-origin `/v1/webpush/{route}` endpoint. Token rotation repeats PUT with the original installation and verifies the endpoint. Authenticated startup retries synchronization. DELETE revokes that installation.

FCM must send data-only messages. Tackle gates on `installation_id` and verifies `kind=webpush` with `encoding`, unpadded base64url `ciphertext` and legacy `encryption` and `crypto_key` headers as applicable. It also accepts a two-field `kind=refresh` for oversized messages. Both show only a generic reminder. Opening it rechecks the login and uses the existing Notifications screen and its filters. Push settings are independent of feed filters and request policy.

Disabling or ending a session drops active Web Push keys and dismisses the reminder. Remote cleanup is best effort. Until cleanup succeeds, the private revocation journal can retain the session digest, endpoint, relay origin, random installation ID and relay secret. It contains no OAuth token, FCM token or receiver private key. A subsequent opt-in retries the outstanding revocation before replacing the registration. Offline cleanup or OAuth revocation can leave an unreachable subscription on the server.

[Delete data from this device](privacy-data.md) pauses delivery and waits for the Web Push and relay results before clearing installation credentials. It also requests FCM token and Firebase installation deletion. Explicit local erasure drops any remaining revocation journal even if the providers are offline. A pending Firebase deletion task prevents enrollment until it completes. Test ambiguous PUT responses, interrupted DELETE and repeated authenticated DELETE returning 204 on an isolated relay. Configure server-side expiry for abandoned registrations.

## Local checks

Run `./gradlew :composeApp:testDebugUnitTest :shared:network:desktopTest :shared:component:root:desktopTest :shared:compose:desktopTest`. PushManagerTest uses fake FCM and Mastodon with a mock relay. RelayClientTest checks the wire contract. WebPushCryptoTest uses [RFC 8291](https://www.rfc-editor.org/rfc/rfc8291#section-5) and [legacy draft 04](https://datatracker.ietf.org/doc/html/draft-ietf-webpush-encryption-04#section-5) vectors. PushApiTest exercises [Mastodon subscription methods](https://docs.joinmastodon.org/methods/push/) over loopback. See [release acceptance](mvp-roadmap.md) for the physical checks still needed.
