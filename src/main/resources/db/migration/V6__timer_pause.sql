-- The timer is its own control now (start, pause, reset), no longer tied to the task's column.
-- Seconds already used up while the timer is paused; started_at is set only while it runs.
ALTER TABLE task ADD COLUMN timer_elapsed_seconds INT NOT NULL DEFAULT 0;
-- Timers were started automatically with the task before; start them all fresh and stopped.
UPDATE task SET started_at = NULL, timer_notified = FALSE;
