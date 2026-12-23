<div align="center">

# `kotlin-cli-ledger` — ToDo List & Expense Ledger CLI

**Personal ToDo & Expense Ledger CLI built with Idiomatic Kotlin, `kotlinx.serialization`, and Atomic JSON Persistence**

[![CI](https://img.shields.io/badge/CI-GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white)](./.github/workflows/ci.yml)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.10%20(JVM%2017)-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![ktlint](https://img.shields.io/badge/Code%20Style-ktlint-blue?style=flat-square)](https://pinterest.github.io/ktlint/)
[![English](https://img.shields.io/badge/Docs-English-blue?style=flat-square)](#english)
[![Português](https://img.shields.io/badge/Docs-Português-green?style=flat-square)](#português)

</div>

---

## <a id="english"></a>🇺🇸 English

### Objective
Project 1 of the **Kotlin Portfolio Track (Junior → Senior)** — focused on mastering idiomatic Kotlin syntax, strict Null Safety (zero `!!`), immutable modeling (`val`, `data class` + `.copy()`), typed outcomes (`sealed interface` + exhaustive `when`), extension functions, and local atomic JSON persistence.

### Key Features
- **First-Run Currency Onboarding:** Interactive terminal prompt to select `BRL (R$)`, `EUR (€)`, `GBP (£)`, or `USD ($)` with invalid-input retry, plus non-interactive `init --currency <CODE>` for scripts and CI.
- **Safe Currency Reconfiguration:** `config currency <CODE>` updates freely when no transactions exist, and requires `--force` once transactions are recorded (display-only, no automatic FX conversion).
- **Task Management (`task`):** Add tasks with optional `--category` (default `General`, case-insensitive) and `--due YYYY-MM-DD`, list with `--status` / `--category` / `--month`, complete with `task done <id>` (rejects double completion with `TaskAlreadyCompleted`), and remove with `task rm <id>`.
- **Transaction Management (`tx`):** Record `INCOME` / `EXPENSE` with strictly positive `BigDecimal` amounts and ISO-8601 dates, filter by `--type` / `--category` / `--month`, and remove with `tx rm <id>`. Monotonic IDs are never reused after deletion.
- **Balance Summary (`summary`):** Exact `BigDecimal` totals (Income, Expenses, Net Balance) formatted in the configured currency, filterable by `--month` and `--category`.
- **Atomic JSON Persistence:** Stores state in `~/.kotlin-cli-ledger/ledger.json` (overridable via `--data-file` or `LEDGER_DATA_FILE`) using temp-file write + atomic move, returning a typed error without overwriting corrupted files.

### Architecture & Trade-offs
```mermaid
flowchart LR
    CLI["LedgerCli (CLI Seam)"] --> OPS["LedgerOperations (Pure Domain)"]
    CLI --> ONB["OnboardingRunner (ConsoleIO)"]
    OPS --> STATE["LedgerState (Tasks + Transactions)"]
    CLI --> REPO["JsonLedgerRepository (Atomic JSON)"]
```

- **Domain Glossary & ADRs:** See [CONTEXT.md](./CONTEXT.md), [ADR-0001](./docs/adr/0001-independent-aggregates-in-single-json.md) (independent aggregates in a single atomic JSON document), and [ADR-0002](./docs/adr/0002-display-currency-onboarding-without-fx.md) (display currency onboarding without FX conversion).
- **Testing Strategy:** Behavior-focused tests across 3 seams (`LedgerCli.run` with JUnit 5 `@TempDir`, `OnboardingRunner` with MockK at the `ConsoleIO` boundary, and pure `BigDecimal.toCurrency` / `LocalDate.toFormattedDate` extension functions).

### Quick Start (Single Command)
```bash
# Run tests, ktlint, and build
./gradlew ktlintCheck test build

# Run the CLI directly
./gradlew run --args="init --currency BRL"
./gradlew run --args="tx add --type expense --amount 45.90 --category Food --desc Lunch"
./gradlew run --args="summary"
```
> On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.

---

## <a id="português"></a>🇵🇹/🇧🇷 Português

### Objetivo
Projeto 1 da **Trilha de Portfólio Kotlin (Júnior → Sênior)** — focado em dominar Kotlin idiomático, Null Safety estrita (zero `!!`), modelagem imutável (`val`, `data class` + `.copy()`), retornos tipados (`sealed interface` + `when` exaustivo), *extension functions* e persistência local atômica em JSON.

### Funcionalidades
- **Onboarding Inicial de Moeda:** Tela interativa no terminal para escolher `BRL (R$)`, `EUR (€)`, `GBP (£)` ou `USD ($)` com *retry* em entrada inválida, além de suporte não-interativo via `init --currency <CODE>` para scripts e CI.
- **Reconfiguração Segura de Moeda:** `config currency <CODE>` altera livremente sem transações; após registrar transações, exige `--force` (apenas exibição, sem conversão cambial).
- **Gestão de Tarefas (`task`):** Adicione tarefas com `--category` (padrão `General`, *case-insensitive*) e `--due YYYY-MM-DD`, liste filtrando por `--status` / `--category` / `--month`, conclua com `task done <id>` (retorna erro tipado `TaskAlreadyCompleted` se já concluída) e remova com `task rm <id>`.
- **Gestão Financeira (`tx`):** Registre `INCOME` / `EXPENSE` com `BigDecimal > 0` e datas ISO-8601, filtre por `--type` / `--category` / `--month` e remova com `tx rm <id>`. IDs monotônicos nunca são reutilizados.
- **Resumo de Saldo (`summary`):** Totais exatos em `BigDecimal` (Entradas, Saídas e Saldo Líquido) na moeda configurada, filtráveis por `--month` e `--category`.
- **Persistência JSON Atômica:** Grava em `~/.kotlin-cli-ledger/ledger.json` (configurável via `--data-file` ou `LEDGER_DATA_FILE`) via arquivo temporário + `ATOMIC_MOVE`, protegendo arquivos corrompidos contra sobrescrita.

### Como Rodar (Comando Único)
```bash
# Rodar lint, testes e build completo
./gradlew ktlintCheck test build

# Executar comandos na CLI
./gradlew run --args="init --currency BRL"
./gradlew run --args="task add 'Estudar Kotlin' --category Estudos --due 2026-12-30"
./gradlew run --args="summary"
```
> No Windows PowerShell, utilize `.\gradlew.bat` no lugar de `./gradlew`.
