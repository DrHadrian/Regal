# Ratings

A native Android app for rating music, films and series from 0 to 10, in steps of 0.1. "Ratings" is only a working title.
The repository still has the name of the app that was here before, Regal; its last state is commit `1edfc55`.

- **Home:** what is waiting for a score, series you are watching, your best this year, and what you rated this month
- **Search:** albums, films and series from open databases; the plus button opens it ready to type
- **Diary:** what you watched and heard and when, as a list or a calendar
- **Library:** everything rated, and *Later* for what you want to see or hear
- **Rating card:** type, slide or step to a score between two titles you know; swipe down or press Save. *Change* corrects a rating, *Rate again* adds one next to it
- **Series** are rated season by season; the library shows their average

Everything stays on the phone. Android's own backup keeps `ratings.json`; pictures are loaded again. Android 12 or newer.

## Try it

Open the newest green run under *Actions*, download `app-for-testing` and install the APK. Test builds have their own id (`com.drhadrian.ratings.debug`) and install over each other without losing the ratings.

## Films

Without a key, films come from the English Wikipedia: name, year, director, text and poster, but no length and no exact date.
TMDB knows more. It is free for non-commercial apps:

1. Make an account on themoviedb.org and request an API key under *Settings, API*
2. Copy the **API Read Access Token**
3. Add it here as a secret called `TMDB_TOKEN` (*Settings, Secrets and variables, Actions*)

The next build uses it. The token is inside the APK, so anybody with the APK could read it; it only allows looking up films. Before the app is given to others, TMDB also wants its logo on the "About" page.

Albums come from Deezer and, when it has nothing, from Apple. Series come from TVmaze. None of them needs a key.

## Code

| File | Job |
|---|---|
| `Models.kt`, `Overview.kt` | What is stored, and everything worked out from it |
| `Sieve.kt`, `Genres.kt` | Sorting and filters, and one word for each genre |
| `AppModel.kt` | All state and every action, without Android screens |
| `Catalogue.kt`, `Music.kt`, `Screen.kt`, `Web.kt` | The databases |
| `Tint.kt` | The colour of a page from its picture, the colour of a score |
| `Store.kt` | The file on the phone |
| `ui/` | Only draws state and passes taps on |

The look follows the design system of the project. `ui/Colors.kt`, `ui/Theme.kt` and `ui/Glass.kt` hold all of its values; `LookTest` compares them with its tokens and refuses colours, sizes and corners anywhere else.

## Tests

`./gradlew testDebugUnitTest lintDebug` runs on every push. The screens run on three emulators side by side on the default branch, for releases, by hand, or when a commit message contains `[screens]`; pictures and results go to the `ci-results` branch. `[live]` also asks the real databases.

## Releasing

Raise `versionCode` and `versionName`, then push a tag `v*`. CI needs the secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Keep that key safe: without it nobody can update the app.
