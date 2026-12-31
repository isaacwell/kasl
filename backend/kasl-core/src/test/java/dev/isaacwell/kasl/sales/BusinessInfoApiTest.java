package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.legal.SalesBuyers;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.sales.internal.BusinessInfo;
import dev.isaacwell.kasl.sales.internal.BusinessInfoLayoutData;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 파는 사이트의 사업자 정보: 검사, 저장, 공개 응답과 첫 HTML, 공개 준비 단계, 점검 알림, 메뉴. */
@KaslIntegrationTest(classes = TestApplication.class, properties = {SellingSite.KINDS, SellingSite.BUYERS,
        SellingSite.RECURRING, SellingSite.HOSTING})
class BusinessInfoApiTest {

    private static final String ADMIN = "/api/admin/business-info";

    private static final String PUBLIC = "/api/public/business-info";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private BusinessInfoLayoutData layoutData;

    @Autowired
    private BusinessInfoLookup lookup;

    @Autowired
    private SalesLookup sales;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clear();
    }

    @AfterEach
    void clear() {
        for (SettingKey<?> key : BusinessInfo.settingKeys()) {
            settings.reset(key, null, SettingChange.withoutReason());
        }
    }

    /** 신고와 구매안전서비스(결제대금예치) 가입까지 마친 판매자. */
    private static Map<String, String> createSeller() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("representative", "김하늘");
        values.put("address", "서울특별시 중구 세종대로 110");
        values.put("complaintAddress", "");
        values.put("phone", "02-0000-0000");
        values.put("email", "help@example.org");
        values.put("registrationNumber", "123-45-67891");
        values.put("mailOrderReport", "REPORTED");
        values.put("mailOrderNumber", "제2026-서울중구-0000호");
        values.put("mailOrderAgency", "서울특별시 중구청");
        values.put("hostingProvider", "견본호스팅");
        values.put("purchaseSafety", "DEPOSIT");
        values.put("purchaseSafetyProvider", "하늘페이");
        values.put("purchaseSafetyRegistration", "02-004-00000");
        values.put("purchaseSafetyUrl", "https://example.org/escrow");
        return values;
    }

    private MockHttpServletResponse save(AdminBrowser admin, Map<String, String> values) {
        String version = admin.json(admin.get(ADMIN))
                .get("version")
                .asString();
        return put(admin, values, version);
    }

    private static MockHttpServletResponse put(AdminBrowser admin, Map<String, String> values, String version) {
        String body = Stream.concat(values.entrySet()
                .stream(), Stream.of(Map.entry("version", version)))
                .map(entry -> "\"" + entry.getKey() + "\":\"" + entry.getValue() + "\"")
                .collect(Collectors.joining(",", "{", "}"));
        return admin.putJson(ADMIN, body);
    }

    private static List<String> errorFields(AdminBrowser admin, MockHttpServletResponse response) {
        return admin.json(response)
                .get("errors")
                .valueStream()
                .map(error -> error.get("field")
                        .asString())
                .toList();
    }

    private static String step(AdminBrowser admin) {
        return admin.json(admin.get("/api/admin/dashboard/launch-checklist"))
                .get("steps")
                .valueStream()
                .filter(each -> each.get("code")
                        .asString()
                        .equals("business-info"))
                .map(each -> each.get("state")
                        .asString())
                .collect(Collectors.joining());
    }

    private String looked() {
        return lookup.find()
                .map(PublicBusinessInfo::representative)
                .orElse("없음") + " " + lookup.complete();
    }

    @Test
    @DisplayName("사이트의 코드가 조회하는 사업자 정보는 입력하기 전에는 비어 있고, 통신판매업 신고까지 마쳐야 완료다")
    void lookup_eachStage_tellsWhetherComplete() {
        // Given
        AdminBrowser admin = admins.loginAsSuperAdmin();
        Map<String, String> notReported = createSeller();
        notReported.put("mailOrderReport", "NOT_YET");

        // When
        String before = looked();
        save(admin, notReported);
        String saved = looked();
        save(admin, createSeller());

        // Then
        assertThat(List.of(before, saved, looked())).containsExactly("없음 false", "김하늘 false", "김하늘 true");
    }

    @Test
    @DisplayName("사이트의 코드가 설정 파일의 판매 선언을 조회한다")
    void salesLookup_sellingSite_answersDeclaration() {
        // When / Then
        assertThat(sales.kinds()).containsExactlyInAnyOrder(SalesKind.GOODS, SalesKind.DIGITAL, SalesKind.SERVICE);
        assertThat(List.of(sales.sells(), sales.sells(SalesKind.GOODS), sales.sells(SalesKind.NONE))).containsExactly(
                true, true, false);
        assertThat(sales.buyers()).contains(SalesBuyers.ANYONE);
    }

    @Test
    @DisplayName("불만·분쟁 기록과 표시·광고 기록을 연결하지 않은 사이트에는 두 기록을 보관하라고 알리는 미룰 수 있는 단계가 있다")
    void launchStep_unconnectedRecords_isOpenAndDeferrable() {
        // Given
        AdminBrowser admin = admins.loginAsSuperAdmin();

        // When
        JsonNode steps = admin.json(admin.get("/api/admin/dashboard/launch-checklist"))
                .get("steps");

        // Then
        assertThat(steps.valueStream()
                .filter(each -> each.get("code")
                        .asString()
                        .equals("trade-records"))
                .map(each -> each.get("state")
                        .asString() + " "
                        + each.get("deferrable")
                                .asBoolean()))
                .containsExactly("OPEN true");
    }

    @Test
    @DisplayName("파는 사이트에만 있는 최고관리자 메뉴도 이름이 있다")
    void typeNames_sellingMenus_haveReadableNames() {
        // Given
        AdminBrowser admin = admins.loginAsSuperAdmin();

        // When
        JsonNode names = admin.json(admin.get("/api/admin/type-names"));

        // Then
        assertThat(List.of(names.path("business-info")
                .asString(""),
                names.path("trade-records")
                        .asString("")))
                .containsExactly("사업자 정보", "분리 보관한 거래 기록");
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("모두 채워 저장하면 공개 응답에 표시할 값이 나오고 공개 준비 단계가 끝난다")
        void save_complete_isPublicAndFinishesStep() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String before = step(admin);

            // When
            JsonNode saved = admin.json(save(admin, createSeller()));

            // Then
            JsonNode info = admin.json(admin.get(PUBLIC))
                    .get("info");
            assertThat(List.of(before, saved.get("state")
                    .asString(), step(admin),
                    info.get("registrationNumber")
                            .asString(),
                    info.get("mailOrder")
                            .get("agency")
                            .asString(),
                    info.get("purchaseSafety")
                            .get("registrationNumber")
                            .asString(),
                    info.get("hostingProvider")
                            .asString()))
                    .containsExactly("OPEN", "COMPLETE", "DONE", "123-45-67891", "서울특별시 중구청", "02-004-00000",
                            "견본호스팅");
        }

        @Test
        @DisplayName("통신판매업을 아직 신고하지 않았어도 저장하고 표시하지만, 단계와 점검 알림은 남고 신고 줄은 표시하지 않는다")
        void save_notReported_isStoredWithAlert() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            Map<String, String> seller = createSeller();
            seller.put("mailOrderReport", "NOT_YET");

            // When
            JsonNode saved = admin.json(save(admin, seller));

            // Then
            JsonNode info = admin.json(admin.get(PUBLIC))
                    .get("info");
            // 단계가 목록에 있는 동안은 할 일에서 같은 일을 두 번 알리지 않으므로 알림의 판정은 서비스로 본다
            assertThat(List.of(saved.get("state")
                    .asString(), step(admin),
                    saved.get("mailOrderNumber")
                            .asString(),
                    String.valueOf(info.hasNonNull("mailOrder"))))
                    .containsExactly("NOT_REPORTED", "OPEN", "", "false");
        }

        @Test
        @DisplayName("신고 면제 대상이면 신고번호 없이 끝나고 면제라고 표시한다")
        void save_exempt_isComplete() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            Map<String, String> seller = createSeller();
            seller.put("mailOrderReport", "EXEMPT");
            seller.put("purchaseSafety", "NOT_APPLICABLE");

            // When
            JsonNode saved = admin.json(save(admin, seller));

            // Then
            JsonNode info = admin.json(admin.get(PUBLIC))
                    .get("info");
            assertThat(List.of(saved.get("state")
                    .asString(),
                    String.valueOf(info.get("mailOrder")
                            .get("exempt")
                            .asBoolean()),
                    String.valueOf(info.hasNonNull("purchaseSafety")), saved.get("purchaseSafetyProvider")
                            .asString()))
                    .containsExactly("COMPLETE", "true", "false", "");
        }

        @Test
        @DisplayName("꼭 표시해야 하는 칸이 비면 저장하지 않고 빈 칸을 모두 알린다. 불만을 처리하는 곳은 비워도 된다")
        void save_empty_listsRequiredFields() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = save(admin, Map.of());

            // Then
            assertThat(errorFields(admin, response)).containsExactly("representative", "address", "phone", "email",
                    "registrationNumber", "mailOrderReport", "hostingProvider", "purchaseSafety");
        }

        @Test
        @DisplayName("선택에 딸린 칸은 그 선택일 때만 꼭 있어야 한다: 신고번호와 기관, 제공 사업자와 등록번호와 확인 주소")
        void save_choicesWithoutDetails_listsTheirFields() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            Map<String, String> seller = createSeller();
            List.of("mailOrderNumber", "mailOrderAgency", "purchaseSafetyProvider", "purchaseSafetyRegistration",
                    "purchaseSafetyUrl")
                    .forEach(field -> seller.put(field, ""));
            Map<String, String> insured = new LinkedHashMap<>(seller);
            insured.put("mailOrderReport", "EXEMPT");
            insured.put("purchaseSafety", "INSURANCE");

            // When
            List<String> deposit = errorFields(admin, save(admin, seller));
            List<String> insurance = errorFields(admin, save(admin, insured));

            // Then
            assertThat(deposit).containsExactly("mailOrderNumber", "mailOrderAgency", "purchaseSafetyProvider",
                    "purchaseSafetyRegistration", "purchaseSafetyUrl");
            assertThat(insurance).containsExactly("purchaseSafetyProvider", "purchaseSafetyUrl");
        }

        @Test
        @DisplayName("전화번호, 전자우편주소, 사업자등록번호의 검증 숫자, 확인 주소의 모양이 틀리면 그 칸을 알린다")
        void save_malformed_listsFields() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            Map<String, String> seller = createSeller();
            seller.put("phone", "대표번호");
            seller.put("email", "help");
            seller.put("registrationNumber", "123-45-67892");
            seller.put("purchaseSafetyUrl", "javascript:alert(1)");

            // When
            MockHttpServletResponse response = save(admin, seller);

            // Then
            assertThat(errorFields(admin, response)).containsExactly("phone", "email", "registrationNumber",
                    "purchaseSafetyUrl");
        }

        @Test
        @DisplayName("화면이 읽은 뒤 다른 관리자가 먼저 바꿨으면 409다")
        void save_staleVersion_conflicts() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String version = admin.json(admin.get(ADMIN))
                    .get("version")
                    .asString();
            save(admin, createSeller());

            // When
            int status = put(admin, createSeller(), version).getStatus();

            // Then
            assertThat(status).isEqualTo(409);
        }

        @Test
        @DisplayName("바뀐 값은 변경 전후와 함께 감사 로그에 남는다")
        void save_changed_isAudited() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            save(admin, createSeller());
            Map<String, String> seller = createSeller();
            seller.put("representative", "이바다");

            // When
            save(admin, seller);

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE target_id = :key ORDER BY id")
                    .param("key", "kasl.sales.business.representative")
                    .query(String.class)
                    .list()).hasSize(2)
                    .last()
                    .asString()
                    .contains("김하늘", "이바다");
        }

        @Test
        @DisplayName("최고관리자가 아니면 보거나 저장할 수 없다")
        void save_ordinaryAdmin_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW");

            // When
            List<Integer> statuses = List.of(admin.get(ADMIN)
                    .getStatus(),
                    put(admin, createSeller(), "0").getStatus());

            // Then
            assertThat(statuses).containsExactly(403, 403);
        }
    }

    @Nested
    @DisplayName("layoutData 테스트")
    class LayoutDataTest {

        private List<InitialData> layoutOf(Locale locale, boolean defaultLocale) {
            return layoutData.layoutData(new PublicPageRequest("/", Map.of(), locale, defaultLocale, Map.of()));
        }

        @Test
        @DisplayName("적은 정보가 있으면 모든 공개 페이지의 첫 HTML에 싣고, 없으면 싣지 않는다")
        void layoutData_saved_hasInfo() {
            // Given
            boolean none = layoutOf(Locale.KOREAN, true).isEmpty();
            save(admins.loginAsSuperAdmin(), createSeller());

            // When
            List<InitialData> english = layoutOf(Locale.ENGLISH, false);

            // Then
            assertThat(List.of(String.valueOf(none), english.get(0)
                    .url())).containsExactly("true", PUBLIC + "?locale=en");
        }
    }

    @Nested
    @DisplayName("me 테스트")
    class MeTest {

        @Test
        @DisplayName("파는 사이트의 최고관리자에게는 사업자 정보와 분리 보관한 거래 기록의 메뉴를 내준다")
        void me_sellingSite_listsSalesFeatures() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode me = admin.json(admin.get("/api/admin/auth/me"));

            // Then
            assertThat(me.get("superAdminFeatures")
                    .valueStream()
                    .map(feature -> feature.get("label")
                            .asString()))
                    .contains("사업자 정보", "분리 보관한 거래 기록");
        }
    }
}
