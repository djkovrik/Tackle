# Production privacy-region endpoint

> **Production status:** HTTPS verified on the current route
>
> **Canonical URL:** `https://2.27.127.117:18443/v1/privacy/region`
>
> **Method:** `GET`
>
> **Current schema:** `1`
>
> **Current policy:** `2026-08-privacy-region-v1`
>
> **Service readiness record:** 2026-09-10 owner attestation
>
> **Last public smoke:** 2026-12-05 07:39 UTC

The canonical production endpoint is:

```text
https://2.27.127.117:18443/v1/privacy/region
```

BagCue migrated the shared service URL on 2026-12-05. The public HTTPS check confirmed the documented response contract on the new route. The September readiness record describes the service on its previous route.

Each consumer verifies its consent UI, advertising SDK configuration, privacy policy, store disclosures, and behavior when the endpoint is unavailable.

## Status and scope

This document specifies the shared public endpoint used by BagCue and other applications to decide whether to display an app-owned consent screen before an advertising SDK is initialized. It replaces local country heuristics based on locale, SIM, time zone or a bundled country list.

It is **not** an IAB TCF CMP and must not be used with Google demand, Google Mobile Ads, or mediation partners that require a certified TCF CMP. It is designed for the current Yandex Ads-only release.

The endpoint decides only whether a consent choice is required. It does not receive a consent choice, issue a TCF string, profile a user, or decide the content of an ad request.

## Goals

- Classify the app's network egress country using the request IP at the server edge.
- Require consent for the conservative protected set: EEA, United Kingdom and Switzerland.
- Return the smallest possible response; the app does not need to know the country.
- Require consumers to apply their approved consent and availability rules before any ad request. BagCue uses AC-044 for outages.
- Avoid accounts, app-instance IDs, advertising IDs, precise location and long-lived IP logs.

GeoIP is stronger than an on-device heuristic, but not proof of a user's legal residence or citizenship. VPNs, proxies, carrier gateways and travel can produce a wrong country. The protected-country set is intentionally a conservative product policy and must be reviewed by counsel before release.

## API contract

### `GET https://2.27.127.117:18443/v1/privacy/region`

The endpoint is unauthenticated because the app has no account. It is public, HTTPS-only and returns JSON. The app sends no query parameters or custom identifiers.

Required request headers:

- `Accept: application/json`
- `X-Privacy-Client: <app-id>/<app-version>` — optional for aggregate observability only; never use it as a user or installation identifier. BagCue sends `bagcue/<app-version>`.

The backend obtains the client IP exclusively from the trusted reverse proxy / CDN connection metadata. It must never trust a client-supplied `X-Forwarded-For`, `Forwarded`, `X-Real-IP` or equivalent header. The ingress must strip incoming variants and add its own canonical client-IP value.

Successful response (`200`):

```json
{
  "schemaVersion": 1,
  "consentRequired": true,
  "policyVersion": "2026-08-privacy-region-v1",
  "expiresAt": "2026-08-08T19:55:00Z"
}
```

Field contract:

| Field             | Type                   | Meaning                                                                                                                       |
|-------------------|------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| `schemaVersion`   | integer                | Response schema. The app rejects unknown major versions.                                                                      |
| `consentRequired` | boolean                | `true` when the IP country is in the protected set, or the server cannot make a high-confidence classification.               |
| `policyVersion`   | string                 | Version of the protected-country policy and user-facing legal text. Changing it forces a new consent decision where required. |
| `expiresAt`       | RFC 3339 UTC timestamp | Short-lived freshness boundary; maximum 72 hours after the response.                                                          |

The response must **not** expose the IP address, detected country, GeoIP provider/database version, confidence score, network/operator, or a stable request/user ID. These values are unnecessary on-device and make the endpoint easier to misuse for geolocation.

Required error behavior:

| Condition                                                                         | HTTP response                      | App behavior                                   |
|-----------------------------------------------------------------------------------|------------------------------------|------------------------------------------------|
| Unknown country, private/reserved IP, malformed trusted address or low confidence | `200` with `consentRequired: true` | Show consent before ads; do not infer `false`. |
| Rate limited                                                                      | `429`                              | Ads off for this launch.                       |
| Temporary outage                                                                  | `503`                              | Ads off for this launch.                       |
| Client/edge timeout, TLS failure, captive portal, offline                         | no usable response                 | Ads off for this launch.                       |
| Invalid JSON, expired response, unknown `schemaVersion`                           | client rejects response            | Ads off for this launch.                       |

