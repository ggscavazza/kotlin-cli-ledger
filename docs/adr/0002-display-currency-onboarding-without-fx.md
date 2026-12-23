# Display Currency Onboarding Without Automatic FX Conversion

**Status**: accepted

We decided to configure a single display currency (`BRL`, `EUR`, `GBP`, or `USD`) via first-run interactive onboarding (with non-interactive `init --currency` or `--currency` fallback for scripts and CI) and require `--force` to change the currency once transactions already exist. Switching currencies updates formatting only and does not perform automatic FX conversion, which is intentionally deferred to Project 3 (`kotlin-async-market-aggregator`).
