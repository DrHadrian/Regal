# Regal

An Android app for the albums and songs you love: a shelf that shows what you like, rated with little vinyls, and an easy way to recommend it. Nothing leaves the phone except searches.

- **Albums:** the shelf, or all covers at once. Tapping a spine turns the cover to the front, tapping the cover opens the album.
- **Tunes:** your mixes, and every song with five vinyls. A mix draws its own sleeve from the colours of its albums.
- **Rate:** albums that still have songs without a rating.
- **Settings:** save everything to a file, or load it.

Albums and covers come from Deezer. When it has nothing or doesn't answer, the app asks Apple's iTunes search; "Search more" also asks [MusicBrainz](https://musicbrainz.org) and the [Cover Art Archive](https://coverartarchive.org). None of them needs an account. Deezer allows this for non-commercial use only.

## Code

Kotlin, Jetpack Compose, Material 3, one activity. Android 10 or newer.

| File | Job |
|---|---|
| `Models.kt` | Albums, songs, mixes, and what follows from them |
| `Store.kt` | What the phone keeps, and the backup file |
| `Catalogue.kt` | Looks albums up: which database is asked when |
| `Deezer.kt`, `Apple.kt`, `MusicBrainz.kt` | One database each |
| `Web.kt` | Requests, and what can go wrong with them |
| `RegalModel.kt` | All state and every action, without Android screens, so it is tested without a phone |
| `Look.kt` | Spine colours and widths |
| `Recommend.kt` | The words that go with a recommendation |
| `ui/` | Only draws state and passes taps on |

Colours, text sizes and corners live in `ui/Colors.kt` and `ui/Theme.kt`, texts in `strings.xml` (English and German). `LookTest` fails when a screen brings its own.

## Building and testing

`./gradlew testDebugUnitTest lintDebug assembleDebug`. The same runs on every push; the app for testing is the artifact `app-for-testing`. On `main`, by hand, or with `[screens]` in the commit message, the screens also run on an emulator, and their pictures go to the `ci-results` branch.

Test builds are all signed with `app/debug.keystore` (Android's usual public debug key), so a new one installs over the old one and keeps the albums. They are a separate app next to a release.

## Releasing

The signing key is not in this repository. CI expects the secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Raise `versionCode` and `versionName`, merge, and push a tag `v*`.

Fonts: Onest and Barlow Condensed, licences in `licenses/`.
