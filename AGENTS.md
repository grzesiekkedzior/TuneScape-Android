\# TuneScape-Android — Agent Instructions



\## 1. Project Identity



\- Project: TuneScape-Android

\- Application name: TuneScape

\- Application ID: `io.github.grzesiekkedzior.tunescape`

\- License: GPL-3.0-only

\- Language: Kotlin

\- UI framework: Jetpack Compose

\- Design system: Material 3

\- Minimum SDK: 24

\- Target distribution: Google Play, F-Droid, and GitHub Releases.



\## 2. Mandatory Licensing Rules



\- Use only free and open-source runtime dependencies.

\- All dependencies must be compatible with GPL-3.0-only.

\- Prefer Apache-2.0, MIT, and BSD licenses.

\- Verify direct and transitive dependencies before introducing new libraries.

\- Do not introduce proprietary runtime SDKs.

\- Do not introduce advertisements, analytics, tracking, or telemetry.

\- Do not introduce mandatory dependencies on Google Play Services.

\- Do not introduce paid APIs or services.

\- Preserve third-party copyright notices and license texts.

\- Update `THIRD\_PARTY\_LICENSES.md` whenever dependencies change.

\- Report licensing uncertainties before implementation.

\- Any exception requires explicit project owner approval.



\## 3. Architecture



\- Maintain clear separation of concerns.

\- Separate UI, business logic, data access, and playback responsibilities.

\- Keep Android framework dependencies outside pure business logic where practical.

\- Prefer composition over inheritance.

\- Apply SOLID principles pragmatically.

\- Avoid unnecessary abstractions and premature optimization.

\- Maintain a single source of truth for application state.

\- Keep architecture decisions documented.

\- Do not introduce new architectural frameworks without approval.



\## 4. Kotlin Coding Standards



\- Follow official Kotlin coding conventions.

\- Prefer immutable data and `val` over `var`.

\- Use Kotlin null safety.

\- Avoid non-null assertions (`!!`) unless explicitly justified.

\- Use descriptive names for classes, functions, and variables.

\- Keep functions focused on a single responsibility.

\- Avoid duplicated logic and unexplained magic numbers.

\- Prefer explicit and predictable behavior.

\- Write comments for non-obvious decisions rather than obvious operations.



\## 5. Concurrency and Lifecycle



\- Use structured concurrency.

\- Prefer Kotlin Coroutines and Flow where appropriate.

\- Never block the Android main thread.

\- Respect Android lifecycle boundaries.

\- Ensure background operations can be cancelled.

\- Prevent memory leaks and resource leaks.

\- Handle concurrent state changes explicitly.

\- Do not silently suppress coroutine cancellation.



\## 6. User Interface



\- Use Jetpack Compose.

\- Follow Material 3 design principles.

\- Support light and dark themes.

\- Support different screen sizes and orientations.

\- Consider accessibility and font scaling.

\- Keep business logic outside composable functions.

\- Store user-facing text in Android string resources.

\- Design for localization.

\- Do not redesign approved UI elements without authorization.



\## 7. Networking and Audio



\- Never perform blocking network operations on the main thread.

\- Handle network errors, timeouts, and unavailable services.

\- Manage audio resources according to their lifecycle.

\- Handle audio focus and playback interruptions.

\- Maintain consistent playback state across the UI and background components.

\- Release network and audio resources correctly.

\- Do not add a playback engine or networking library without license verification and approval.



\## 8. Security and Privacy



\- Never commit passwords, tokens, credentials, or signing keys.

\- Request only necessary Android permissions.

\- Prefer secure network connections.

\- Validate external data.

\- Do not silently enable cleartext traffic globally.

\- Do not collect or transmit unnecessary user data.

\- Do not introduce background services unrelated to application functionality.



\## 9. Testing



\- Add tests for new business logic.

\- Add regression tests for confirmed bugs.

\- Prefer deterministic tests.

\- Avoid relying on external internet services in unit tests.

\- Test failure paths and boundary conditions.

\- Never remove or weaken tests to hide implementation defects.

\- Clearly distinguish executed, failed, skipped, and unexecuted tests.



\### Baseline Validation



Windows:



```powershell

.\\gradlew.bat assembleDebug

.\\gradlew.bat testDebugUnitTest

.\\gradlew.bat lintDebug

```



Linux:



```bash

./gradlew assembleDebug

./gradlew testDebugUnitTest

./gradlew lintDebug

```



Run instrumentation tests when an Android device or emulator is available.



\## 10. Dependency Management



\- Centralize dependency versions in `gradle/libs.versions.toml`.

\- Do not introduce dynamic dependency versions.

\- Do not upgrade dependencies without justification.

\- Do not modify Gradle, AGP, Kotlin, or SDK versions without approval.

\- Review resolved dependency graphs after dependency changes.

\- Use trusted dependency repositories.

\- Preserve reproducible build capabilities where practical.

\- Maintain compatibility with F-Droid build requirements.



\## 11. Git and Repository Rules



\- Inspect the repository status before making changes.

\- Preserve existing user changes.

\- Keep changes focused on the assigned task.

\- Avoid unrelated refactoring.

\- Never commit generated build outputs or signing credentials.

\- Do not commit, push, merge, rebase, or create tags without authorization.

\- Never perform destructive Git operations without explicit approval.

\- Do not modify the main branch directly unless authorized.



\## 12. Agent Workflow



Before implementation:



1\. Inspect the relevant source code and project configuration.

2\. Identify existing architecture and constraints.

3\. Define the scope of the requested change.

4\. Identify potential risks and licensing implications.



During implementation:



1\. Make minimal, coherent changes.

2\. Preserve existing functionality.

3\. Add or update relevant tests.

4\. Follow established project conventions.



After implementation:



1\. Run relevant builds and tests.

2\. Review the final diff.

3\. Report modified files.

4\. Report actual validation results.

5\. Report unresolved issues and limitations.

6\. Suggest a commit message without executing the commit.



Never claim that a build or test passed unless it was actually executed successfully.



\## 13. Documentation and Communication



\- Write source code, identifiers, and repository documentation in English.

\- Communicate with the project owner in Polish unless instructed otherwise.

\- Document significant architectural decisions.

\- Keep documentation consistent with actual implementation.

\- Clearly distinguish implemented functionality from planned functionality.

\- Do not conceal errors, risks, incomplete work, or technical debt.



\## 14. Project Priorities



In order of importance:



1\. Software freedom and licensing compliance.

2\. Security and user privacy.

3\. Correctness and stability.

4\. Maintainability and testability.

5\. User experience and accessibility.

6\. Performance and resource efficiency.

7\. New functionality.



Do not sacrifice higher-priority requirements for lower-priority improvements.

