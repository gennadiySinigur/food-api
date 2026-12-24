package com.gennadiysinigur.foodapi;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One throwaway PostgreSQL container for all tests, of the version production
 * runs. Flyway builds its schema, as it does in production.
 */
public interface TestDatabase {
    @ServiceConnection
    PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
}
