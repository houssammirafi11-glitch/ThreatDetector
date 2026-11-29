package com.insider.db;

import com.insider.model.UserActivity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class DatabaseManager {

    private final String jdbcUrl;

    public DatabaseManager() {
        this("data/threat_detector.db");
    }

    public DatabaseManager(String dbFilePath) {
        try {
            Path p = Paths.get(dbFilePath);
            if (p.getParent() != null) {
                Files.createDirectories(p.getParent());
            }
        } catch (Exception ignored) {
        }
        this.jdbcUrl = "jdbc:sqlite:" + dbFilePath;
        initDatabase();
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    private void initDatabase() {
        String createSql = """
            CREATE TABLE IF NOT EXISTS user_activities (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                employee_id TEXT NOT NULL,
                action_type TEXT NOT NULL,
                data_volume_mb REAL NOT NULL,
                timestamp TEXT NOT NULL
            )
            """;

        try (Connection conn = connect(); Statement st = conn.createStatement()) {
            st.execute(createSql);

            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) AS cnt FROM user_activities")) {
                if (rs.next() && rs.getInt("cnt") == 0) {
                    seedFictionalCompanyData(conn);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize SQLite database: " + e.getMessage(), e);
        }
    }

    private void seedFictionalCompanyData(Connection conn) throws SQLException {
        LocalDateTime dayMinus4 = LocalDateTime.now().minusDays(4).withSecond(0).withNano(0);
        LocalDateTime dayMinus3 = LocalDateTime.now().minusDays(3).withSecond(0).withNano(0);
        LocalDateTime dayMinus2 = LocalDateTime.now().minusDays(2).withSecond(0).withNano(0);
        LocalDateTime dayMinus1 = LocalDateTime.now().minusDays(1).withSecond(0).withNano(0);
        LocalDateTime today = LocalDateTime.now().withSecond(0).withNano(0);

        List<UserActivity> seed = List.of(
            new UserActivity("EMP101", "LOGIN", 0.0, dayMinus4.withHour(9).withMinute(5)),
            new UserActivity("EMP101", "FILE_COPY", 11.5, dayMinus4.withHour(10).withMinute(20)),
            new UserActivity("EMP101", "LOGIN", 0.0, dayMinus3.withHour(8).withMinute(55)),
            new UserActivity("EMP101", "FILE_COPY", 14.0, dayMinus3.withHour(10).withMinute(45)),
            new UserActivity("EMP101", "FILE_COPY", 13.0, dayMinus2.withHour(9).withMinute(40)),
            new UserActivity("EMP101", "FILE_COPY", 16.5, dayMinus1.withHour(10).withMinute(10)),

            new UserActivity("EMP102", "LOGIN", 0.0, dayMinus4.withHour(9).withMinute(15)),
            new UserActivity("EMP102", "FILE_COPY", 22.0, dayMinus4.withHour(14).withMinute(10)),
            new UserActivity("EMP102", "SENSITIVE_ACCESS", 8.0, dayMinus3.withHour(11).withMinute(30)),
            new UserActivity("EMP102", "FILE_COPY", 26.5, dayMinus2.withHour(15).withMinute(0)),
            new UserActivity("EMP102", "FILE_COPY", 19.0, dayMinus1.withHour(13).withMinute(20)),

            new UserActivity("EMP103", "LOGIN", 0.0, dayMinus3.withHour(10).withMinute(0)),
            new UserActivity("EMP103", "FILE_COPY", 15.0, dayMinus2.withHour(14).withMinute(25)),
            new UserActivity("EMP103", "FILE_COPY", 18.5, dayMinus1.withHour(15).withMinute(15)),

            new UserActivity("EMP104", "LOGIN", 0.0, dayMinus2.withHour(9).withMinute(30)),
            new UserActivity("EMP104", "FILE_COPY", 20.0, dayMinus2.withHour(11).withMinute(0)),
            new UserActivity("EMP104", "FILE_COPY", 480.0, dayMinus1.withHour(2).withMinute(15)),
            new UserActivity("EMP104", "SENSITIVE_ACCESS", 620.0, today.withHour(3).withMinute(5))
        );

        for (UserActivity act : seed) {
            insertActivity(conn, act);
        }
    }

    public void insertActivity(UserActivity activity) {
        if (activity == null) {
            return;
        }
        try (Connection conn = connect()) {
            insertActivity(conn, activity);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to insert activity into SQLite: " + e.getMessage(), e);
        }
    }

    private void insertActivity(Connection conn, UserActivity activity) throws SQLException {
        String sql = "INSERT INTO user_activities (employee_id, action_type, data_volume_mb, timestamp) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, activity.getEmployeeId());
            ps.setString(2, activity.getActionType());
            ps.setDouble(3, activity.getDataVolumeMb());
            ps.setString(4, activity.getTimestamp().toString());
            ps.executeUpdate();
        }
    }

    public List<UserActivity> loadAllActivities() {
        List<UserActivity> result = new ArrayList<>();
        String sql = "SELECT employee_id, action_type, data_volume_mb, timestamp FROM user_activities ORDER BY id ASC";
        try (Connection conn = connect();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                String empId = rs.getString("employee_id");
                String action = rs.getString("action_type");
                double volume = rs.getDouble("data_volume_mb");
                LocalDateTime ts = LocalDateTime.parse(rs.getString("timestamp"));
                result.add(new UserActivity(empId, action, volume, ts));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load activities from SQLite: " + e.getMessage(), e);
        }
        return result;
    }
}