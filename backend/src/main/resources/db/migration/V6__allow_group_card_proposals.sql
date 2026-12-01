ALTER TABLE IF EXISTS group_change_proposals DROP CONSTRAINT IF EXISTS group_change_proposals_type_check;
ALTER TABLE IF EXISTS group_change_proposals ADD CONSTRAINT group_change_proposals_type_check
    CHECK (type IN ('NICKNAME', 'GROUP_NAME', 'GROUP_PHOTO', 'CROWN_TITLE', 'YELLOW_CARD'));
