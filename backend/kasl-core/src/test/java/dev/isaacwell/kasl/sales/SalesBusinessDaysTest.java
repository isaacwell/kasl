package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.sales.internal.ConfiguredSalesBusinessDays;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** 판매의 기한에서 토요일의 처리: 운영 주체가 사이트 설정에서 선택하고, 선택한 값으로 계산한다. */
@KaslIntegrationTest(classes = TestApplication.class, properties = {SellingSite.KINDS, SellingSite.BUYERS,
        SellingSite.RECURRING, SellingSite.HOSTING})
class SalesBusinessDaysTest {

    private static final String KEY = "kasl.sales.business-days-saturday";

    private static final String PATH = "/api/admin/settings/" + KEY;

    /** 목요일. 다음 영업일은 금요일이고, 이어지는 주말과 다음 주에 공휴일이 없다. */
    private static final LocalDate THURSDAY = LocalDate.parse("2026-06-11");

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private SalesBusinessDays businessDays;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        reset();
    }

    @AfterEach
    void reset() {
        settings.reset(ConfiguredSalesBusinessDays.SATURDAY, null, SettingChange.because("테스트 초기화"));
    }

    @Test
    @DisplayName("선택하기 전에는 토요일의 처리와 기한이 모두 비어 있다: 기본값으로 계산하지 않는다")
    void add_undecided_isEmpty() {
        // When / Then
        assertThat(businessDays.saturday()).isEmpty();
        assertThat(businessDays.add(THURSDAY, 3)).isEmpty();
    }

    @ParameterizedTest(name = "{0}: {2}")
    @CsvSource({"BUSINESS_DAY, BUSINESS_DAY, 2026-06-15", "DAY_OFF, DAY_OFF, 2026-06-16"})
    @DisplayName("최고관리자가 설정 화면에서 선택하면 그 선택으로 계산한다")
    void add_chosenBySuperAdmin_appliesChoice(String value, BusinessDays.Saturday saturday, LocalDate due) {
        // Given
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();

        // When
        int status = admin.putJson(PATH, "{\"value\":\"" + value + "\",\"reason\":\"대표자 결정\"}")
                .getStatus();

        // Then
        assertThat(status).isBetween(200, 204);
        assertThat(businessDays.saturday()).contains(saturday);
        assertThat(businessDays.add(THURSDAY, 3)).contains(due);
    }

    @Test
    @DisplayName("이유가 없거나 최고관리자가 아니면 선택하지 못한다")
    void choose_withoutReasonOrSuperAdmin_isRejected() {
        // Given
        AdminBrowser superAdmin = admins.loginAsSuperAdmin()
                .reauthenticate();
        AdminBrowser other = admins.loginWith("test:VIEW")
                .reauthenticate();

        // When
        List<Integer> statuses = List.of(superAdmin.putJson(PATH, "{\"value\":\"DAY_OFF\"}")
                .getStatus(),
                other.putJson(PATH, "{\"value\":\"DAY_OFF\",\"reason\":\"대표자 결정\"}")
                        .getStatus());

        // Then
        assertThat(statuses).containsExactly(400, 403);
        assertThat(businessDays.saturday()).isEmpty();
    }

    @Test
    @DisplayName("설정 화면은 세 선택지의 이름과 두 선택의 결과, 근거 조문을 표시한다")
    void settingItem_showsChoicesAndBasis() {
        // Given
        AdminBrowser admin = admins.loginAsSuperAdmin();

        // When
        JsonNode item = Stream.of(admin.json(admin.get("/api/admin/settings")))
                .flatMap(body -> body.findParents("key")
                        .stream())
                .filter(node -> node.get("key")
                        .asString()
                        .equals(KEY))
                .findFirst()
                .orElseThrow();

        // Then
        assertThat(item.get("optionLabels")
                .size()).isEqualTo(3);
        assertThat(item.get("help")
                .asString()).contains("기한이 더 이릅니다");
        assertThat(item.get("basis")
                .get("article")
                .asString()).isEqualTo("제18조 제2항");
    }
}
