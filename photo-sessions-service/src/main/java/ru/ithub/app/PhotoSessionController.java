package ru.ithub.app;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@RestController
public class PhotoSessionController {

    private static final Logger log = LoggerFactory.getLogger(PhotoSessionController.class);
    private static final String CACHE_KEY = "photo-sessions:all";

    private static final RowMapper<PhotoSession> ROW = (rs, n) -> new PhotoSession(
            rs.getLong("id"), rs.getLong("client_id"),
            rs.getString("session_type"), rs.getString("photographer"), rs.getInt("minutes"), rs.getBoolean("paid"));

    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final RestClient people;
    private final RestClient notify;

    public PhotoSessionController(JdbcTemplate db, StringRedisTemplate redis, ObjectMapper json,
            @Value("${app.people-url}") String peopleUrl,
            @Value("${app.notify-url}") String notifyUrl) {
        this.db = db;
        this.redis = redis;
        this.json = json;
        this.people = RestClient.create(peopleUrl);
        this.notify = RestClient.create(notifyUrl);
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "photo-sessions-service");
    }

    @GetMapping("/photo-sessions")
    public ResponseEntity<List<PhotoSession>> all() throws Exception {
        String cached = redis.opsForValue().get(CACHE_KEY);
        if (cached != null) {
            List<PhotoSession> list = json.readValue(cached, new TypeReference<List<PhotoSession>>() { });
            return ResponseEntity.ok().header("X-Cache", "HIT").body(list);
        }
        List<PhotoSession> list = db.query("SELECT * FROM photo_sessions ORDER BY id", ROW);
        redis.opsForValue().set(CACHE_KEY, json.writeValueAsString(list), Duration.ofSeconds(30));
        return ResponseEntity.ok().header("X-Cache", "MISS").body(list);
    }

    @GetMapping("/photo-sessions/{id}")
    public ResponseEntity<PhotoSession> one(@PathVariable("id") long id) {
        List<PhotoSession> found = db.query("SELECT * FROM photo_sessions WHERE id = ?", ROW, id);
        if (found.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(found.get(0));
    }

    @PostMapping("/photo-sessions")
    public ResponseEntity<?> create(@RequestBody PhotoSessionInput in) {
        if (in.sessionType() == null || in.sessionType().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "sessionType обязателен"));
        }
        try {
            people.get().uri("/clients/{id}", in.clientId()).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound e) {
            return ResponseEntity.badRequest().body(Map.of("error", "клиент не найден: " + in.clientId()));
        } catch (RestClientException e) {
            log.error("Сервис clients-service недоступен: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "clients-service недоступен"));
        }
        Long id = db.queryForObject(
                "INSERT INTO photo_sessions (client_id, session_type, photographer, minutes, paid) VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class, in.clientId(), in.sessionType(), in.photographer(), in.minutes(), in.paid());
        redis.delete(CACHE_KEY);
        sendNotification("Новая запись — фотосессия #" + id + ": " + in.sessionType() + " (клиент id=" + in.clientId() + ")");
        log.info("Сохранено: фотосессия, id={}", id);
        return ResponseEntity.status(HttpStatus.CREATED).body(new PhotoSession(id, in.clientId(), in.sessionType(), in.photographer(), in.minutes(), in.paid()));
    }

    @PutMapping("/photo-sessions/{id}")
    public ResponseEntity<?> update(@PathVariable("id") long id, @RequestBody PhotoSessionInput in) {
        int rows = db.update("UPDATE photo_sessions SET client_id = ?, session_type = ?, photographer = ?, minutes = ?, paid = ? WHERE id = ?",
                in.clientId(), in.sessionType(), in.photographer(), in.minutes(), in.paid(), id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        redis.delete(CACHE_KEY);
        return ResponseEntity.ok(new PhotoSession(id, in.clientId(), in.sessionType(), in.photographer(), in.minutes(), in.paid()));
    }

    @DeleteMapping("/photo-sessions/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        int rows = db.update("DELETE FROM photo_sessions WHERE id = ?", id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        redis.delete(CACHE_KEY);
        sendNotification("Удалено: фотосессия #" + id);
        return ResponseEntity.noContent().build();
    }

    private void sendNotification(String text) {
        try {
            notify.post().uri("/notify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("message", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Уведомление не отправлено: {}", e.getMessage());
        }
    }
}
