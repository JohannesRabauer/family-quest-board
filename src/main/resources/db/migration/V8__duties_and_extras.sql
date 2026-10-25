-- Duty tasks ("Pflicht"): extras unlock only when all of today's duties are approved.
ALTER TABLE task ADD COLUMN is_primary BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE task_template ADD COLUMN is_primary BOOLEAN NOT NULL DEFAULT TRUE;
-- Tasks parents gave out so far count as duties; kids' own tasks do not.
UPDATE task SET is_primary = TRUE
 WHERE creator_id IN (SELECT id FROM app_user WHERE role = 'PARENT')
    OR template_id IS NOT NULL;

-- Which extra (catalog chore) a task came from.
ALTER TABLE task ADD COLUMN chore_id BIGINT REFERENCES chore (id) ON DELETE SET NULL;

-- Extras: what "done" looks like, an example photo, and whether a parent must say yes first.
ALTER TABLE chore ADD COLUMN description VARCHAR(2000);
ALTER TABLE chore ADD COLUMN needs_permission BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE chore ADD COLUMN photo_name VARCHAR(80);
ALTER TABLE chore ADD COLUMN photo_thumb VARCHAR(80);

-- A kid asking for an extra that needs a parent's yes.
CREATE TABLE chore_request (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    chore_id   BIGINT NOT NULL REFERENCES chore (id) ON DELETE CASCADE,
    user_id    BIGINT NOT NULL REFERENCES app_user (id),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_chore_request_user ON chore_request (user_id);
