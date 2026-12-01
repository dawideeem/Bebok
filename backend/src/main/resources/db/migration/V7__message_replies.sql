ALTER TABLE IF EXISTS chat_messages ADD COLUMN IF NOT EXISTS reply_to_id BIGINT;
ALTER TABLE IF EXISTS chat_messages ADD CONSTRAINT chat_messages_reply_to_fk
    FOREIGN KEY (reply_to_id) REFERENCES chat_messages(id) ON DELETE SET NULL;
