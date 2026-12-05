CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX idx_jobs_title_trgm ON jobs USING GIN (LOWER(title) gin_trgm_ops);
CREATE INDEX idx_jobs_company_trgm ON jobs USING GIN (LOWER(company) gin_trgm_ops);
CREATE INDEX idx_jobs_location_trgm ON jobs USING GIN (LOWER(location) gin_trgm_ops);
