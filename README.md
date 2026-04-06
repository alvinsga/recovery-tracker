# RecoveryTracker

RecoveryTracker is an Android app for people who want to track recovery trends by combining Health Connect metrics with daily behavior logs.

It reads resting heart rate, HRV (RMSSD), and sleep data, then helps identify which behaviors may correlate with better or worse recovery.

## Project Status

- Active early-stage project.
- API and data model can still change.
- Feedback and pull requests are welcome.

## Features

- Health Connect integration for:
  - Resting heart rate
  - Heart rate variability (RMSSD)
  - Sleep sessions
- Daily aggregation pipeline for recovery metrics.
- Daily behavior logging with built-in and custom behaviors.
- Analysis views for:
  - behavior associations
  - dose-response patterns
  - risk likelihood
- Raw Health Connect data inspection view.
- Fully local storage (Room + `SharedPreferences`), no backend required.

## Tech Stack

- Kotlin
- Jetpack Compose + Material 3
- AndroidX Lifecycle + ViewModel
- Room (SQLite)
- Health Connect client
- Coroutines + Flow
- KSP (Room code generation)

## Requirements

- Android Studio (latest stable recommended).
- JDK 11.
- Android device/emulator with API 35+ (`minSdk = 35`).
- Health Connect provider available on device.

## Quick Start

```bash
git clone https://github.com/<your-org-or-user>/RecoveryTracker.git
cd RecoveryTracker
./gradlew :app:compileDebugKotlin
```

Then open the project in Android Studio and run the `app` module.

On first launch:

1. Install/update Health Connect provider if prompted.
2. Grant read permissions for required health records.
3. Trigger refresh in the home screen.

## Build And Test

```bash
./gradlew :app:compileDebugKotlin
./gradlew testDebugUnitTest
./gradlew :app:assembleRelease
```

## Permissions

The app requests read permission for:

- `RestingHeartRateRecord`
- `HeartRateVariabilityRmssdRecord`
- `SleepSessionRecord`

Permission constants live in:

- `app/src/main/java/com/example/recoverytracker/data/health/HealthConnectConfig.kt`

## Architecture

### High-level flow

1. `MainActivity` hosts Compose UI and wires `HomeViewModel`.
2. `HomeViewModel` orchestrates:
   - Health Connect availability + permission state
   - data refresh and loading
   - behavior logging state
   - analysis and raw-data view state
3. `RecoveryRepositoryImpl`:
   - reads Health Connect records (paginated)
   - maps raw records to app models
   - persists summaries and behavior logs via Room DAOs
4. `RecoveryAggregator` calculates day-level metric summaries.
5. `HomeSettingsStore` persists analysis and tuning preferences.

### Data storage

Room tables:

- `daily_recovery_summary`
  - `date` (PK)
  - `restingHrAvgBpm`
  - `hrvRmssdAvgMs`
  - `sleepDurationMinutes`
  - `lastSyncedAtEpochMillis`
- `daily_behavior_log`
  - `date` (PK)
  - built-in behavior fields
  - `customBehaviorStates` (serialized custom behavior map)
  - `updatedAtEpochMillis`

Database filename: `recovery_tracker.db`

### Migrations

Current migration chain in `ServiceLocator`:

- `1 -> 2`: create `daily_behavior_log`
- `2 -> 3`: add behavior columns
- `3 -> 4`: add `customBehaviorStates`

When changing schema:

1. Bump DB version in `RecoveryDatabase`.
2. Add forward migration(s).
3. Add or update tests.

## Privacy

- Data is stored locally on-device.
- Android app backup is disabled (`android:allowBackup="false"`).
- No cloud sync or server-side storage is implemented in this repository.
- Access to health data is mediated by Health Connect permissions.

## Security

If you discover a security issue, please do not open a public issue with exploit details.

Until a dedicated security policy file is added, report privately to the maintainer through the repository owner contact channel.

## Contributing

Contributions are welcome.

### Development workflow

1. Fork the repo.
2. Create a branch from `main`.
3. Make focused changes with tests where possible.
4. Run:
   - `./gradlew testDebugUnitTest`
   - `./gradlew :app:assembleRelease`
5. Open a pull request with:
   - problem statement
   - approach
   - testing notes

### Contribution guidelines

- Keep PRs small and reviewable.
- Prefer explicit, readable code over clever shortcuts.
- Avoid introducing secrets, telemetry keys, or hardcoded credentials.
- For schema changes, include migration logic and tests.
- For UI changes, include screenshots or short recordings when possible.

## Roadmap

Potential next improvements:

- Lower min SDK support.
- Enable and validate release minification/obfuscation.
- Add migration tests and broader repository-level unit tests.
- Add import/export tooling for user-owned local data.
- Add CONTRIBUTING/CODE_OF_CONDUCT/SECURITY policy files.

## Known Constraints

- `minSdk = 35` limits device compatibility.
- Health Connect availability differs by device/OEM/region/provider version.
- Release minification is currently disabled (`isMinifyEnabled = false`).

## Medical Disclaimer

RecoveryTracker is for informational and self-tracking purposes only.  
It is not medical advice, diagnosis, or treatment.

## License

No license file is currently present in this repository.

If you intend to accept public contributions or allow redistribution, add a license file (for example `MIT` or `Apache-2.0`) before publishing broadly.
