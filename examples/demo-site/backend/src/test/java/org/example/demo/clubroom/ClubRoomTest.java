package org.example.demo.clubroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.isaacwell.kasl.ai.AiTool;
import dev.isaacwell.kasl.ai.AiToolContext;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.review.LaunchChecklist;
import dev.isaacwell.kasl.security.RekeyResult;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;

/**
 * 모임방 견본: 사이트 설정의 키, 공개 준비 단계, 지난 출입 번호의 삭제, 암호화한 열, 방문자 AI의 도구. 예약된 시각의 실행은 테스트에서 일어나지 않으므로 작업이 부르는 메소드를 직접 부른다.
 */
class ClubRoomTest {

    private static final String SETTINGS = "/api/admin/settings";

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 3, 2);

    private static final LocalDate LAST_DAY = LocalDate.of(2026, 3, 8);

    /** 한국 시간으로 그날의 정오. */
    private static Instant noon(LocalDate day) {
        return Instant.parse(day + "T03:00:00Z");
    }

    /** 관리자 화면에 나오는 모임방 설정의 키. */
    private static List<String> settingKeys(AdminTestClient admins) {
        AdminBrowser browser = admins.loginAsSuperAdmin();
        return browser.json(browser.get(SETTINGS))
                .valueStream()
                .map(item -> item.get("key")
                        .asString())
                .filter(key -> key.startsWith("club-room."))
                .toList();
    }

    private static void resetDatabase(MutableClock clock, Settings settings) {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        settings.invalidate();
    }

    @Nested
    @DisplayName("켠 모임방 테스트")
    @KaslIntegrationTest(classes = DemoApplication.class, properties = {ClubRoomFeature.ENABLED + "=true",
            "kasl.ai.enabled=true"})
    class EnabledTest {

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private ClubRoomCodes codes;

        @Autowired
        private Settings settings;

        @Autowired
        private LaunchChecklist checklist;

        @Autowired
        @Qualifier("clubRoomGuideTool")
        private AiTool guideTool;

        @Autowired
        private JdbcClient jdbcClient;

        @Autowired
        private PlatformTransactionManager transactionManager;

        @Autowired
        private MutableClock clock;

        @BeforeEach
        void resetSharedTestState() {
            resetDatabase(clock, settings);
        }

        private int rowCount() {
            return jdbcClient.sql("SELECT count(*) FROM site.club_room_code")
                    .query(Integer.class)
                    .single();
        }

        private boolean guideStepOpen() {
            return checklist.current()
                    .stream()
                    .filter(step -> step.step()
                            .code()
                            .equals(ClubRoomFeature.LAUNCH_STEP))
                    .findFirst()
                    .orElseThrow()
                    .openAndNotDeferred();
        }

        private JsonNode setting(AdminBrowser browser, String key) {
            return browser.json(browser.get(SETTINGS))
                    .valueStream()
                    .filter(item -> item.get("key")
                            .asString()
                            .equals(key))
                    .findFirst()
                    .orElseThrow();
        }

        @Test
        @DisplayName("출입 번호는 암호화해 저장하고 사용 기간의 첫날과 마지막 날에 읽힌다")
        void current_withinPeriod_opensSealedCode() {
            // Given
            codes.register(FIRST_DAY, LAST_DAY, "482913");

            // When
            clock.set(noon(FIRST_DAY.minusDays(1)));
            String before = codes.current()
                    .orElse("없음");
            clock.set(noon(FIRST_DAY));
            String first = codes.current()
                    .orElse("없음");
            clock.set(noon(LAST_DAY));
            String last = codes.current()
                    .orElse("없음");
            clock.set(noon(LAST_DAY.plusDays(1)));
            String after = codes.current()
                    .orElse("없음");

            // Then
            assertThat(List.of(before, first, last, after)).containsExactly("없음", "482913", "482913", "없음");
            assertThat(jdbcClient.sql("SELECT code_sealed FROM site.club_room_code")
                    .query(String.class)
                    .single()).startsWith("k2.")
                    .doesNotContain("482913");
        }

        @ParameterizedTest
        @ValueSource(strings = {"123", "123456789", "12a4", ""})
        @DisplayName("숫자 4~8자리가 아닌 출입 번호는 저장하지 않는다")
        void register_malformedCode_isRefused(String code) {
            assertThatExceptionOfType(InvalidInputException.class).isThrownBy(() -> codes.register(FIRST_DAY, LAST_DAY,
                    code));
            assertThat(rowCount()).isZero();
        }

        @Test
        @DisplayName("다른 행에 옮겨 붙인 암호문은 복호화되지 않는다")
        void current_sealedValueMovedToOtherRow_isEmpty() {
            // Given
            codes.register(FIRST_DAY, FIRST_DAY, "1111");
            codes.register(LAST_DAY, LAST_DAY, "2222");
            jdbcClient.sql("""
                    UPDATE site.club_room_code
                       SET code_sealed = (SELECT code_sealed FROM site.club_room_code WHERE starts_on = :first)
                     WHERE starts_on = :last
                    """)
                    .param("first", FIRST_DAY)
                    .param("last", LAST_DAY)
                    .update();
            clock.set(noon(LAST_DAY));

            // When & Then
            assertThat(codes.current()).isEmpty();
        }

        @Test
        @DisplayName("마스터 키를 변경하면 예전 키로 암호화한 번호를 새 키로 다시 암호화해, 예전 키를 지운 뒤에도 읽힌다")
        void rekeyTarget_afterMasterKeyChange_keepsCodeReadable() {
            // Given
            String oldKey = "club-room-test-old-master-key";
            String newKey = "club-room-test-new-master-key";
            new ClubRoomCodes(jdbcClient, ClubRoomCodes.sealer(new ServerKeys(oldKey)), settings, clock).register(
                    FIRST_DAY, LAST_DAY, "482913");
            clock.set(noon(FIRST_DAY));

            // When
            RekeyResult result = ClubRoomCodes.rekeyTarget(ClubRoomCodes.sealer(new ServerKeys(newKey, List.of(
                    oldKey))), jdbcClient, transactionManager)
                    .rekey(100);

            // Then
            assertThat(result).isEqualTo(new RekeyResult(1, 0));
            assertThat(new ClubRoomCodes(jdbcClient, ClubRoomCodes.sealer(new ServerKeys(newKey)), settings, clock)
                    .current()).contains("482913");
        }

        @ParameterizedTest
        @CsvSource({"7, 7, 1", "7, 8, 0", "30, 8, 1", "30, 31, 0"})
        @DisplayName("사용 기간이 끝나고 설정한 날 수가 지난 출입 번호만 삭제한다")
        void deleteExpired_keepDaysSetting_deletesOnlyAfterLimit(long keepDays, long daysAfterEnd, int remaining) {
            // Given
            settings.set(ClubRoomSettings.CODE_KEEP_DAYS, keepDays, SettingChange.because("테스트"));
            codes.register(FIRST_DAY, LAST_DAY, "482913");
            clock.set(noon(LAST_DAY.plusDays(daysAfterEnd)));

            // When
            codes.deleteExpired();

            // Then
            assertThat(rowCount()).isEqualTo(remaining);
        }

        @Test
        @DisplayName("모임방 설정은 관리자 화면에 이름과 탭이 있는 항목으로 나온다")
        void settings_enabled_haveLabelAndGroup() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode guide = setting(browser, "club-room.guide");
            JsonNode keepDays = setting(browser, "club-room.code-keep-days");

            // Then
            assertThat(guide.toString()).contains("모임방 이용 안내", "\"모임방\"");
            assertThat(keepDays.toString()).contains("지난 출입 번호를 보관하는 기간", "\"일\"", "90");
        }

        @ParameterizedTest
        @CsvSource({"0, 400", "1, 200", "90, 200", "91, 400"})
        @DisplayName("보관 기간은 1일부터 90일까지만 저장한다")
        void updateSetting_keepDays_acceptsOnlyRange(long value, int status) {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson(SETTINGS + "/club-room.code-keep-days", "{\"value\":"
                    + value + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(status);
        }

        @Test
        @DisplayName("이용 안내를 저장하면 공개 준비 단계가 완료된다")
        void launchStep_guideSaved_isDone() {
            // Given
            boolean before = guideStepOpen();

            // When
            settings.set(ClubRoomSettings.GUIDE, "평일 저녁 6시부터 9시까지 엽니다.", SettingChange.because("테스트"));

            // Then
            assertThat(List.of(before, guideStepOpen())).containsExactly(true, false);
        }

        @Test
        @DisplayName("방문자 AI의 도구는 이용 안내를 돌려주고 출입 번호는 돌려주지 않는다")
        void guideTool_codeRegistered_returnsGuideOnly() {
            // Given
            AiToolContext visitor = new AiToolContext(null, Locale.KOREAN, "test-conversation");
            clock.set(noon(FIRST_DAY));
            codes.register(FIRST_DAY, LAST_DAY, "482913");
            String empty = guideTool.execute(visitor, Map.of());
            settings.set(ClubRoomSettings.GUIDE, "평일 저녁 6시부터 9시까지 엽니다.", SettingChange.because("테스트"));

            // When
            String answer = guideTool.execute(visitor, Map.of());

            // Then
            assertThat(List.of(empty, answer)).containsExactly("등록된 모임방 이용 안내가 없습니다.", "평일 저녁 6시부터 9시까지 엽니다.");
        }
    }

    @Nested
    @DisplayName("켜지 않은 모임방 테스트")
    @KaslIntegrationTest(classes = DemoApplication.class)
    class DisabledTest {

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private ClubRoomCodes codes;

        @Autowired
        private Settings settings;

        @Autowired
        private LaunchChecklist checklist;

        @Autowired
        private JdbcClient jdbcClient;

        @Autowired
        private MutableClock clock;

        @BeforeEach
        void resetSharedTestState() {
            resetDatabase(clock, settings);
        }

        @Test
        @DisplayName("설정과 공개 준비 단계가 관리자 화면에 나오지 않는다")
        void disabled_settingsAndLaunchStep_areHidden() {
            assertThat(settingKeys(admins)).isEmpty();
            assertThat(checklist.steps()).extracting(step -> step.code())
                    .doesNotContain(ClubRoomFeature.LAUNCH_STEP);
        }

        @Test
        @DisplayName("켰을 때 저장한 출입 번호도 기간이 지나면 삭제한다")
        void deleteExpired_featureOff_stillDeletes() {
            // Given
            codes.register(FIRST_DAY, LAST_DAY, "482913");
            clock.set(noon(LAST_DAY.plusDays(8)));

            // When
            codes.deleteExpired();

            // Then
            assertThat(jdbcClient.sql("SELECT count(*) FROM site.club_room_code")
                    .query(Integer.class)
                    .single()).isZero();
        }
    }
}