Do not return `204`, redirects, HTML error pages, or a default `consentRequired: false` response.

## Backend decision algorithm

1. Terminate TLS at a controlled ingress and derive the client IP from one trusted proxy hop.
2. Reject or mark as unknown private, loopback, link-local, multicast, documentation and malformed addresses.
3. Resolve the public IP against a locally hosted, regularly updated GeoIP country database. A paid remote lookup API is unnecessary and would disclose the IP to another processor.
4. Set `consentRequired` to `true` when the country is one of the EEA member states, Iceland, Liechtenstein, Norway, the UK or Switzerland.
5. Set it to `true` for an unknown result, a stale/missing GeoIP database or any internal error.
6. Otherwise set it to `false`.
7. Return the minimal response with an expiry of no more than 72 hours.

The protected-country list must be configuration, not scattered application code. Store it with its policy version, review date and owner. A change to the list or the consent wording increments `policyVersion`.

## Privacy, logging and operations

- Do not persist request bodies: there are none.
- Do not log full IP addresses, raw forwarding headers, device models, user-agent values or app versions in application logs.
- Keep only aggregated operational metrics such as daily request count, response class and endpoint latency. Aggregate country counts, if genuinely needed, must be coarse, access-controlled and retention-limited.
- Disable request tracing that records full client IPs. Redact IPs in error reporting and reverse-proxy access logs, or configure the shortest lawful retention period.
- Apply a modest IP-based rate limit at the edge. Its state is operational security data, not application identity; document retention and deletion in the service policy.
- Set `Cache-Control: no-store` so browsers, proxies and CDNs do not retain the response. The app persists only this minimal response (`schemaVersion`, `consentRequired`, `policyVersion`, `expiresAt`) in its private Multiplatform Settings cache; it never stores a country, IP or GeoIP metadata. The client clamps freshness to at most 72 hours even if a server accidentally returns a later expiry.
- Use HSTS, modern TLS, an allowlisted CORS policy (normally no browser CORS is needed), a small response-size limit and health/readiness endpoints that disclose no GeoIP details.

The app privacy policy must disclose that an initial service request determines whether advertising-consent choices are needed based on network-region information, and link to the processor/privacy information where applicable.

## Consumer integration contract

1. On app launch, restore a cached response only while `expiresAt` is in the future. Request the endpoint asynchronously only when no valid cache exists. Network work must not delay packing sessions, templates, reminders, history or other core offline functions.
2. At the first ad-eligible moment, use a fresh cached or newly fetched response. For a transport failure, timeout, or HTTP 5xx without a fresh cached response, BagCue allows one otherwise eligible Android result ad with `userConsent=false`. The decision applies to that attempt only and is never persisted.
3. If `consentRequired` is `true`, show the app-owned consent screen at that first ad-eligible moment and before Yandex SDK initialization. The screen includes accept, decline and a privacy-policy link; Settings offers the same choices later only while a fresh cached response still requires consent. A non-protected response exposes no advertising opt-out control.
4. Persist the minimal endpoint response, the user's decision and the matching `policyVersion` in one versioned private settings payload. Do not store a detected country, IP, advertising ID or GeoIP detail.
5. Before every permitted initialization, call `YandexAds.setUserConsent(...)`. Non-protected responses and current protected-region acceptances pass `true`. BagCue's outage exception passes `false`. A current decline, unresolved required choice, or rejected response keeps ads off. [Yandex GDPR guide](https://ads.yandex.com/helpcenter/en/dev/android/gdpr)
6. When the policy version changes, treat any prior choice made for an older version as unresolved and show the consent screen again for a protected-region response.
7. A user in a protected region may withdraw consent in Settings. Immediately pass the changed value to Yandex, stop new ad requests and do not initialize a new SDK instance until a later eligible choice/lifecycle. Ignore accept/decline calls when `consentRequired=false`.

### BagCue reference implementation

BagCue's shared `network` module implements `PrivacyRegionApi` through `KtorPrivacyRegionApi`, with strict JSON/schema/status validation, disabled redirects, exact `application/json` content type, a streaming 4 KiB response limit, strict UTF-8 decoding, and five-second request/connect/socket timeouts. Android uses OkHttp and iOS uses Darwin. The client reports unavailability separately from rejected responses. Only the advertising manager for the completion result applies AC-044.

