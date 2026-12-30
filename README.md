![GitHub Actions](https://github.com/djkovrik/Tackle/workflows/AnalysisAndTest/badge.svg)
![Coverage](https://img.shields.io/endpoint?url=https://gist.githubusercontent.com/djkovrik/c48e04368937161aa8a56c5329628b48/raw/tackle-coverage-badge.json)
![Last Commit](https://img.shields.io/github/last-commit/djkovrik/Tackle/master.svg)
[![License: GPL-3.0-only](https://img.shields.io/badge/license-GPL--3.0--only-blue.svg)](LICENSE)

# Tackle

Tackle is an unofficial Mastodon client built with Kotlin Multiplatform and Compose Multiplatform. Sign in through your Mastodon server with an existing account.

## Features

- Read your home timeline, public feeds, lists and hashtags. Pick up where you left off after opening a thread.
- Search for people, posts and hashtags, or browse trending posts and links.
- Write, edit and schedule posts with media, alt text, polls and content warnings.
- Reply, boost, favourite and bookmark posts. Catch up on notifications and private mentions.
- Manage follow requests, filter posts by keyword, mute or block accounts and report abuse.

Some features depend on your server’s Mastodon version, settings and your account permissions.

## Platforms

The [Android release workflow](.github/workflows/CreateAndroidRelease.yml) publishes to the Google Play production track. It increments the highest `android/vX.Y.Z` tag using `patch` (default), `minor` or `major`. Select `major` to go from `0.x.y` to `1.0.0`. Desktop (JVM) and iOS are available as development builds.

[Push notifications](docs/android-push.md) and [Crashlytics reporting](docs/android-crashlytics.md) are Android-only. Push is opt-in. In Android release builds with Crashlytics, you decide whether to send each batch of crash reports.

## Project guides

See the [documentation index](docs/README.md) for the roadmap, design and API notes, or the [developer guide](AGENTS.md) for the project structure and build checks. Most project documentation is in Russian.

## License

Copyright (c) 2024 Sergey V.

Tackle’s source code is licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). Versions previously published under the MIT License remain available under those terms.

Third-party dependencies and assets retain their own licenses. See the credits below.

## Libraries

* [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform)
* [Sketch](https://github.com/panpf/sketch)
* [MVIKotlin](https://github.com/arkivanov/MVIKotlin/)
* [Decompose](https://github.com/arkivanov/Decompose/)
* [Ktor](https://github.com/ktorio/ktor)
* [SQLDelight](https://github.com/cashapp/sqldelight)
* [Multiplatform Settings](https://github.com/russhwolf/multiplatform-settings)
* [FileKit](https://github.com/vinceglb/FileKit)
* [Kotlin Multiplatform OIDC](https://github.com/kalinjul/kotlin-multiplatform-oidc)
* [Compose BlurHash](https://github.com/brys0/compose-blurhash)

## Resources

* [Icons by Grand Iconic](https://www.flaticon.com/authors/grand-iconic/black-outline?author_id=5014&type=standard)
* [Icons by Freepik](https://www.flaticon.com/authors/super-basic-rounded/lineal?author_id=1&type=standard)
