-- Set once the "time is up" push for the running timer was sent; cleared when the timer (re)starts.
ALTER TABLE task ADD COLUMN timer_notified BOOLEAN NOT NULL DEFAULT FALSE;
