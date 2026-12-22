package de.dasshorty.recordbook.migration;

import de.dasshorty.recordbook.book.Book;
import de.dasshorty.recordbook.book.week.BookWeek;
import de.dasshorty.recordbook.book.week.day.BookDay;
import de.dasshorty.recordbook.user.User;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Runs V1 on a real PostgreSQL: on an empty database and on one shaped like the old ddl-auto=update production database. */
class FlywayMigrationTest {

    private static EmbeddedPostgres postgres;

    @BeforeAll
    static void start() throws Exception {
        postgres = EmbeddedPostgres.start();
    }

    @AfterAll
    static void stop() throws Exception {
        postgres.close();
    }

    private static DataSource newDatabase(String name) throws Exception {
        try (Connection connection = postgres.getPostgresDatabase().getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name);
        }
        return postgres.getDatabase("postgres", name);
    }

    // same settings as application.properties
    private static void migrate(DataSource dataSource) {
        Flyway.configure().dataSource(dataSource).baselineOnMigrate(true).baselineVersion("0").load().migrate();
    }

    // what ddl-auto=validate does at startup: fails if a table or column the entities need is missing
    private static void validateWithHibernate(DataSource dataSource) {
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.connection.datasource", dataSource)
                .applySetting("hibernate.hbm2ddl.auto", "validate")
                .applySetting("hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy")
                .applySetting("hibernate.implicit_naming_strategy", "org.springframework.boot.hibernate.SpringImplicitNamingStrategy")
                .build();
        new MetadataSources(registry)
                .addAnnotatedClass(User.class).addAnnotatedClass(Book.class)
                .addAnnotatedClass(BookWeek.class).addAnnotatedClass(BookDay.class)
                .buildMetadata().buildSessionFactory().close();
    }

    private static int count(DataSource dataSource, String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
             var rs = statement.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void emptyDatabaseGetsTheWholeSchemaAndMatchesTheEntities() throws Exception {
        DataSource dataSource = newDatabase("fresh");

        migrate(dataSource);

        validateWithHibernate(dataSource);
        assertEquals(1, count(dataSource, "SELECT count(*) FROM flyway_schema_history WHERE version = '1'"));
    }

    @Test
    void oldProductionDatabaseKeepsItsDataAndIsBroughtUpToDate() throws Exception {
        DataSource dataSource = newDatabase("legacy");
        UUID user = UUID.randomUUID();
        UUID day = UUID.randomUUID();

        // an older Hibernate-created schema: days has the removed "text" column but no "minutes",
        // weeks has no "locked", and the enum check lacks the later COMPANY value
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE users (id uuid NOT NULL PRIMARY KEY, enabled boolean, expired boolean, locked boolean, "
                    + "authority varchar(255) CHECK (authority IN ('TRAINEE','TRAINER','ADMINISTRATOR')), "
                    + "email varchar(255) NOT NULL UNIQUE, forename varchar(255), password varchar(255) NOT NULL, surname varchar(255), user_type varchar(255))");
            statement.execute("CREATE TABLE days (id uuid NOT NULL PRIMARY KEY, date date NOT NULL, hours int DEFAULT 0, "
                    + "presence varchar(255), presence_location varchar(255), text varchar(255))");
            statement.execute("CREATE TABLE weeks (id uuid NOT NULL PRIMARY KEY, calendar_week integer NOT NULL, year integer NOT NULL, "
                    + "signed_from_trainer_id uuid REFERENCES users, text text)");
            statement.execute("CREATE TABLE books (id uuid NOT NULL PRIMARY KEY, trainee_id uuid REFERENCES users, trainer_id uuid REFERENCES users)");
            statement.execute("CREATE TABLE books_weeks (book_id uuid NOT NULL REFERENCES books, weeks_id uuid NOT NULL REFERENCES weeks)");
            statement.execute("CREATE TABLE week_days (week_id uuid NOT NULL REFERENCES weeks, day_id uuid NOT NULL REFERENCES days)");
            statement.execute("INSERT INTO users (id, enabled, authority, email, password) VALUES ('" + user + "', true, 'TRAINER', 'old@x.de', 'hash')");
            statement.execute("INSERT INTO days (id, date, hours, text) VALUES ('" + day + "', '2026-03-02', 8, 'old day note')");
        }

        migrate(dataSource);

        validateWithHibernate(dataSource);
        assertEquals(1, count(dataSource, "SELECT count(*) FROM users WHERE email = 'old@x.de'"));
        assertEquals(1, count(dataSource, "SELECT count(*) FROM days WHERE hours = 8 AND text = 'old day note' AND minutes = 0"));

        // the outdated authority check was replaced: COMPANY is accepted now, nonsense still is not
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO users (id, authority, email, password) VALUES ('" + UUID.randomUUID() + "', 'COMPANY', 'c@x.de', 'hash')");
            assertThrows(SQLException.class, () -> statement.execute(
                    "INSERT INTO users (id, authority, email, password) VALUES ('" + UUID.randomUUID() + "', 'BOGUS', 'b@x.de', 'hash')"));
        }

        // running it again (next deploy) changes nothing
        migrate(dataSource);
    }
}
