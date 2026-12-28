package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.SettingForm;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import java.time.Period;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 테스트용 사이트가 등록하는 설정 키.
 */
@Configuration(proxyBeanMethods = false)
public class TestSettings {

    /** 언어와 무관한 글자 값. */
    public static final SettingKey<String> CONTACT_PHONE = SettingKey
            .builder("test.contact-phone", SettingTypes.STRING, "02-000-0000")
            .access(SettingAccess.permission(TestAdminFeatures.MENU + ":UPDATE"))
            .validator(value -> value.isBlank() ? "test.settings.error.blank" : null)
            .build();

    /** 사이트가 만든 설정 묶음(탭). 제목 문구는 일부러 두지 않았다(id가 보인다). */
    public static final SettingGroup SITE_GROUP = new SettingGroup("test-site", "test.settings.group.site", 600);

    /** 언어별 값. 사이트 묶음에 들어간다. */
    public static final SettingKey<String> FOOTER_TEXT = SettingKey
            .builder("test.footer-text", SettingTypes.STRING, "기본 바닥글")
            .group(SITE_GROUP)
            .localized()
            .build();

    /** 법정 기준이 있는 값: 접속기록 점검 주기는 한 달보다 길 수 없다. 사유가 필요하다. */
    public static final SettingKey<Period> ACCESS_REVIEW_INTERVAL = SettingKey
            .builder("test.access-review-interval", SettingTypes.PERIOD, ComplianceDefaults.ACCESS_REVIEW_INTERVAL)
            .requiresReason()
            .requiresReauthentication()
            .compliance(value -> List.of(ComplianceCheck.atMost("test.access-review-interval", "R-SAFE 제8조 ②", value,
                    ComplianceDefaults.ACCESS_REVIEW_INTERVAL)))
            .build();

    /** 두 한도를 사유 하나로 함께 저장하는 묶음 폼. 제목 문구는 일부러 두지 않았다(id가 보인다). */
    public static final SettingForm LIMITS_FORM = SettingForm.of("test-limits", "test.settings.form.limits");

    /** 묶음 폼의 첫 한도(1~10). */
    public static final SettingKey<Long> LIMIT_A = limit("test.limit-a", 3);

    /** 묶음 폼의 둘째 한도(1~10). */
    public static final SettingKey<Long> LIMIT_B = limit("test.limit-b", 5);

    /** 등록하지 않은 키. */
    public static final SettingKey<String> UNREGISTERED = SettingKey
            .builder("test.unregistered", SettingTypes.STRING, "")
            .build();

    @Bean
    SettingDefinitions testSettingDefinitions() {
        return () -> List.of(CONTACT_PHONE, FOOTER_TEXT, ACCESS_REVIEW_INTERVAL, LIMIT_A, LIMIT_B);
    }

    private static SettingKey<Long> limit(String name, long initial) {
        return SettingKey.builder(name, SettingTypes.LONG, initial)
                .group(SITE_GROUP)
                .form(LIMITS_FORM)
                .requiresReason()
                .range(1, 10)
                .validator(value -> value < 1 || value > 10 ? "test.settings.error.range" : null)
                .build();
    }
}
