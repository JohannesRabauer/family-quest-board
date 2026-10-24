-- Points are valid only on the day they were credited (or spent).
ALTER TABLE point_entry ADD COLUMN valid_on DATE;
UPDATE point_entry SET valid_on = CAST(created_at AS DATE);
ALTER TABLE point_entry ALTER COLUMN valid_on SET NOT NULL;
CREATE INDEX ix_point_entry_user_day ON point_entry (user_id, valid_on);

-- Who did what to a task, and when (shown in the task's history dialog).
CREATE TABLE task_event (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id    BIGINT       NOT NULL REFERENCES task (id) ON DELETE CASCADE,
    actor_id   BIGINT       REFERENCES app_user (id),
    type       VARCHAR(30)  NOT NULL,
    detail     VARCHAR(500),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_task_event_task ON task_event (task_id, created_at);
