package com.socialapp.chat;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class GroupConversationSchemaMigration implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public GroupConversationSchemaMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("ALTER TABLE conversations DROP CONSTRAINT IF EXISTS uk_conversation_pair");
    }
}
