package dev.isaacwell.kasl.status.internal;

import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 서버 밖 상태 확인용 주소 {@code /health} ({@code docs/environment/roles/monitoring.md} "지켜야 할 약속").
 *
 * <p>
 * Cloudflare Workers와 Caddy가 로그인 없이 부른다. 앱이 요청을 받고 DB가 답하면 200 {@code {"status":"ok"}}, DB가 답하지 않으면 503
 * {@code {"status":"down"}}이다. 누구나 볼 수 있는 주소라서 그 밖의 것(버전, 호스트 이름, 오류 내용, 구성 요소별 상태)은 넣지 않는다. Spring Boot Actuator는 쓰지
 * 않는다. 필요한 것이 이 응답 하나뿐인데 Actuator는 엔드포인트 묶음과 설정 면을 함께 들여와, 설정 한 줄로 내부 정보가 열릴 수 있기 때문이다.
 *
 * <p>
 * 응답은 캐시하지 않는다(Cloudflare가 옛 "정상"을 돌려주면 안 된다).
 */
@RestController
public class HealthController {

    /** 상태 확인 주소. */
    public static final String PATH = "/health";

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    /** DB 확인이 이 시간(초) 안에 끝나지 않으면 실패로 본다. 상태 확인이 연결을 오래 잡지 않게 한다. */
    private static final int QUERY_TIMEOUT_SECONDS = 3;

    private final JdbcTemplate jdbcTemplate;

    /**
     * @param dataSource
     *            앱의 DB 연결
     */
    public HealthController(DataSource dataSource) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
        this.jdbcTemplate.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
    }

    /**
     * 앱과 DB가 답하는지.
     */
    @GetMapping(path = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Map<String, String>> health() {
        boolean up = isDatabaseUp();
        return ResponseEntity.status(up ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .cacheControl(CacheControl.noStore())
                .body(Map.of("status", up ? "ok" : "down"));
    }

    private boolean isDatabaseUp() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return true;
        } catch (RuntimeException e) {
            // 원인은 로그에만 남기고 응답에는 넣지 않는다.
            log.warn("상태 확인: DB가 응답하지 않습니다 ({})", e.getClass()
                    .getSimpleName());
            return false;
        }
    }
}
