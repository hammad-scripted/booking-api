-- Seeds ~1,000,000 appointments (200 providers x 5,000 back-to-back 30-minute slots)
-- for the index benchmark in docs/PERFORMANCE.md. Run against a throwaway database.
INSERT INTO provider (name, title)
SELECT 'Perf provider ' || g, 'Benchmark' FROM generate_series(1, 200) g;

INSERT INTO app_user (email, password_hash, full_name, role)
VALUES ('perf@example.com', 'x', 'Perf Customer', 'CUSTOMER')
ON CONFLICT (email) DO NOTHING;

INSERT INTO appointment (customer_id, provider_id, service_id, starts_at, ends_at, status)
SELECT u.id, p.id, 1,
       timestamptz '2025-01-01 03:30+00' + (s * interval '30 minutes'),
       timestamptz '2025-01-01 04:00+00' + (s * interval '30 minutes'),
       CASE WHEN s % 10 = 0 THEN 'CANCELLED' ELSE 'BOOKED' END
FROM provider p
CROSS JOIN generate_series(0, 4999) s
CROSS JOIN (SELECT id FROM app_user WHERE email = 'perf@example.com') u
WHERE p.title = 'Benchmark';

ANALYZE appointment;
