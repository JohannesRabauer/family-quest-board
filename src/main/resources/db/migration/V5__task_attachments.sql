-- Photos on tasks. The image files live in the uploads folder next to the database.
CREATE TABLE task_attachment (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id      BIGINT       NOT NULL REFERENCES task (id) ON DELETE CASCADE,
    uploader_id  BIGINT       NOT NULL REFERENCES app_user (id),
    file_name    VARCHAR(200) NOT NULL,
    content_type VARCHAR(50)  NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    stored_name  VARCHAR(80)  NOT NULL,
    thumb_name   VARCHAR(80),
    created_at   TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_task_attachment_task ON task_attachment (task_id);
