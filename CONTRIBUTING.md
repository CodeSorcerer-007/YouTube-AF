# Contributing to A/F YouTube

Thank you for your interest in contributing to **A/F YouTube**! This project is maintained as a reference-quality Android application adhering to industry-leading standards in performance, privacy, accessibility, and architectural clean code.

---

## Code of Conduct

We are committed to providing a welcoming, inclusive, and harassment-free experience for everyone. Please be respectful, constructive, and collaborative in all communications, issues, and code reviews.

---

## Getting Started

### Prerequisites
- **JDK**: Java 21 (Eclipse Temurin recommended)
- **Android Studio**: Android Studio Ladybug (2024.2.1+) or newer
- **Android SDK**:
  - `compileSdk`: 35 (Android 15)
  - `minSdk`: 26 (Android 8.0 Oreo)
  - `targetSdk`: 35
- **Build System**: Gradle 8.11.1+ with Android Gradle Plugin 8.7.2

### Fork & Clone
1. Fork the repository on GitHub: [CodeSorcerer-007/YouTube-AF](https://github.com/CodeSorcerer-007/YouTube-AF)
2. Clone your fork locally:
   ```bash
   git clone https://github.com/<your-username>/YouTube-AF.git
   cd YouTube-AF
   ```
3. Verify local build:
   ```bash
   ./gradlew testDebugUnitTest
   ```

---

## Development Workflow

### 1. Branch Naming
Create feature branches from `main`:
- `feature/<short-description>`: New capabilities or UI enhancements
- `fix/<issue-description>`: Bug and regression fixes
- `refactor/<subsystem>`: Structural or performance optimizations
- `docs/<topic>`: Documentation updates

### 2. Commit Message Conventions
We follow the [Conventional Commits](https://www.conventionalcommits.org/) specification:
```
<type>(<optional scope>): <short description in present tense>

[optional body explaining rationale and approach]

[optional footer with issue reference, e.g., Closes #12]
```

**Allowed Types**:
- `feat`: A new user-facing feature
- `fix`: A bug fix
- `docs`: Documentation only changes
- `refactor`: A code change that neither fixes a bug nor adds a feature
- `perf`: A code change that improves performance
- `test`: Adding missing tests or correcting existing tests
- `chore`: Changes to build process, dependency updates, or CI configuration

---

## Architecture & Code Guidelines

### Architecture Principles
- **Unidirectional Data Flow (UDF)**: ViewModels expose immutable `StateFlow<UiState>` collected by Compose UI.
- **Repository Pattern**: Business logic and database operations are encapsulated in repositories (`AdBlockStatsRepository`, `UserPreferencesRepository`).
- **Database Operations**: Powered by Room Database (`DownloadDatabase`, `DownloadDao`) with ACID compliance. Do not use manual JSON persistence for structured data.
- **Network & AdBlock**: Request interception uses the high-performance `DomainTrie` (O(k) domain lookups). Maintain domain matching rules in assets.
- **Media Engine**: Downloads leverage bundled `yt-dlp` and `FFmpeg` with Scoped Storage MediaStore exports to `Movies/AF YouTube` and `Music/AF YouTube`.

### Accessibility (A11y)
- Every interactive element **must** have clear `contentDescription` semantics for screen readers (TalkBack).
- Minimum touch target size is `48.dp x 48.dp`.
- Ensure color contrast ratios meet WCAG 2.1 AA (4.5:1 for normal text, 3:1 for large text and UI components).
- Refer to [docs/ACCESSIBILITY.md](docs/ACCESSIBILITY.md) for full compliance guidelines.

---

## Quality & Testing Requirements

A PR will only be merged if it meets the **100% test pass rate mandate**:

1. **Unit Tests**:
   ```bash
   ./gradlew testDebugUnitTest
   ```
   All existing and new unit tests must pass.
2. **Lint & Code Quality**:
   ```bash
   ./gradlew lintDebug
   ```
   Must produce zero errors.
3. **Physical Device Verification** (Recommended for UI & Media changes):
   Connect an Android device with USB debugging enabled:
   ```bash
   ./gradlew installDebug
   ```
   Verify changes on hardware. Refer to [DEVICE_TESTING_GUIDE.md](DEVICE_TESTING_GUIDE.md) for test scenarios.

---

## Pull Request Checklist

Before submitting your PR, confirm:
- [ ] Code compiles without warnings (`./gradlew assembleDebug`).
- [ ] All unit tests pass (`./gradlew testDebugUnitTest`).
- [ ] Lint checks pass (`./gradlew lintDebug`).
- [ ] Added unit or integration tests covering new logic.
- [ ] Updated corresponding documentation (`README.md`, `CHANGELOG.md`, etc.).
- [ ] Conventional commit messages are used.

Thank you for helping keep A/F YouTube a 10/10 application!
