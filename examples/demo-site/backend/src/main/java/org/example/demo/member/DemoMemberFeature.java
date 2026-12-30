package org.example.demo.member;

import dev.isaacwell.kasl.member.IdentityVerifier;
import dev.isaacwell.kasl.member.MemberConsentItem;
import dev.isaacwell.kasl.retention.RetentionTables;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 데모 사이트가 회원 모듈에 더하는 것: 선택 동의 항목 하나(가입 화면과 내 정보에 나온다), 부가 정보({@link ClubProfileExtension})와 개발 환경 전용 테스트용 본인인증 업체 연동.
 */
@Configuration(proxyBeanMethods = false)
public class DemoMemberFeature {

    /** 선택 동의 항목의 이름. */
    public static final String SURVEY_CONSENT = "survey";

    /**
     * 선택 동의 항목의 견본: 서비스 개선 설문 요청을 이메일로 받는다(이메일을 가입 목적 밖에 쓰는 일이라 따로 동의를 받는다). 만 14세가 되기 전의 아동 회원은 보호자와 함께 동의한다.
     */
    @Bean
    MemberConsentItem surveyConsent() {
        return new MemberConsentItem(SURVEY_CONSENT, "site.member.consent.survey", "site.member.consent.survey",
                "site.member.consent.survey.data", "1");
    }

    /**
     * 부가 정보 테이블의 보관 성격. 회원이 적은 지금의 값뿐이라 자동 삭제 보류로 지키지 않는다.
     */
    @Bean
    RetentionTables clubProfileRetentionTables() {
        return RetentionTables.notHeld("회원이 내 정보에 적은 활동 정보: 지금 값만 있고 회원과 함께 지운다", ClubProfileExtension.TABLE);
    }

    /**
     * 테스트용 본인인증 업체 연동을 켜는 설정. 실제 서버 E2E({@code ./kasl-repo test e2e demo})만 명령줄로 켠다(개발용 실행
     * {@code demo start}·{@code demo dev}는 켜지 않는다).
     */
    public static final String TEST_IDENTITY = "demo.member.test-identity";

    /**
     * 테스트용 본인인증 업체 연동. 개발 환경({@code kasl.environment=development})이고 {@link #TEST_IDENTITY}를 켰을 때만 등록한다(설정 파일에는 두지 않는다:
     * 평소의 개발 실행과 운영 설정에는 들어가지 않는다). 운영 환경에 등록되더라도 {@code testOnly()}라 앱이 시작하지 않는다.
     */
    @Bean
    @ConditionalOnProperty(name = "kasl.environment", havingValue = "development")
    @ConditionalOnBooleanProperty(TEST_IDENTITY)
    IdentityVerifier devIdentityVerifier() {
        return new DevIdentityVerifier();
    }
}