## Production release-gate record

QG-008 was closed for the previous route in September. The record below combines the December public check of the new route and the historical shared-service readiness evidence.

| Gate                                           | Result | Evidence                                                                                                                                                                                                |
|------------------------------------------------|--------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Canonical production route                     | PASS   | `GET https://2.27.127.117:18443/v1/privacy/region` is the production route used by application code.                                                                                                     |
| Owner readiness and production-use attestation | PASS   | Decision `DEC-QG008-PRODUCTION-READY-20260910` records that the shared service is final, stable, operationally complete, and already used by the owner's applications.                                  |
| HTTPS and response contract                    | PASS   | Public smokes returned HTTP 200, exact `application/json`, schema 1, the approved policy version, and an expiry no later than 72 hours.                                                                 |
| Cache and security headers                     | PASS   | Public responses include `Cache-Control: no-store`, HSTS, `nosniff`, `DENY`, and `no-referrer`.                                                                                                         |
| Operational controls                           | PASS   | Trusted-proxy routing, GeoIP freshness, fail-closed classification, logging redaction, observability, and service operation are owner-managed production controls covered by the readiness attestation. |
| BagCue external endpoint gate                  | PASS (September baseline) | The previous route satisfied QG-008. The December check covers the HTTPS response on the new route. QG-007 covers client behavior. |

### Observed public-route evidence

The September observations describe the previous route at `https://168.222.252.178/v1/privacy/region`.

- 2026-09-08 14:20:46 UTC: HTTP 200, `application/json`, `Content-Length: 132`, `Cache-Control: no-store`, HSTS, `nosniff`, `DENY`, `no-referrer`, and a schema-1 response expiring within 72 hours.
- 2026-09-10: HTTP 200, exact `application/json`, schema 1, approved policy version, and expiry within 72 hours.
- 2026-09-11 07:28 UTC: HTTP 200, exact `application/json`, `Content-Length: 132`, `Cache-Control: no-store`, HSTS, `nosniff`, `DENY`, and `no-referrer`. The body was `{"schemaVersion":1,"consentRequired":false,"policyVersion":"2026-08-privacy-region-v1","expiresAt":"2026-09-14T07:28:13.014902486Z"}`.
- 2026-12-05 07:39:46 UTC, new route: HTTPS returned HTTP 200, exact `application/json`, `Content-Length: 132`, `Cache-Control: no-store`, HSTS, `nosniff`, `DENY`, and `no-referrer`. The schema-1 response used `policyVersion: "2026-08-privacy-region-v1"` and `expiresAt: "2026-12-08T07:39:46.834813974Z"`.

The schema, policy version, freshness, content type, and headers form the public response contract. The value of `consentRequired` varies with trusted network egress.

## Reuse in another application

This document can be copied as the endpoint contract for another application. Keep the canonical URL and wire schema unchanged. Replace only the consumer-specific profile and references.

### Consumer profile

Record these values in the consuming repository:

| Setting                | Shared/default value                        | Consumer action                                                        |
|------------------------|---------------------------------------------|------------------------------------------------------------------------|
| Endpoint               | `https://2.27.127.117:18443/v1/privacy/region` | Use the exact HTTPS URL without country query parameters.            |
| Method                 | `GET`                                       | Keep the request body empty.                                           |
| Accept header          | `application/json`                          | Required.                                                              |
| Client header          | `<app-id>/<app-version>`                    | Optional; choose a non-user-specific stable app ID.                    |
| Schema                 | `1`                                         | Reject other versions until deliberately supported.                    |
| Maximum response       | 4 KiB                                       | Enforce while streaming, including when `Content-Length` is absent.    |
| Timeouts               | 5 seconds for connect/request/socket        | A timeout is an availability failure.                                |
| Redirects              | Disabled                                    | Reject every redirect.                                                 |
| Cache lifetime         | Server `expiresAt`, clamped to 72 hours     | Store only the four response fields in private app storage.            |
| Outage behavior        | Consumer-specific                           | BagCue uses AC-044 without caching an outage as a response.            |
| Policy URL             | Consumer-specific                           | Link the consuming app's current privacy policy from its consent UI.   |
| Advertising SDK        | Consumer-specific                           | Verify its consent/CMP rules independently before release.             |

