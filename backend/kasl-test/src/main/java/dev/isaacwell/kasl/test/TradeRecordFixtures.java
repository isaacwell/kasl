package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/** 거래 기록의 두 계약 테스트({@link TradeRecordContractTest}, {@link AdvertisementRecordContractTest})가 함께 쓰는 것. */
final class TradeRecordFixtures {

    private static final String HOLDS = "/api/admin/retention-holds";

    private TradeRecordFixtures() {
    }

    static TradeRecordSource source(List<TradeRecordSource> sources, String key) {
        return sources.stream()
                .filter(source -> source.key()
                        .equals(key))
                .findFirst()
                .orElseThrow(() -> new AssertionError("거래 기록 '" + key + "'이 빈으로 등록되지 않았습니다"));
    }

    /** 원래 표에서 그 글이 든 행의 수. */
    static long original(TradeRecordSource source, String text) {
        long found = 0;
        for (String table : source.tables()) {
            found += superuser().sql("SELECT count(*) FROM " + table + " t WHERE to_jsonb(t)::text LIKE :pattern")
                    .param("pattern", "%" + text + "%")
                    .query((result, rowNumber) -> result.getLong(1))
                    .single();
        }
        return found;
    }

    /** 그 기록에 90일 동안의 법적 보류를 등록한다. */
    static void hold(AdminTestClient admins, TradeRecordSource source, long id, LocalDate today) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"" + source.holdType()
                .type() + "\",\"targetId\":" + id
                + ",\"basis\":\"OTHER\",\"reason\":\"소비자 분쟁 조정이 끝나지 않음\",\"expiresOn\":\"" + today.plusDays(90)
                + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
    }

    /** 그 날의 정오(한국 시간)로 시계를 옮긴다. */
    static void moveTo(MutableClock clock, LocalDate date) {
        Instant noon = KstTime.startOfDay(date)
                .plus(Duration.ofHours(12));
        clock.advance(Duration.between(clock.instant(), noon));
    }

    static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }
}
