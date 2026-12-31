package dev.isaacwell.kasl.test;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AliasFor;
import org.springframework.test.context.ContextConfiguration;

/**
 * KASL 통합 테스트. 이 애너테이션 하나로 다음이 켜진다.
 *
 * <ul>
 * <li>{@code @SpringBootTest}: 사이트 앱 전체를 띄운다.
 * <li>{@link KaslPostgres}: JVM마다 하나인 PostgreSQL 18 컨테이너. 부트스트랩과 스키마 변경이 적용돼 있고 앱은 {@code app} 계정으로 접속한다.
 * <li>{@link MutableClock}: {@code Clock} 빈을 테스트가 옮길 수 있는 시계로 바꾼다.
 * <li>{@code MockMvc}: 웹 요청을 코어의 보안 필터(경로 규칙, CSRF, 보안 헤더, 횟수 제한)와 세션 필터까지 거쳐 보낸다. 서버를 띄우지 않으므로 요청의 원격 주소를 테스트가 정할 수
 * 있다(신뢰 프록시 테스트). 쿠키는 자동으로 이어지지 않으니 앞 응답의 쿠키를 다음 요청에 직접 싣는다. 테스트가 실패해도 요청과 응답의 내용은 출력하지 않는다. 확인할 때만 그 테스트의
 * {@code properties}에 {@code "spring.test.mockmvc.print=default"}를 넣는다.
 * </ul>
 *
 * <p>
 * 데이터는 테스트끼리 자동으로 지워지지 않는다. 필요한 테스트가 앞에서 {@link KaslTestDatabase#truncateAll(String...)}과 {@link MutableClock#reset()}을
 * 부른다.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@SpringBootTest
@AutoConfigureMockMvc
@ContextConfiguration(initializers = KaslPostgresInitializer.class)
@Import(KaslTestConfiguration.class)
public @interface KaslIntegrationTest {

    /**
     * 앱의 설정 클래스. 비워 두면 테스트 클래스의 패키지에서 위로 올라가며 {@code @SpringBootApplication}을 찾는다.
     */
    @AliasFor(annotation = SpringBootTest.class, attribute = "classes")
    Class<?>[] classes() default {};

    /**
     * 이 테스트에만 줄 설정({@code key=value}).
     */
    @AliasFor(annotation = SpringBootTest.class, attribute = "properties")
    String[] properties() default {};

    /**
     * 웹 환경. 실제 포트로 요청을 보내는 테스트는 {@code RANDOM_PORT}를 쓴다.
     */
    @AliasFor(annotation = SpringBootTest.class, attribute = "webEnvironment")
    WebEnvironment webEnvironment() default WebEnvironment.MOCK;
}
