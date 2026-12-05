ALTER TABLE users ADD COLUMN password_hash VARCHAR(100);

ALTER TABLE jobs DROP CONSTRAINT IF EXISTS jobs_dedup_key_key;
ALTER TABLE jobs ADD COLUMN imported_by_user_id BIGINT REFERENCES users(id) ON DELETE CASCADE;
CREATE INDEX idx_jobs_imported_by_user_id ON jobs(imported_by_user_id);

UPDATE jobs
SET imported_by_user_id = (SELECT id FROM users WHERE email = 'local.candidate@example.com')
WHERE source_id IN (SELECT id FROM job_sources WHERE code IN ('NAUKRI', 'LINKEDIN', 'CUSTOM', 'CAREER_PAGE'));

CREATE UNIQUE INDEX uq_public_jobs_dedup_key
    ON jobs(dedup_key) WHERE imported_by_user_id IS NULL;
CREATE UNIQUE INDEX uq_user_jobs_dedup_key
    ON jobs(imported_by_user_id, dedup_key) WHERE imported_by_user_id IS NOT NULL;

UPDATE jobs
SET status = 'DISCOVERED'
WHERE status IN (
    'ANALYZED', 'MATCHED', 'SHORTLISTED', 'TAILORED', 'AUTO_APPLY_PENDING',
    'APPLYING', 'REVIEW', 'SKIPPED', 'NEEDS_USER_INPUT', 'READY_TO_APPLY',
    'MANUAL_REQUIRED', 'FAILED'
);

CREATE TABLE job_match_results (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_id BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    match_score INT NOT NULL,
    matched_skills_json TEXT,
    missing_skills_json TEXT,
    match_explanation TEXT,
    mandatory_satisfied BOOLEAN,
    decision VARCHAR(40) NOT NULL,
    matching_status VARCHAR(40) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_job_match UNIQUE (user_id, job_id)
);

CREATE INDEX idx_job_match_results_user_score
    ON job_match_results(user_id, match_score DESC);
