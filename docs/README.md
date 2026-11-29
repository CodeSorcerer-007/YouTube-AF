# A/F YouTube Documentation Index

Comprehensive technical documentation for developers, contributors, and users seeking in-depth understanding of A/F YouTube's architecture and implementation.

---

## Core Documentation

### 📐 [Architecture Overview](./ARCHITECTURE.md)
**Comprehensive technical deep-dive** into the app's design, layer architecture, state management, and dependency injection patterns.

**Key Topics**:
- Layer architecture (UI, Domain, Data)
- Module structure and responsibility boundaries
- Ad blocking pipeline (DomainTrie, UrlPatternMatcher)
- Playback state flow (Media3, WebView integration)
- Download workflow (yt-dlp, WorkManager, MediaStore)
- Testing strategy and coverage goals
- Performance optimizations and security considerations

**Audience**: Developers, contributors, technical reviewers

---

### 🌐 [Network Resilience & Offline Behavior](./NETWORK_RESILIENCE.md)
**Detailed guide** to the app's network resilience strategies, caching mechanisms, and degradation patterns.

**Key Topics**:
- Offline-first ad blocking with bundled filter lists
- ETag-based conditional filter updates
- Media playback resilience (buffering, reconnection)
- Download retry policies and partial recovery
- HTTP response cache (WebView, OkHttp)
- MediaArtworkCache implementation
- Network state monitoring and UI indicators
- Testing network resilience (automated + manual)

**Audience**: Developers, QA engineers, performance analysts

---

### 🔄 [CI/CD Pipeline](./CI_CD.md)
**Blueprint for automated workflows** using GitHub Actions for continuous integration and deployment.

**Key Topics**:
- Pull request validation (lint, unit tests, instrumented tests)
- Release build automation (signed APKs, SHA-256 hashes)
- Security scanning (dependency audit, SAST, ProGuard validation)
- Secrets management (keystore, signing credentials)
- Branch protection rules and release process
- Monitoring, notifications, and rollback strategies
- Performance optimization (Gradle cache, matrix builds)

**Audience**: DevOps engineers, maintainers, CI/CD architects

---

### ♿ [Accessibility Testing & Compliance](./ACCESSIBILITY.md)
**Comprehensive guide** to accessibility standards, testing procedures, and WCAG 2.1 AA compliance verification.

**Key Topics**:
- WCAG 2.1 Level AA compliance checklist
- Automated testing (Compose Accessibility APIs, instrumented tests)
- Manual testing protocols (TalkBack, Switch Access, Voice Access)
- Color contrast verification (all theme palettes)
- Typography and font scaling (100%-200%)
- Keyboard and D-pad navigation
- Motion and animation (respect system preferences)
- Assistive technology compatibility matrix
- Known limitations and future enhancements

**Audience**: Accessibility specialists, QA testers, UX designers

---

## Quick Reference

### Build & Verification
See [Build & Verification](../README.md#build--verification) in the main README for:
- Gradle commands (`testDebugUnitTest`, `lintDebug`, `assembleRelease`)
- Local signing setup (`local.properties` / environment variables)
- Test suite results and verification checksums

### ProGuard Rules
See [app/proguard-rules.pro](../app/proguard-rules.pro) for:
- Annotated R8/ProGuard configuration
- WebView JavaScript interface preservation
- Third-party library rules (yt-dlp, Jackson, Commons)
- Log stripping optimization

### Project Structure
```
docs/
├── README.md                   # This file
├── ARCHITECTURE.md             # System design and implementation patterns
├── NETWORK_RESILIENCE.md       # Offline behavior and caching strategies
├── CI_CD.md                    # Automated workflows and deployment
├── ACCESSIBILITY.md            # WCAG compliance and assistive tech testing
└── af-youtube-showcase.gif     # Demo showcase animation
```

---

## Contributing

For codebase and documentation contributions, please review our [Contributing Guide](../CONTRIBUTING.md) for environment setup, coding conventions, testing requirements, and PR workflows.

### Documentation Contributions

We welcome improvements to documentation! When contributing:

1. **Accuracy**: Verify claims with code references or test results
2. **Clarity**: Use plain language; explain technical jargon
3. **Completeness**: Include code examples, diagrams, or test cases
4. **Consistency**: Follow existing formatting and tone

### Reporting Issues

**Documentation Issues**:
- Unclear explanations or missing context
- Outdated information (code changed, docs didn't)
- Broken links or references
- Accessibility documentation gaps

**Template**:
```markdown
**Document**: docs/ARCHITECTURE.md
**Section**: "Dependency Injection"
**Issue**: [Description]
**Suggested Fix**: [Optional]
```

---

## Documentation Standards

### Versioning

Documentation is versioned alongside code releases:
- **Major Version** (e.g., 2.x → 3.x): Architecture changes, breaking refactors
- **Minor Version** (e.g., 2.1 → 2.2): New features, additional documentation sections
- **Patch Version** (e.g., 2.2.0 → 2.2.1): Bug fixes, clarifications

Each document footer displays:
```
Last Updated: 2025 (v2.2.0)
Maintainer: CodeSorcerer-007
License: Apache 2.0
```

### Code Examples

**Kotlin Style**:
```kotlin
// Good: Real code from the project
class AdBlockEngine(
    private val filterListManager: FilterListManager,
    private val statsRepository: AdBlockStatsRepository
) {
    fun shouldBlock(url: String, resourceType: ResourceType): Boolean {
        // Implementation
    }
}
```

**Avoid**:
```kotlin
// Bad: Pseudocode or incomplete examples
class MyClass {
    fun doSomething() { /* ... */ }
}
```

### Diagrams

Use ASCII art for simple flows:
```
Request → AdBlockEngine → DomainTrie → Decision
```

For complex diagrams, use Mermaid (future enhancement):
```mermaid
graph TD
    A[Request] --> B[AdBlockEngine]
    B --> C{Match?}
    C -->|Yes| D[Block]
    C -->|No| E[Allow]
```

---

## External Resources

### Official Guidelines
- [Android Developers](https://developer.android.com/)
- [Jetpack Compose](https://developer.android.com/jetpack/compose)
- [Material Design 3](https://m3.material.io/)
- [Kotlin Documentation](https://kotlinlang.org/docs/home.html)

### Community
- [GitHub Issues](https://github.com/CodeSorcerer-007/YouTube-AF/issues) – Bug reports and feature requests
- [GitHub Discussions](https://github.com/CodeSorcerer-007/YouTube-AF/discussions) – Q&A and community chat
- [Releases](https://github.com/CodeSorcerer-007/YouTube-AF/releases) – Download APKs and release notes

---

## License

All documentation is licensed under [Apache License 2.0](../LICENSE), same as the codebase.

---

**Last Updated**: November 2026 (v2.3.0)  
**Maintainer**: CodeSorcerer-007
