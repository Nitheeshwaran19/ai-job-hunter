INSERT INTO job_sources (code, name, provider_type, enabled, supports_auto_apply)
VALUES
    ('JOBICY', 'Jobicy', 'JOBICY', TRUE, FALSE),
    ('HIMALAYAS', 'Himalayas', 'HIMALAYAS', TRUE, FALSE)
ON CONFLICT (code) DO NOTHING;
