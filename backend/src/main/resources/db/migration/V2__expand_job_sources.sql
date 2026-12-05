INSERT INTO job_sources (code, name, provider_type, enabled, supports_auto_apply)
VALUES
    ('GREENHOUSE', 'Greenhouse', 'GREENHOUSE', TRUE, TRUE),
    ('LEVER', 'Lever', 'LEVER', TRUE, TRUE),
    ('ASHBY', 'Ashby', 'ASHBY', TRUE, FALSE),
    ('SMARTRECRUITERS', 'SmartRecruiters', 'SMARTRECRUITERS', TRUE, FALSE),
    ('WORKABLE', 'Workable', 'WORKABLE', TRUE, FALSE),
    ('ADZUNA_IN', 'Adzuna India', 'ADZUNA_IN', TRUE, FALSE),
    ('JOOBLE_IN', 'Jooble India', 'JOOBLE_IN', TRUE, FALSE),
    ('REMOTIVE', 'Remotive', 'REMOTIVE', TRUE, FALSE),
    ('NAUKRI', 'Naukri (manual import)', 'NAUKRI', TRUE, FALSE),
    ('LINKEDIN', 'LinkedIn (manual import)', 'LINKEDIN', TRUE, FALSE),
    ('CUSTOM', 'Custom (manual import)', 'CUSTOM', TRUE, FALSE),
    ('CAREER_PAGE', 'Company career page (manual import)', 'CAREER_PAGE', TRUE, FALSE)
ON CONFLICT (code) DO NOTHING;
