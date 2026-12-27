-- M8: moderation, suspension (EC07) and account deletion (EC41).

-- EC41: a deleted account keeps its row (messages, reviews and kept articles still point at it) but
-- loses every piece of personal data; status DELETED can never log in again.
ALTER TABLE users DROP CONSTRAINT users_status_check;
ALTER TABLE users ADD CONSTRAINT users_status_check CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DELETED'));

-- Why an admin closed a report; shown in the admin queue.
ALTER TABLE reports ADD COLUMN resolution_note VARCHAR(1000);
CREATE INDEX reports_queue ON reports (status, created_at);
CREATE INDEX reports_target ON reports (target_type, target_id) WHERE status = 'OPEN';

-- REMOVE_CONTENT on a reported chat message: body and photo are erased, the bubble says "removed".
ALTER TABLE messages ADD COLUMN removed_at TIMESTAMPTZ;
