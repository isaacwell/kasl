package org.example.demo.partnervisit;

import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.InboundMessage;
import dev.isaacwell.kasl.retention.RetentionTables;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.sql.Timestamp;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 제휴사의 서버가 보내는 방문 접수를 저장한다.
 *
 * <p>
 * 이 메소드가 실행될 때는 서명과 시각을 확인했고 처음 받은 이벤트다. 여기서 저장한 것과 이벤트의 기록이 한 트랜잭션이므로, 실패하면 함께 취소되고 제휴사가 다시 보낼 때 처리한다.
 */
@RestController
class PartnerVisitController {

    /** 외부 서버가 호출하는 주소는 {@code /api/inbound/} 아래에만 둔다. */
    static final String PATH = "/api/inbound/partner-visits";

    /** 방문 접수의 테이블. */
    static final String TABLE = "site.partner_visit";

    private final JdbcClient jdbcClient;

    PartnerVisitController(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 제휴사는 접수마다 한 번 보낸다. 한꺼번에 몰리는 시간을 생각해 1분 120회로 정했다. */
    @InboundCall(caller = "partner", verifier = PartnerVisitVerifier.class, limit = 120, maxBodyKb = 4)
    @PostMapping(PATH)
    void receive(InboundMessage message) {
        PartnerVisit visit = message.json(PartnerVisit.class);
        jdbcClient.sql(
                "INSERT INTO site.partner_visit (place, visitors, received_at) VALUES (:place, :visitors, :receivedAt)")
                .param("place", visit.place()
                        .name())
                .param("visitors", visit.visitors())
                .param("receivedAt", Timestamp.from(message.receivedAt()))
                .update();
    }

    /** 방문한 장소. */
    enum Place {
        MAIN_HALL, ANNEX
    }

    /**
     * 접수 하나. 사람을 알아볼 수 있는 값은 받지 않는다.
     *
     * @param place
     *            방문한 장소
     * @param visitors
     *            사람 수
     */
    record PartnerVisit(@NotNull Place place, @NotNull @Min(1) @Max(1000) Integer visitors) {
    }

    /** 테이블의 보류 선언. */
    @Configuration(proxyBeanMethods = false)
    static class Tables {

        @Bean
        RetentionTables partnerVisitTables() {
            return RetentionTables.notHeld("장소와 사람 수만 있다. 누가 방문했는지 남기지 않는다", TABLE);
        }
    }
}
