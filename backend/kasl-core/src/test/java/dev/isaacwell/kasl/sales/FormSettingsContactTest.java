package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.sales.internal.BusinessInfo;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Period;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;

/** 관리자가 저장한 연락처로 안내하는 폼({@code alternativeContactFromSettings}): 사업자 정보, 보호책임자, 둘 다 없을 때의 순서. */
@KaslIntegrationTest(classes = TestApplication.class, properties = {SellingSite.KINDS, SellingSite.BUYERS,
        SellingSite.RECURRING, SellingSite.HOSTING, "kasl.i18n.locales=ko,en"})
@Import(FormSettingsContactTest.FormConfig.class)
class FormSettingsContactTest {

    private static final String FORM = "test-settings-contact";

    private static final String URL = "/api/public/forms/" + FORM;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Configuration(proxyBeanMethods = false)
    static class FormConfig {

        @Bean
        PublicForm testSettingsContactForm() {
            return PublicForm.builder(FORM, "test.form.question.label")
                    .field(FormField.email("email", "test.form.email")
                            .asRequired())
                    .purpose("test.form.question.purpose")
                    .retention(Period.ofMonths(6))
                    .alternativeContactFromSettings()
                    .build();
        }
    }

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clear();
    }

    @AfterEach
    void clear() {
        Stream.concat(BusinessInfo.settingKeys()
                .stream(),
                PolicyContacts.settingKeys()
                        .stream())
                .forEach(key -> settings.reset(key, null, SettingChange.withoutReason()));
    }

    private void saveContacts(Class<?> owner, String phone, String email) {
        String prefix = owner == BusinessInfo.class ? "kasl.sales.business." : "kasl.legal.privacy-officer.";
        save(owner, prefix + "phone", phone);
        save(owner, prefix + "email", email);
    }

    @SuppressWarnings("unchecked")
    private void save(Class<?> owner, String name, String value) {
        SettingKey<String> key = (SettingKey<String>) (owner == BusinessInfo.class
                ? BusinessInfo.settingKeys()
                : PolicyContacts.settingKeys()).stream()
                .filter(each -> each.name()
                        .equals(name))
                .findFirst()
                .orElseThrow();
        if (value.isEmpty()) {
            settings.reset(key, null, SettingChange.withoutReason());
        } else {
            settings.set(key, null, value, SettingChange.withoutReason());
        }
    }

    private String contact(String query) {
        AdminBrowser visitor = admins.newBrowser();
        return visitor.json(visitor.get(URL + query))
                .get("alternativeContact")
                .asString();
    }

    @Test
    @DisplayName("사업자 정보에 연락처가 있으면 보호책임자의 연락처가 있어도 사업자 정보의 연락처를 안내한다")
    void describe_businessInfoSaved_tellsBusinessContact() {
        // Given
        admins.enforceRequiredDocuments();
        saveContacts(PolicyContacts.class, "02-0000-0001", "privacy@example.org");
        saveContacts(BusinessInfo.class, "02-0000-0000", "help@example.org");

        // When
        String contact = contact("");

        // Then
        assertThat(contact).isEqualTo("전화 02-0000-0000, 이메일 help@example.org");
    }

    @Test
    @DisplayName("사업자 정보를 입력하지 않았으면 보호책임자의 연락처를 누구의 것인지와 함께 화면의 언어로 안내한다")
    void describe_onlyOfficerSaved_tellsOfficerContact() {
        // Given
        admins.enforceRequiredDocuments();
        saveContacts(PolicyContacts.class, "02-0000-0001", "");

        // When
        String korean = contact("");
        String english = contact("?locale=en");

        // Then
        assertThat(korean).isEqualTo("개인정보 보호책임자: 전화 02-0000-0001");
        assertThat(english).isEqualTo("Privacy officer: phone 02-0000-0001");
    }

    @Test
    @DisplayName("저장한 연락처가 없으면 처리방침에 기재된 연락처를 안내한다")
    void describe_nothingSaved_pointsToPrivacyPolicy() {
        // Given
        admins.enforceRequiredDocuments();
        saveContacts(PolicyContacts.class, "", "");

        // When
        String contact = contact("");

        // Then
        assertThat(contact).isEqualTo("개인정보 처리방침에 기재된 개인정보 보호책임자의 연락처");
    }

    @Test
    @DisplayName("처리방침을 시행하기 전에는 저장한 보호책임자의 연락처를 공개하지 않는다")
    void describe_policyNotEnforced_hidesOfficerContact() {
        // Given
        saveContacts(PolicyContacts.class, "02-0000-0001", "privacy@example.org");

        // When
        String contact = contact("");

        // Then
        assertThat(contact).isEqualTo("개인정보 처리방침에 기재된 개인정보 보호책임자의 연락처");
    }

    @Test
    @DisplayName("만 14세 이상인지 확인하지 않은 제출의 오류에도 저장한 연락처가 들어간다")
    void submit_withoutConsent_errorTellsSavedContact() {
        // Given
        admins.enforceRequiredDocuments();
        saveContacts(BusinessInfo.class, "02-0000-0000", "");

        // When
        MockHttpServletResponse response = admins.newBrowser()
                .postJson(URL + "/submissions", """
                        {"values": {"email": "visitor@example.com"},
                         "consent": {"fourteenOrOlder": false, "collection": true, "transfer": false,
                                     "policyVersion": "1"}}
                        """);

        // Then
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsByteArray()).asString(java.nio.charset.StandardCharsets.UTF_8)
                .contains("다음 방법으로 연락해 주세요. 전화 02-0000-0000");
    }
}
