package com.pumpfactory.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConfig {
    public static final double DEFAULT_ASSEMBLER_RATE = 850.0;

    private static final String HOST = getEnvOrDefault("PUMP_DB_HOST", "localhost");
    private static final String PORT = getEnvOrDefault("PUMP_DB_PORT", "5432");
    private static final String DB_NAME = getEnvOrDefault("PUMP_DB_NAME", "pump_factory");
    private static final String USER = getEnvOrDefault("PUMP_DB_USER", "pump_user");
    private static final String PASSWORD = getEnvOrDefault("PUMP_DB_PASSWORD", "pump_pass");

    private DatabaseConfig() {}

    public static Connection getConnection() throws SQLException {
        String url = String.format("jdbc:postgresql://%s:%s/%s", HOST, PORT, DB_NAME);
        return DriverManager.getConnection(url, USER, PASSWORD);
    }

    private static String getEnvOrDefault(String key, String defaultVal) {
        String val = System.getenv(key);
        return (val != null && !val.trim().isEmpty()) ? val : defaultVal;
    }
}