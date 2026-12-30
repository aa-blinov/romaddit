# Contributing

Thanks for looking at Romaddit.

## Before you open a pull request

- **Open an issue first** for anything larger than a fix. A design that is discussed in an issue costs less than a design that is discovered to be wrong after it is already built.
- **One concern per pull request.** A fix and a refactor belong in two pull requests.
- **Match the existing code.** Read a file in full before changing it, and follow the conventions you find there rather than the ones you would choose.
- **Keep large binaries and private data out of pull requests.** APKs, `.apkm` bundles, `work/`, `out/`, `tools/`, `local.properties`, and signing keys are excluded from git; release binaries are attached to GitHub Releases instead.

## House rules for the pull request

- `README.md` still describes what the project actually does. If your change alters behavior, the README changes in the same pull request.
- `CHANGELOG.md` has an entry under `Unreleased` if the change is visible to a user.
- New behavior comes with a test. Unit tests live in `app/src/test/` and `patcher/src/test/`; site, translation, and repository checks live in `tests/`.
- Patcher hooks stay anchored via structural signatures in `PatchAnchors.kt` and dynamic symbol discovery in `HostSymbolResolver.kt`. Avoid hardcoding obfuscated class or method names.
- All hot-path runtime hooks remain wrapped in `try/catch` with safe fallbacks and avoid strong `View`/`Activity` references.
- No emojis in any file. The house-style checker fails the build on them.

## Running the checks

```bash
# Site, translation and repository tests
uv run python -m unittest discover -s tests -v

# Runtime payload and bytecode patcher tests + R8 payload build
./gradlew :app:testDebugUnitTest :app:assembleNativePayload :patcher:test

# Verify structural anchors against a local merged Reddit APK
./gradlew :patcher:run --args="--verify-anchors work/reddit-2026.49.0-merged.apk"
```

The `house style` workflow runs the standard check on every pull request and push. The `ci` workflow runs the Python tests and Gradle build/tests.

## Commit messages

```
<area>: <what changed, in the imperative>

<why it changed, and what it rules out>
```

The subject says what the change does. The body says why, and it is the part that matters: a commit message is the only place the reasoning survives after everyone has forgotten it.

## Code of conduct

By participating you agree to abide by the [Code of Conduct](CODE_OF_CONDUCT.md).