### Adoption steps

1. Define a platform-neutral `PrivacyRegionApi` and response model. Keep HTTP DTOs internal to the network layer.
2. Call the production URL asynchronously with no user, installation, advertising, location, or account identifier.
3. Enforce HTTP 200, exact `application/json`, strict UTF-8, schema 1, a non-empty `policyVersion`, a future `expiresAt` no more than 72 hours away, the 4 KiB limit, disabled redirects, and bounded timeouts.
4. Persist only `schemaVersion`, `consentRequired`, `policyVersion`, `expiresAt`, and—when required—the consumer's version-bound consent choice.
5. Distinguish transport failures, timeouts, and HTTP 5xx from rejected responses. Follow the consuming app's approved outage behavior and propagate task cancellation.
6. Show the consuming app's consent UI only when a fresh response requires it. Provide accept, decline, and a link to that app's privacy policy.
7. Apply consent before any permitted advertising SDK initialization. Suppress ads after a current decline or withdrawal and while a fresh protected result still requires a choice.
8. Add deterministic client tests for the complete matrix below and run one public smoke against the canonical URL for the release candidate.
9. Reconcile the consuming app's privacy policy, store disclosures, SDK inventory, age/region policy, and legal review. The shared endpoint's production status does not waive those app-specific gates.

### What a consumer may inherit

- the production URL and public wire contract;
- the shared service's production-ready/active status and endpoint-specific gate record;
- the server-owned classification policy, operational controls, and no-country response design;
- the backend acceptance evidence managed by the service owner.

### What every consumer must verify

- its exact request configuration and `X-Privacy-Client` value;
- strict parsing, cache bounds, cancellation, and the approved behavior during an outage;
- consent UI and withdrawal behavior for its advertising stack;
- suppression of ad initialization and visible ad containers on declined and rejected-response paths;
- privacy-policy, store-disclosure, SDK, and legal parity;
- release-candidate behavior on each supported platform.

The endpoint does not itself guarantee non-personalized advertising. Before release, verify in the exact Yandex SDK version that the decline path and removal of `AD_ID` produce the intended ad behavior. Yandex's published API describes a consent boolean, not a product-level guarantee that every ad after a decline is non-personalized. Keep the conservative release fallback: if that behavior cannot be demonstrated and approved, do not show ads after a decline.

## Acceptance tests

### Backend

- A trusted IP from each protected country returns `200`, `consentRequired: true`, a current policy version and an expiry within 72 hours.
- A trusted IP from a non-protected country returns `200`, `consentRequired: false`.
- Unknown, private, malformed and unavailable-GeoIP inputs return `200`, `consentRequired: true`.
- Spoofed `X-Forwarded-For` and `Forwarded` headers cannot alter the decision.
- No successful response contains country, IP, request ID or GeoIP metadata.
- Access/error logs and traces are checked for the absence of raw IP and forwarding-header values.
- Rate limiting yields `429`; failure paths yield `503`; neither can accidentally produce `false`.

### App

- A fresh cache avoids a network request; an expired cache triggers exactly one refresh path before advertising can become eligible.
- Offline transport, timeout, and 503 allow an otherwise eligible Android result ad with `userConsent=false` when there is no fresh cached response. Malformed or non-JSON responses, redirects, 429, expired payloads, and unknown schemas suppress the ad.
- A protected-region response with no current consent shows the choice screen before any Yandex SDK initialization.
- A non-protected response does not show the consent screen or Settings choice, ignores any obsolete stored decision and may proceed through the Yandex privacy configuration before initialization.
- Changing `policyVersion` invalidates the previous decision and reopens the choice screen in a protected region.
- Withdraw in Settings is available only for a protected-region response, stops future ad requests and preserves all core app functionality.
- Android and iOS are tested with controlled proxy countries, including a protected country, a non-protected country and an unknown/failing route.

## Out of scope

- TCF string production, vendor-level choices and certified CMP operation.
- Advertising mediation, Google demand, advertising IDs, ATT/IDFA, precise location and account-based identity.
- Analytics, attribution, fraud profiling or any storage of client geolocation.

Adding any item above requires a new privacy inventory, legal review and a replacement of this lightweight flow where the added ad partner requires one.
