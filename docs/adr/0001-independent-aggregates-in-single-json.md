# Independent Aggregates in a Single JSON Document

**Status**: accepted

We decided to store `Task` and `Transaction` as two independent collections inside a single `LedgerState` JSON document rather than modeling a unified polymorphic `LedgerItem` hierarchy or splitting them into separate files. Keeping the aggregates separate avoids nullable monetary fields on tasks, while keeping both inside one document preserves atomic single-file persistence and simple user backups.
