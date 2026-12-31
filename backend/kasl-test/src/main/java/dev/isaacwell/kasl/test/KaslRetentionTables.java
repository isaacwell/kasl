package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyTables;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionTableCheck;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 테스트 DB의 테이블과 테이블의 보관 성격 선언({@link RetentionTables})을 맞춰 보는 도우미.
 *
 * <p>
 * 운영과 개발 PC의 앱은 시작할 때 같은 검사를 한다. {@code kasl-test}는 한 JVM의 테스트 앱 여럿이 한 DB를 함께 쓰므로 시작할 때의 검사를
 * 끄고({@code kasl.retention.table-check=false}), 사이트의 시작 계약 테스트({@link SiteStartupTest})와 모듈의 테스트가 이 도우미로 따로 검사한다. 테스트
 * DB에는 그 JVM의 모든 테스트 앱의 테이블이 있으므로, 이 도우미를 부르는 테스트 앱은 테스트 전용 테이블도 선언한다.
 *
 * <pre>
 * assertThat(KaslRetentionTables.findProblems(applicationContext)).isEmpty();
 * </pre>
 */
public final class KaslRetentionTables {

    private KaslRetentionTables() {
    }

    /**
     * 선언 없는 테이블, 선언했지만 없는 테이블, 두 번 선언한 테이블, 등록하지 않은 종류를 가리킨 선언, DB에 없거나 선언 없는 회원 전용 글의 테이블을 설명하는 문장들. 없으면 빈 목록.
     *
     * @param context
     *            {@code @KaslIntegrationTest}가 띄운 앱 컨텍스트
     */
    public static List<String> findProblems(ApplicationContext context) {
        List<ContentType<?>> contentTypes = new ArrayList<>();
        for (Object type : context.getBeansOfType(ContentType.class)
                .values()) {
            contentTypes.add((ContentType<?>) type);
        }
        return RetentionTableCheck.findProblems(context.getBean(JdbcClient.class), declarations(context),
                List.copyOf(context.getBeansOfType(RetentionHoldType.class)
                        .values()),
                contentTypes, membersOnlyTables(context));
    }

    /**
     * {@code notHeld}로 선언한 테이블 가운데 개인정보나 사람이 작성한 글이 들어갈 수 있는 긴 글 열을 설명하는 문장들. 없으면 빈 목록. 앱은 경고로만 알리므로, 새 사이트는 테스트에서 비어
     * 있는지 확인하면 빠뜨리지 않는다. 열마다 이유를 적으면({@link RetentionTables#withTextColumns}) 목록에서 빠진다.
     *
     * @param context
     *            {@code @KaslIntegrationTest}가 실행한 앱 컨텍스트
     */
    public static List<String> findTextColumnWarnings(ApplicationContext context) {
        return RetentionTableCheck.findTextColumnWarnings(context.getBean(JdbcClient.class), declarations(context));
    }

    private static List<RetentionTables> declarations(ApplicationContext context) {
        List<RetentionTables> declared = new ArrayList<>(context.getBeansOfType(RetentionTables.class)
                .values());
        for (TradeRecordSource source : context.getBeansOfType(TradeRecordSource.class)
                .values()) {
            declared.add(source.retentionTables());
        }
        return declared;
    }

    private static Map<String, String> membersOnlyTables(ApplicationContext context) {
        MembersOnlyTables tables = context.getBeanProvider(MembersOnlyTables.class)
                .getIfAvailable();
        return tables == null ? Map.of() : tables.tables();
    }
}
