# Contributing

Pull requests, bug reports, and feature requests are very welcome. Spectre is tested by hand on a single phone, so reports from other phones and carriers help the most. For a bug, include the report from Settings > Report a problem in the app.

## Building

Building needs JDK 25, also for Gradle itself, and the Android SDK with platform 37.2. Before opening a pull request, run the checks CI runs:

```
CI=true ./gradlew spotlessCheck :app:lintDebug :app:assembleRelease
```

Warnings fail these checks. `./gradlew spotlessApply` fixes most formatting. After changing the `release` script, also run `shellcheck release`.

F-Droid rebuilds each release and must get the same APK, so don't add build timestamps or VCS details, and keep `versionCode` and `versionName` as literal values.

## Code

- Every feature has its own package. Shared code goes in `ui` if only the screens need it, and in `core` otherwise.
- Imports go one way: `main` uses the overview, `monitor`, `settings`, and the radios, the problem report uses `monitor` and the radios, the overview uses `monitor`, and `monitor` uses the radios. A radio never uses another radio.
- After changing what counts toward RF exposure, also check the help texts, the glossary, and "Android limitations" in the README.
- The style is the official [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html) with 2 spaces. Blank lines inside functions are up to you: put one after every statement that spans several lines, and before every comment.
- Prefer clear names over comments. A comment is only needed if someone would otherwise break the code without noticing, or to explain a number or a quirk of a modem or Android version.
- Comments are `/** */` above functions and classes, and `//` everywhere else.

## Commit messages

- Start the summary line with an uppercase imperative verb, such as "Add" or "Fix".
- Keep it within 72 characters, because GitHub moves the rest into the body.
- Add a body only if the reason for the change isn't obvious. Say why, not how, and keep it short.

## Releases

`./release vX.Y.Z` releases the tip of `main` once its CI run has passed, and reports what's still missing. F-Droid ships the release's APK only if its own build matches it.
