## Summary

- What does this PR change and why?

## Security, Precision & Architecture Checklist

- [ ] No keystores (`*.jks`), `keystore.properties`, `local.properties`, real API keys, or sensitive user data committed
- [ ] Async work uses `ViewModel` + `launchIo` or `WorkManager` (no raw `new Thread` / `runOnUiThread`)
- [ ] Money calculations preserve integer-cents (`amountCents` / `MoneyMath`) without floating-point drift
- [ ] External system pickers/settings launchers call `RecordExpensesApp.suppressNextForegroundLock(context)`
- [ ] Room schema changes (if any) include deterministic `Migration`, exported `app/schemas/*.json`, and migration tests
- [ ] Docs (`README.md`, `README_ZH.md`, `CHANGELOG.md`, `doc/progress.md`) updated if user-facing

## Verification

- [ ] `./gradlew :app:testDebugUnitTest` passed
- [ ] `./gradlew :app:lintDebug` checked
- [ ] `./gradlew :app:assembleDebug` (and `:app:assembleRelease` if applicable) passed
