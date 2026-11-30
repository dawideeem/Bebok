ALTER TABLE IF EXISTS user_notifications DROP CONSTRAINT IF EXISTS user_notifications_type_check;
ALTER TABLE IF EXISTS user_notifications ADD CONSTRAINT user_notifications_type_check
    CHECK (type IN ('NEW_USER_JOINED', 'FRIEND_REQUEST', 'NEW_MESSAGE', 'NEW_POST', 'NEW_COMMENT',
                    'CROWN_TRANSFERRED', 'POST_LIKED', 'COMMENT_LIKED'));
