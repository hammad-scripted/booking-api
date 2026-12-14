-- The availability lookup (AppointmentRepository.findBookedOverlapping): booked appointments for one provider overlapping one day.
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT * FROM appointment
WHERE provider_id = (SELECT id FROM provider WHERE name = 'Perf provider 137')
  AND status = 'BOOKED'
  AND starts_at >= '2025-02-09 04:00+00'  -- from minus the 8h max service length
  AND starts_at < '2025-02-10 12:00+00' AND ends_at > '2025-02-09 12:00+00'
ORDER BY starts_at;
