package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.sales.internal.TradeRecordRepository;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 분리 보관한 거래 기록의 화면 API: 찾기, 열기, 권한, 열람 기록. */
@KaslIntegrationTest(classes = TestApplication.class, properties = {SellingSite.KINDS, SellingSite.BUYERS,
        SellingSite.RECURRING, SellingSite.HOSTING})
class TradeRecordApiTest {

    private static final String PATH = "/api/admin/trade-records";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private TradeRecordRepository repository;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    private void createRecord(long sourceId, @Nullable String name, String reference) {
        repository.insert("test-order", SeparatedTradeRecord.builder(sourceId, Set.of(TradeRecordKind.CONTRACT,
                TradeRecordKind.PAYMENT_AND_SUPPLY), reference, Instant.parse("2025-12-30T15:30:00Z"))
                .name(name)
                .email("buyer@example.org")
                .phone("010-0000-0000")
                .fields(List.of(new RetainedField("kasl.sales.record.field.address", "달력 2부")))
                .build(),
                LocalDate.parse("2031-01-01"), Instant.parse("2026-01-01T00:00:00Z"));
    }

    private static List<String> accessed() {
        return TestArticles.db()
                .sql("""
                        SELECT target_type || ' ' || subject_ref FROM kasl_audit.audit_log
                         WHERE target_type = 'trade-records' ORDER BY id
                        """)
                .query((result, rowNumber) -> result.getString(1))
                .list();
    }

    @Test
    @DisplayName("개인정보 이용·제공 내역 통지 화면의 수에 탈퇴한 구매자의 분리 보관한 거래 기록도 센다")
    void usageNoticeCounts_separatedRecords_areCounted() {
        // Given
        createRecord(1, "김구매", "T-1");
        createRecord(2, "이구매", "T-2");
        AdminBrowser admin = admins.loginAsSuperAdmin();

        // When
        JsonNode form = admin.json(admin.get("/api/admin/usage-notices/form"));

        // Then
        assertThat(form.get("counts")
                .valueStream()
                .filter(count -> count.get("type")
                        .asString()
                        .equals("trade-record"))
                .map(count -> count.get("label")
                        .asString() + " "
                        + count.get("count")
                                .asLong()))
                .containsExactly("분리 보관한 거래 기록 2");
        assertThat(form.get("countedTotal")
                .asLong()).isEqualTo(2);
    }

    @Nested
    @DisplayName("search 테스트")
    class SearchTest {

        @Test
        @DisplayName("이름, 전자우편주소, 전화번호, 거래 번호의 일부로 찾고, 찾은 기록을 열람 기록에 남긴다")
        void search_partOfValues_findsAndRecordsAccess() {
            // Given
            createRecord(1, "김구매", "T-2026-0001");
            createRecord(2, "이구매", "T-2026-0002");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode byName = admin.json(admin.get(PATH + "?q=김구매"));
            List<Long> totals = List.of("buyer@", "010-0000", "0002", "%%")
                    .stream()
                    .map(query -> admin.json(admin.get(PATH + "?q=" + query))
                            .path("totalItems")
                            .asLong(-1))
                    .toList();

            // Then
            JsonNode found = byName.get("items")
                    .get(0);
            assertThat(List.of(found.get("reference")
                    .asString(),
                    found.get("completedOn")
                            .asString(),
                    found.get("expiresOn")
                            .asString()))
                    .containsExactly("T-2026-0001", "2025-12-31", "2031-01-01");
            assertThat(totals).containsExactly(2L, 2L, 1L, 0L);
            assertThat(accessed()).first()
                    .asString()
                    .startsWith("trade-records separated-trade-record:");
        }

        @Test
        @DisplayName("찾는 말이 없거나 한 글자이면 400이다: 전체를 훑어볼 수 없다")
        void search_shortQuery_isRejected() {
            // Given
            createRecord(1, "김구매", "T-1");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            List<Integer> statuses = List.of("", "?q=", "?q=김", "?q=  김 ")
                    .stream()
                    .map(query -> admin.get(PATH + query)
                            .getStatus())
                    .toList();

            // Then
            assertThat(statuses).containsOnly(400);
        }

        @Test
        @DisplayName("재인증하지 않은 최고관리자와 최고관리자가 아닌 관리자는 볼 수 없다")
        void search_withoutReauthOrSuperAdmin_isRejected() {
            // Given
            AdminBrowser stale = admins.loginAsSuperAdmin();
            AdminBrowser other = admins.loginWith("test:VIEW")
                    .reauthenticate();

            // When
            List<Integer> statuses = List.of(stale.get(PATH + "?q=구매자")
                    .getStatus(),
                    other.get(PATH + "?q=구매자")
                            .getStatus());

            // Then
            assertThat(statuses).allMatch(status -> status == 401 || status == 403);
        }
    }

    @Nested
    @DisplayName("이름을 받지 않은 구매자의 기록 테스트")
    class WithoutNameTest {

