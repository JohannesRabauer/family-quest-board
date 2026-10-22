CREATE TABLE app_user (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    email           VARCHAR(255) NOT NULL UNIQUE,
    display_name    VARCHAR(100) NOT NULL,
    avatar_url      VARCHAR(1000),
    role            VARCHAR(20)  NOT NULL,
    color           VARCHAR(20)  NOT NULL,
    locale          VARCHAR(5)   NOT NULL DEFAULT 'de',
    morning_summary BOOLEAN      NOT NULL DEFAULT TRUE,
    active          BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE task_template (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    title        VARCHAR(200) NOT NULL,
    description  VARCHAR(2000),
    assignee_id  BIGINT       NOT NULL REFERENCES app_user (id),
    creator_id   BIGINT       NOT NULL REFERENCES app_user (id),
    points       INT          NOT NULL DEFAULT 0,
    rule         VARCHAR(20)  NOT NULL,
    days_mask    INT          NOT NULL DEFAULT 0,
    day_of_month INT,
    time_of_day  TIME,
    start_date   DATE         NOT NULL,
    end_date     DATE,
    emoji        VARCHAR(16)
);

CREATE TABLE task (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_id    BIGINT REFERENCES task_template (id),
    title          VARCHAR(200) NOT NULL,
    description    VARCHAR(2000),
    assignee_id    BIGINT       NOT NULL REFERENCES app_user (id),
    creator_id     BIGINT       NOT NULL REFERENCES app_user (id),
    task_date      DATE,
    original_date  DATE,
    time_of_day    TIME,
    points         INT          NOT NULL DEFAULT 0,
    status         VARCHAR(20)  NOT NULL,
    sort_order     INT          NOT NULL DEFAULT 0,
    emoji          VARCHAR(16),
    notified       BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    completed_at   TIMESTAMP(6) WITH TIME ZONE,
    approved_by_id BIGINT REFERENCES app_user (id),
    CONSTRAINT uq_task_template_date UNIQUE (template_id, task_date)
);
CREATE INDEX ix_task_assignee_date ON task (assignee_id, task_date);

CREATE TABLE task_comment (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id    BIGINT        NOT NULL REFERENCES task (id) ON DELETE CASCADE,
    author_id  BIGINT        NOT NULL REFERENCES app_user (id),
    text       VARCHAR(2000) NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE TABLE chore (
    id     BIGINT AUTO_INCREMENT PRIMARY KEY,
    title  VARCHAR(200) NOT NULL,
    emoji  VARCHAR(16),
    points INT          NOT NULL,
    active BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE reward (
    id     BIGINT AUTO_INCREMENT PRIMARY KEY,
    title  VARCHAR(200) NOT NULL,
    emoji  VARCHAR(16),
    cost   INT          NOT NULL,
    active BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE point_entry (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT      NOT NULL REFERENCES app_user (id),
    delta         INT         NOT NULL,
    reason        VARCHAR(20) NOT NULL,
    note          VARCHAR(500),
    task_id       BIGINT REFERENCES task (id) ON DELETE SET NULL,
    reward_id     BIGINT REFERENCES reward (id),
    created_by_id BIGINT REFERENCES app_user (id),
    created_at    TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    confirmed     BOOLEAN     NOT NULL
);
CREATE INDEX ix_point_entry_user ON point_entry (user_id);

CREATE TABLE push_subscription (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT        NOT NULL REFERENCES app_user (id),
    endpoint   VARCHAR(2000) NOT NULL UNIQUE,
    p256dh     VARCHAR(200)  NOT NULL,
    auth       VARCHAR(100)  NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE TABLE app_setting (
    setting_key   VARCHAR(100) PRIMARY KEY,
    setting_value VARCHAR(2000) NOT NULL
);
