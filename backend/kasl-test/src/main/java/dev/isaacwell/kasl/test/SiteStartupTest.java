package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.db.SchemaInspector;
import dev.isaacwell.kasl.db.SchemaViolation;
import dev.isaacwell.kasl.policy.PolicyFactLabels;
import dev.isaacwell.kasl.policy.PolicyFacts;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * 사이트 앱이 실제 PostgreSQL 위에서 뜨는지 확인하는 계약 테스트(코어·모듈·사이트의 스키마 변경, 자동 구성, 사이트 설정). 사이트의 테이블까지 넣어 덤프 계정({@code backup})의 읽기
 * 범위도 본다: 사이트가 새 테이블에서 권한을 거두고 덤프에서 빼지 않았거나({@code kasl.backup_exclude}), 세션 테이블을 읽게 만들면 실패한다. 모든 테이블에 보관 성격이 선언돼 있는지도
 * 본다({@link KaslRetentionTables}): 운영의 앱은 시작할 때 같은 검사를 한다. 사이트가 등록한 보류 종류와 고치는 경로가 있는 신고 대상마다 계약 테스트
 * ({@link HoldSnapshotContractTest}, {@link ReportEditContractTest})의 하위 클래스가 있는지도 본다({@link KaslContractCoverage}). 거래
 * 기록({@code TradeRecordSource})마다 {@link TradeRecordContractTest}(구매자 정보가 없는 표시·광고 기록은
 * {@link AdvertisementRecordContractTest})의, 개인정보 노출 점검에 글을 내주는 종류({@code ExposureSource})마다
 * {@link ExposureHiddenContractTest}의, 정보주체의 종류({@code DataSubjectKind})마다 {@link DataSubjectKindContractTest}의 하위 클래스가
 * 있는지도 같은 곳에서 본다. 외부 서버가 호출하는 주소({@code @InboundCall})마다 {@link InboundCallContractTest}나
 * {@link InboundLookupContractTest}의 하위 클래스가 있는지도 본다. 결제대행 업체의 구현({@code PaymentProvider})마다
 * {@link PaymentProviderContractTest}와, 정기 결제를 지원하면 {@link RecurringPaymentProviderContractTest}의 하위 클래스가 있는지도 본다.
 * 처리방침에 적히는 사실({@code PolicyFactProvider})마다 이름표가 있는지도 본다: 없으면 관리자 화면에 내부 이름이 보인다. 사이트의 테이블이 외래 키로 가리키는 KASL의 테이블이
 * {@code kasl.member (id)}뿐인지, 모든 외래 키에 인덱스가 있는지도 본다: 없으면 가리키는 행을 지울 때마다 그 테이블 전체를 읽는다. 일부러 두지 않은 곳은
 * {@code COMMENT ON CONSTRAINT <외래 키> ON <테이블> IS 'kasl:no-index <이유>'}로 이유를 적는다. 웹 서버 없이 도는 서버 명령 모드로도 앱이 시작하는지
 * 본다({@link KaslOpsModeStartup}): 웹에서만 있는 빈을 받는 컨트롤러가 있으면 실패한다.
 *
 * <p>
 * 사이트 플러그인({@code dev.isaacwell.kasl})의 {@code generateKaslSiteTests}가 이 클래스를 상속한 테스트를 만들어 넣는다. 사이트가 같은 계약을 상속한 테스트를 직접
 * 두면 만들지 않는다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class StartupTest extends SiteStartupTest {
 * }
 * </pre>
 */
public abstract class SiteStartupTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    @DisplayName("앱이 뜨고 상태 확인 주소가 200으로 답한다")
    void main_contextStarts_healthIsOk() throws Exception {
        // Given
        String path = "/health";

        // When
        int status = mockMvc.perform(MockMvcRequestBuilders.get(path))
                .andReturn()
                .getResponse()
                .getStatus();

        // Then
        assertThat(status).isEqualTo(200);
    }

    @Test
    @DisplayName("웹 서버 없이 도는 서버 명령 모드(--kasl.ops)로도 앱이 시작한다")
    void main_opsMode_contextStarts() {
        // Given
        ApplicationContext context = applicationContext;

        // When
        List<String> problems = KaslOpsModeStartup.findProblems(context);

        // Then
        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("코어·모듈·사이트의 모든 테이블에 자동 삭제 보류의 보관 성격이 선언돼 있다")
    void main_allTables_retentionDeclared() {
        // Given
        ApplicationContext context = applicationContext;

        // When
        List<String> problems = KaslRetentionTables.findProblems(context);

        // Then
        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("사이트가 등록한 보류 종류마다 사본 계약 테스트가, 고치는 경로가 있는 신고 대상마다 신고 중 수정 계약 테스트가, 노출 점검의 대상마다 숨긴 글의 자리 계약 테스트가, 외부 서버가 호출하는 주소마다 수신 계약 테스트가, 결제대행 업체의 구현마다 결제 계약 테스트가 있다")
    void main_siteExtensions_haveContractTests() {
        // Given
        ApplicationContext context = applicationContext;

        // When
        List<String> problems = KaslContractCoverage.findProblems(context);

        // Then
        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("처리방침의 설정 요약에 들어가는 사실마다 관리자가 읽는 이름표(kasl.policy.fact.<이름>)가 있다")
    void main_policyFacts_haveLabels() {
        // Given
        PolicyFactLabels labels = applicationContext.getBeanProvider(PolicyFactLabels.class)
                .getIfAvailable();
        PolicyFacts facts = applicationContext.getBeanProvider(PolicyFacts.class)
                .getIfAvailable();

        // When
        List<String> unlabeled = labels == null || facts == null ? List.of() : labels.unlabeled(facts.current());

        // Then
        assertThat(unlabeled).as("이름표가 없는 처리방침 사실. PolicyFactProvider를 등록한 모듈이나 사이트의 문구 사전에 kasl.policy.fact.<이름>을 두세요")
                .isEmpty();
    }

    @Test
    @DisplayName("사이트의 스키마 변경까지 적용한 DB에서 backup 역할이 덤프에서 빼지 않은 모든 테이블을 읽고, 뺀 테이블(세션 등)은 읽지 못한다")
    void migrate_siteSchema_backupReadScopeHolds() {
        // Given
        KaslTestDatabase database = KaslPostgres.shared()
                .database();
        SchemaInspector inspector = new SchemaInspector(database.superuserDataSource(), database.roles());

        // When
        List<SchemaViolation> violations = inspector.findBackupReadViolations();

        // Then
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("사이트의 테이블이 외래 키로 가리키는 KASL의 테이블은 kasl.member (id)뿐이다")
    void migrate_siteSchema_referencesOnlyMember() {
        // Given
        KaslTestDatabase database = KaslPostgres.shared()
                .database();
        SchemaInspector inspector = new SchemaInspector(database.superuserDataSource(), database.roles());

        // When
        List<SchemaViolation> violations = inspector.findSiteForeignKeys();

        // Then
        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("코어·모듈·사이트의 외래 키마다 그 열로 시작하는 인덱스가 있거나, 두지 않은 이유가 적혀 있다")
    void migrate_siteSchema_foreignKeysIndexed() {
        // Given
        KaslTestDatabase database = KaslPostgres.shared()
                .database();
        SchemaInspector inspector = new SchemaInspector(database.superuserDataSource(), database.roles());

        // When
        List<SchemaViolation> violations = inspector.findForeignKeysWithoutIndex();

        // Then
        assertThat(violations).isEmpty();
    }
}
