package com.jobhunter.health;

import java.sql.Connection;
import java.time.Instant;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private final DataSource dataSource;

    public HealthController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> checkHealth() {
        try (Connection conn = dataSource.getConnection();
             var stmt = conn.createStatement();
             var rs = stmt.executeQuery("SELECT 1")) {

            boolean dbUp = rs.next() && rs.getInt(1) == 1;
            if (!dbUp) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                        "status", "DEGRADED",
                        "backend", "UP",
                        "database", "DOWN",
                        "timestamp", Instant.now().toString()
                ));
            }

            return ResponseEntity.ok(Map.of(
                    "status", "UP",
                    "backend", "UP",
                    "database", "UP",
                    "timestamp", Instant.now().toString()
            ));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "status", "DOWN",
                    "backend", "UP",
                    "database", "DOWN",
                    "error", ex.getMessage(),
                    "timestamp", Instant.now().toString()
            ));
        }
    }
}
