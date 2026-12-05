CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    full_name VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE resumes (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    raw_text TEXT NOT NULL,
    analysis_json TEXT,
    is_master BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE candidate_profiles (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    headline VARCHAR(255),
    summary TEXT,
    years_of_experience NUMERIC(4,1),
    current_location VARCHAR(255),
    preferred_locations TEXT,
    remote_preference VARCHAR(50),
    notice_period_days INT,
    current_compensation VARCHAR(120),
    expected_compensation VARCHAR(120),
    work_authorization VARCHAR(120),
    sponsorship_required BOOLEAN,
    relocation_willing BOOLEAN,
    structured_json TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE skills (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(120) NOT NULL UNIQUE,
    category VARCHAR(80)
);

CREATE TABLE candidate_skills (
    id BIGSERIAL PRIMARY KEY,
    candidate_profile_id BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    skill_id BIGINT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    years_experience NUMERIC(4,1),
    proficiency_level VARCHAR(50),
    CONSTRAINT uq_candidate_skill UNIQUE (candidate_profile_id, skill_id)
);

CREATE TABLE search_preferences (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    target_roles TEXT,
    required_skills TEXT,
    preferred_locations TEXT,
    work_modes TEXT,
    min_experience_years NUMERIC(4,1),
    max_experience_years NUMERIC(4,1),
    auto_apply_min_score INT NOT NULL DEFAULT 85,
    review_min_score INT NOT NULL DEFAULT 70,
    weight_skills INT NOT NULL DEFAULT 45,
    weight_experience INT NOT NULL DEFAULT 25,
    weight_role INT NOT NULL DEFAULT 10,
    weight_location INT NOT NULL DEFAULT 10,
    weight_education_domain INT NOT NULL DEFAULT 10,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE job_sources (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    provider_type VARCHAR(64) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    supports_auto_apply BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE jobs (
    id BIGSERIAL PRIMARY KEY,
    source_id BIGINT NOT NULL REFERENCES job_sources(id),
    external_id VARCHAR(255) NOT NULL,
    dedup_key VARCHAR(255) NOT NULL UNIQUE,
    title VARCHAR(255) NOT NULL,
    company VARCHAR(255) NOT NULL,
    location VARCHAR(255),
    work_mode VARCHAR(50),
    compensation_text VARCHAR(255),
    apply_url TEXT NOT NULL,
    description_text TEXT NOT NULL,
    requirements_json TEXT,
    match_score INT,
    matched_skills_json TEXT,
    missing_skills_json TEXT,
    match_explanation TEXT,
    mandatory_satisfied BOOLEAN,
    status VARCHAR(40) NOT NULL DEFAULT 'DISCOVERED',
    published_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    discovered_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_job_source_external UNIQUE (source_id, external_id)
);

CREATE INDEX idx_jobs_status ON jobs(status);
CREATE INDEX idx_jobs_match_score ON jobs(match_score DESC);
CREATE INDEX idx_jobs_discovered_at ON jobs(discovered_at DESC);

CREATE TABLE applications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_id BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    resume_id BIGINT REFERENCES resumes(id),
    status VARCHAR(40) NOT NULL,
    tailored_resume_text TEXT,
    cover_letter_text TEXT,
    tailoring_notes_json TEXT,
    missing_answers_json TEXT,
    external_submission_ref VARCHAR(255),
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    applied_at TIMESTAMPTZ,
    CONSTRAINT uq_user_job_application UNIQUE (user_id, job_id)
);

CREATE TABLE application_events (
    id BIGSERIAL PRIMARY KEY,
    application_id BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    from_status VARCHAR(40),
    to_status VARCHAR(40) NOT NULL,
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO users (email, full_name)
VALUES ('local.candidate@example.com', 'Candidate User')
ON CONFLICT (email) DO NOTHING;

INSERT INTO job_sources (code, name, provider_type, enabled, supports_auto_apply)
VALUES
    ('GREENHOUSE', 'Greenhouse Job Board', 'GREENHOUSE', TRUE, TRUE),
    ('LEVER', 'Lever Postings', 'LEVER', TRUE, TRUE),
    ('ADZUNA', 'Adzuna Jobs API', 'ADZUNA', TRUE, FALSE)
ON CONFLICT (code) DO NOTHING;
