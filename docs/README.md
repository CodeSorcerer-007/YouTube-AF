# A/F YouTube Documentation

Technical documentation for **A/F YouTube**:

- **[Architecture Overview](ARCHITECTURE.md)** — Module layout, four-layer ad/sponsor filtering, Media3 playback bridge, Room + WorkManager download pipeline, and security model.
- **[Network Resilience](NETWORK_RESILIENCE.md)** — Bundled offline filters, ETag/304 conditional updates, playback resume state, and download extractor retry/cleanup.
- **[Accessibility Guide](ACCESSIBILITY.md)** — Compose semantic roles, live regions, light/dark polarity contrast tokens, and testing scope.
- **[CI/CD Pipeline](CI_CD.md)** — GitHub Actions workflows (`.github/workflows/pr_checks.yml`, `security.yml`, `release.yml`) and release signing secrets.

See the root [README.md](../README.md) for build commands and [CONTRIBUTING.md](../CONTRIBUTING.md) for development guidelines.
