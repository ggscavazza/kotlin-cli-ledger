# Kotlin CLI Ledger

Personal terminal workspace for managing daily tasks and personal financial transactions with a configured display currency.

## Language

**Ledger**:
A personal workspace holding a user's display currency preference, tasks, and financial transactions.
_Avoid_: Wallet, database, account

**Currency**:
The single display currency configured for a ledger (`BRL`, `EUR`, `GBP`, or `USD`).
_Avoid_: FX rate, money format

**Onboarding**:
The first-run currency selection step required before a ledger records or displays monetary values.
_Avoid_: Setup wizard, registration

**Task**:
A personal to-do item with a title, category, status (`PENDING` or `DONE`), creation date, optional due date, and optional completion date.
_Avoid_: Ticket, issue, reminder

**Transaction**:
A recorded financial movement of a strictly positive amount categorized as `INCOME` or `EXPENSE` on a calendar date.
_Avoid_: Entry, record, payment

**Category**:
A free-form, case-insensitive label (defaulting to `General`) used to group tasks or transactions.
_Avoid_: Tag, bucket, folder

**Balance Summary**:
Aggregated totals of income, expenses, and net balance (`income - expenses`), optionally filtered by calendar month or category.
_Avoid_: Report, statement, dashboard

**Command Result**:
A typed outcome of executing a CLI command, separating successful output from domain, validation, or I/O failures.
_Avoid_: Response, exit code
