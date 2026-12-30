# Source layout

The Gradle modules keep the standard Android/Kotlin project layout under `app/` and `patcher/`:

- `app/src/main/java/dev/romaddit/mod/` - R8-shrunk native runtime payload injected into the host APK.
- `app/src/test/java/dev/romaddit/mod/` - JUnit unit tests for runtime helpers and preferences.
- `patcher/src/main/kotlin/dev/romaddit/patcher/` - `dexlib2` bytecode rewriter, anchor resolver, symbol stamper, and baseline profile remapper.
- `patcher/src/test/kotlin/dev/romaddit/patcher/` - JUnit unit tests for patcher primitives and anchor resolution.

The bilingual static landing page lives in `site/`. This directory serves as a pointer for readers and checks expecting a top-level `src/` folder.
