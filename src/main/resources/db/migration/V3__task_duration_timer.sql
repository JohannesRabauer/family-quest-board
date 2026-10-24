-- Optional length of a task in minutes, and when it was started (drives the countdown).
ALTER TABLE task ADD COLUMN duration_minutes INT;
ALTER TABLE task ADD COLUMN started_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE task_template ADD COLUMN duration_minutes INT;
ALTER TABLE chore ADD COLUMN duration_minutes INT;

-- More starter tasks for the catalog, each with a length.
INSERT INTO chore (title, emoji, points, duration_minutes) VALUES
    ('Gitarre spielen', '🎸', 10, 15),
    ('Lernen', '📚', 15, 30),
    ('10-Finger-Schreiben üben', '⌨️', 10, 10);
