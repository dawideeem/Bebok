package com.socialapp.config;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NotificationMigrationTest {
    @Test
    void upgradesLegacyConstraintAndPreservesExistingNotifications() throws Exception {
        var url = "jdbc:h2:mem:notification-migration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        verifyMigration(url, "sa", "", null);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_DATABASE_URL", matches = ".+")
    void upgradesLegacyPostgresConstraint() throws Exception {
        var url = System.getenv("MIGRATION_TEST_DATABASE_URL");
        var user = System.getenv("MIGRATION_TEST_DATABASE_USER");
        var password = System.getenv("MIGRATION_TEST_DATABASE_PASSWORD");
        var schema = "migration_test_" + UUID.randomUUID().toString().replace("-", "");
        verifyMigration(url, user, password, schema);
    }

    private void verifyMigration(String url, String user, String password, String schema) throws Exception {
        try (var connection = DriverManager.getConnection(url, user, password);
             var statement = connection.createStatement()) {
            if (schema != null) {
                statement.execute("CREATE SCHEMA " + schema);
                statement.execute("SET search_path TO " + schema);
            }
            try {
                statement.execute("CREATE TABLE user_notifications (type VARCHAR(50) NOT NULL, "
                        + "CONSTRAINT user_notifications_type_check CHECK (type IN ('NEW_MESSAGE', 'NEW_POST')))");
                statement.execute("INSERT INTO user_notifications (type) VALUES ('NEW_MESSAGE')");
                statement.execute("CREATE TABLE group_change_proposals (type VARCHAR(20) NOT NULL, "
                        + "CONSTRAINT group_change_proposals_type_check "
                        + "CHECK (type IN ('NICKNAME', 'GROUP_NAME', 'GROUP_PHOTO', 'CROWN_TITLE')))");
                statement.execute("INSERT INTO group_change_proposals (type) VALUES ('NICKNAME')");
                statement.execute("CREATE TABLE chat_messages (id BIGINT PRIMARY KEY)");
                statement.execute("INSERT INTO chat_messages (id) VALUES (1), (2)");
                assertThrows(SQLException.class,
                        () -> statement.execute("INSERT INTO group_change_proposals (type) VALUES ('YELLOW_CARD')"));
                assertThrows(SQLException.class,
                        () -> statement.execute("INSERT INTO user_notifications (type) VALUES ('CROWN_TRANSFERRED')"));

                var configuration = Flyway.configure().dataSource(url, user, password)
                        .baselineOnMigrate(true).baselineVersion("0");
                if (schema != null) {
                    configuration.schemas(schema).defaultSchema(schema);
                }
                var flyway = configuration.load();
                flyway.migrate();
                flyway.migrate();

                statement.execute("INSERT INTO user_notifications (type, message_id, post_id) "
                        + "VALUES ('CROWN_TRANSFERRED', 10, 42)");
                statement.execute("INSERT INTO user_notifications (type, post_id) VALUES ('POST_LIKED', 42)");
                statement.execute("INSERT INTO user_notifications (type, post_id) VALUES ('COMMENT_LIKED', 42)");
                statement.execute("INSERT INTO user_notifications (type, event_id) VALUES ('EVENT_INVITATION', 7)");
                assertThrows(SQLException.class,
                        () -> statement.execute("INSERT INTO user_notifications (type) VALUES ('INVALID')"));
                statement.execute("INSERT INTO group_change_proposals (type) VALUES ('YELLOW_CARD')");
                statement.execute("UPDATE chat_messages SET reply_to_id = 1 WHERE id = 2");
                statement.execute("DELETE FROM chat_messages WHERE id = 1");
                try (var result = statement.executeQuery("SELECT reply_to_id FROM chat_messages WHERE id = 2")) {
                    result.next();
                    assertEquals(null, result.getObject(1));
                }
                assertThrows(SQLException.class,
                        () -> statement.execute("INSERT INTO group_change_proposals (type) VALUES ('INVALID')"));
                try (var result = statement.executeQuery("SELECT COUNT(*) FROM group_change_proposals")) {
                    result.next();
                    assertEquals(2, result.getInt(1));
                }
                try (var result = statement.executeQuery("SELECT COUNT(*) FROM user_notifications")) {
                    result.next();
                    assertEquals(5, result.getInt(1));
                }
                try (var result = statement.executeQuery(
                        "SELECT post_id FROM user_notifications WHERE type = 'CROWN_TRANSFERRED'")) {
                    result.next();
                    assertEquals(42, result.getLong(1));
                }
            } finally {
                if (schema != null) {
                    statement.execute("DROP SCHEMA " + schema + " CASCADE");
                }
            }
        }
    }
}
