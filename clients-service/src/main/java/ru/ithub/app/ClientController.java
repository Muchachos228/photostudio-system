package ru.ithub.app;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ClientController {

    private static final Logger log = LoggerFactory.getLogger(ClientController.class);

    private static final RowMapper<Client> ROW = (rs, n) -> new Client(
            rs.getLong("id"), rs.getString("full_name"), rs.getString("phone"));

    private final JdbcTemplate db;

    public ClientController(JdbcTemplate db) {
        this.db = db;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "clients-service");
    }

    @GetMapping("/clients")
    public List<Client> all() {
        return db.query("SELECT * FROM clients ORDER BY id", ROW);
    }

    @GetMapping("/clients/{id}")
    public ResponseEntity<Client> one(@PathVariable("id") long id) {
        List<Client> found = db.query("SELECT * FROM clients WHERE id = ?", ROW, id);
        if (found.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(found.get(0));
    }

    @PostMapping("/clients")
    public ResponseEntity<?> create(@RequestBody ClientInput in) {
        if (in.fullName() == null || in.fullName().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "fullName обязателен"));
        }
        Long id = db.queryForObject(
                "INSERT INTO clients (full_name, phone) VALUES (?, ?) RETURNING id",
                Long.class, in.fullName(), in.phone());
        log.info("Сохранено: клиент, id={}", id);
        return ResponseEntity.status(HttpStatus.CREATED).body(new Client(id, in.fullName(), in.phone()));
    }

    @PutMapping("/clients/{id}")
    public ResponseEntity<?> update(@PathVariable("id") long id, @RequestBody ClientInput in) {
        int rows = db.update("UPDATE clients SET full_name = ?, phone = ? WHERE id = ?",
                in.fullName(), in.phone(), id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(new Client(id, in.fullName(), in.phone()));
    }

    @DeleteMapping("/clients/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        int rows = db.update("DELETE FROM clients WHERE id = ?", id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        log.info("Удалено: клиент, id={}", id);
        return ResponseEntity.noContent().build();
    }
}
