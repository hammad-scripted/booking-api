# Performance notes

The hottest query in the API is the overlap lookup behind **availability** and **booking**:
"which booked appointments does provider X have that overlap this time window?"
(`AppointmentRepository.findBookedOverlapping`).

## Benchmark setup

* PostgreSQL 16, 1,000,001 rows in `appointment` (252 MB incl. indexes), 200 providers,
  5,000 back-to-back 30-minute slots each, 10% cancelled.
* Seed script: [`perf/seed-1m.sql`](perf/seed-1m.sql). Query: [`perf/bench.sql`](perf/bench.sql).
* `EXPLAIN (ANALYZE, BUFFERS)`, warm cache, median of 3 runs. Measured on a 4-core cloud VM.

## Results

| Setup | Plan | Pages touched | Time |
|---|---|---|---|
| No index on provider/time | Parallel Seq Scan over the whole table | 13,413 | ~36 ms |
| Only the exclusion-constraint GiST index | Bitmap Index Scan, 4,500 candidate rows | 131 | ~1.3 ms |
| Partial B-tree `(provider_id, starts_at) WHERE status='BOOKED'`, unbounded query | Index Scan | 39 (grows with history) | ~0.32 ms |
| **Same index + lower bound `starts_at >= from - 8h`** (shipped) | Index Scan, narrow range | **8 (constant)** | **~0.15 ms** |

## What made the difference

1. **Partial index.** `idx_appointment_provider_start` only contains `BOOKED` rows, so cancelled
   bookings never cost anything, and the index stays smaller than the table.
2. **A lower bound the index can use.** "Overlaps the window" is `starts_at < to AND ends_at > from`.
   Only the first half can use the index, so without help PostgreSQL walks every past booking of that
   provider. Because a service can last at most 8 hours (enforced by a `CHECK` constraint), any
   overlapping appointment must start after `from - 8h`. Adding that bound turns the lookup into a
   fixed-size range scan: the cost stays the same after 1 year or 10 years of bookings.
3. **The database owns correctness.** The `no_double_booking` exclusion constraint
   (`EXCLUDE USING gist (provider_id WITH =, tstzrange(starts_at, ends_at) WITH &&) WHERE status='BOOKED'`)
   makes double booking impossible even under concurrent requests. The integration test
   `databaseConstraintStopsRacingDoubleBookings` fires 8 parallel bookings for one slot and asserts
   exactly one wins. The API maps PostgreSQL error `23P01` to a clean `409 Conflict`.