        @Test
        @DisplayName("연락처로 찾고, 목록과 연 기록의 이름은 비어 있다")
        void search_withoutName_findsByContact() {
            // Given
            createRecord(1, null, "T-1");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode found = admin.json(admin.get(PATH + "?q=buyer@"))
                    .get("items")
                    .get(0);
            JsonNode opened = admin.json(admin.get(PATH + "/" + found.get("id")
                    .asLong()));

            // Then
            assertThat(List.of(found.get("name")
                    .isNull(),
                    opened.get("name")
                            .isNull(),
                    opened.get("email")
                            .asString()))
                    .containsExactly(true, true, "buyer@example.org");
        }

        @Test
        @DisplayName("법적 보류의 대상을 찾으면 이름 대신 연락처로 알아볼 수 있다")
        void holdTargets_withoutName_showContact() {
            // Given
            createRecord(1, null, "ORDER-1");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            String targets = admin.json(admin.get("/api/admin/audit-logs/targets/separated-trade-record?q=ORDER-1"))
                    .toString();

            // Then
            assertThat(targets).contains("buyer@example.org", "ORDER-1");
        }
    }

    @Nested
    @DisplayName("감사 로그 화면의 대상 찾기 테스트")
    class AuditTargetTest {

        @Test
        @DisplayName("구매자의 이름이 보이므로 이 화면처럼 재인증한 뒤에만 찾는다")
        void auditTargets_tradeRecord_requiresReauth() {
            // Given
            createRecord(1, "홍길동", "ORDER-1");
            AdminBrowser browser = admins.loginAsSuperAdmin();
            String path = "/api/admin/audit-logs/targets/separated-trade-record?q=홍길동";

            // When
            MockHttpServletResponse stale = browser.get(path);
            browser.reauthenticate();
            MockHttpServletResponse fresh = browser.get(path);

            // Then
            assertThat(List.of(stale.getStatus(), fresh.getStatus(), browser.json(fresh)
                    .path("totalItems")
                    .asInt())).containsExactly(403, 200, 1);
        }
    }

    @Nested
    @DisplayName("open 테스트")
    class OpenTest {

        @Test
        @DisplayName("연 기록은 구매자의 정보, 거래의 내용, 보존의 근거, 파기 예정일을 이름과 함께 보이고 저장하지 않게 한다")
        void open_record_showsEverything() {
            // Given
            createRecord(1, "김구매", "T-1");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = admin.json(admin.get(PATH + "?q=김구매"))
                    .get("items")
                    .get(0)
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.get(PATH + "/" + id);

            // Then
            JsonNode record = admin.json(response);
            assertThat(record.get("bases")
                    .toString()).contains("5년(전자상거래법 시행령 제6조 ① 제2호)", "5년(전자상거래법 시행령 제6조 ① 제3호)");
            assertThat(record.get("fields")
                    .toString()).isEqualTo("[{\"label\":\"주소\",\"value\":\"달력 2부\"}]");
            assertThat(List.of(record.get("email")
                    .asString(),
                    String.valueOf(record.get("held")
                            .asBoolean()),
                    String.valueOf(response.getHeader("Cache-Control"))))
                    .containsExactly("buyer@example.org", "false", "no-store");
            assertThat(accessed()).last()
                    .isEqualTo("trade-records separated-trade-record:" + id);
        }

        @Test
        @DisplayName("거래 번호가 같은 다른 기록을 종류와 날짜로 함께 보이고 구매자의 정보는 넣지 않는다")
        void open_sameReference_listsRelatedRecords() {
            // Given
            createRecord(1, "김구매", "T-1");
            createRecord(2, "이구매", "T-2");
            repository.insert("test-withdrawal", SeparatedTradeRecord.builder(9, Set.of(TradeRecordKind.CONTRACT),
                    "T-1", Instant.parse("2026-03-01T03:00:00Z"))
                    .name("김구매")
                    .build(),
                    LocalDate.parse(
                            "2031-03-02"),
                    Instant.parse("2026-03-02T00:00:00Z"));
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            JsonNode items = admin.json(admin.get(PATH + "?q=T-1"))
                    .get("items");
            long later = items.get(0)
                    .get("id")
                    .asLong();
            long first = items.get(1)
                    .get("id")
                    .asLong();

            // When
            String related = admin.json(admin.get(PATH + "/" + first))
                    .get("related")
                    .toString();

            // Then
            assertThat(related).isEqualTo("[{\"id\":" + later + ",\"kinds\":[\"계약 또는 청약철회 등에 관한 기록\"],"
                    + "\"completedOn\":\"2026-03-01\",\"expiresOn\":\"2031-03-02\"}]");
        }

        @Test
        @DisplayName("없는 기록은 404이고, 고치거나 지우는 API는 없다")
        void open_missingOrOtherMethods_isRejected() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            int missing = admin.get(PATH + "/999")
                    .getStatus();
            int put = admin.putJson(PATH + "/999", "{}")
                    .getStatus();

            // Then
            assertThat(List.of(missing, put)).containsExactly(404, 405);
        }
    }
}
