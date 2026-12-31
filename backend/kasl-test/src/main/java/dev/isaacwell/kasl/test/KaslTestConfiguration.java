package dev.isaacwell.kasl.test;

import java.time.Clock;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.settings.Settings;
import org.springframework.aop.Advisor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Role;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 통합 테스트에 공통으로 들어가는 빈. {@code @KaslIntegrationTest}가 가져온다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class KaslTestConfiguration {

    /**
     * 코어의 기본 {@code Clock} 대신 쓰는 시계. 테스트가 주입받아 시간을 옮긴다.
     */
    @Bean
    MutableClock clock() {
        return new MutableClock();
    }

    /**
     * 메일을 실제로 보내지 않고 모아 두는 발송 수단. 테스트가 주입받아 보낸 메일을 꺼내 본다.
     */
    @Bean
    CapturedMails capturedMails() {
        return new CapturedMails();
    }

    /**
     * EICAR 테스트 문자열만 잡는 테스트용 악성프로그램 검사기. 테스트가 주입받아 "검사 불가"와 "검사할 수 없는 파일"을 흉내 낸다.
     */
    @Bean
    FakeMalwareScanner fakeMalwareScanner() {
        return new FakeMalwareScanner();
    }

    /**
     * imaging 컨테이너 없이 이미지를 다루는 테스트용 이미지 처리기. 디코딩하지 않고 원본을 그대로 결과로 삼는다. 테스트가 주입받아 "imaging이 멈춤"을 흉내 낸다.
     */
    @Bean
    FakeImageProcessor fakeImageProcessor() {
        return new FakeImageProcessor();
    }

    /**
     * 캐시를 실제로 지우지 않고 받은 주소를 모아 두는 캐시 퍼지. 테스트가 주입받아 무엇을 지웠는지 본다.
     */
    @Bean
    RecordingCachePurger recordingCachePurger() {
        return new RecordingCachePurger();
    }

    /**
     * 외부 서버의 이벤트를 처리한 직후에 실패하게 만드는 도우미. 계약 테스트가 사용한다.
     */
    @Bean
    InboundFailures inboundFailures() {
        return new InboundFailures();
    }

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor inboundFailuresAdvisor(InboundFailures failures) {
        return InboundFailures.advisor(failures);
    }

    /**
     * 문서를 올리고 글에 연결하는 도우미. 쓰는 테스트가 있을 때만 만들어진다.
     */
    @Bean
    @Lazy
    TestFiles testFiles(FileUploads uploads, StoredFiles files, FileStore store) {
        return new TestFiles(uploads, files, store);
    }

    /**
     * 필요한 권한만 가진 계정으로 실제 경로를 거쳐 로그인하는 도우미. 쓰는 테스트가 있을 때만 만들어진다.
     */
    @Bean
    @Lazy
    AdminTestClient adminTestClient(MockMvc mockMvc, AdminAccounts accounts, AdminRoles roles, Clock clock,
            ObjectProvider<PolicyDocuments> documents, ObjectProvider<Settings> settings) {
        return new AdminTestClient(mockMvc, accounts, roles, clock, documents::getObject, settings::getObject);
    }
}
