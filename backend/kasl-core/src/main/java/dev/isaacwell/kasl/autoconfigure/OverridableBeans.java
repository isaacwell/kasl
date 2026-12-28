package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.files.CachePurger;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.ImageIngest;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.mail.MailSender;
import java.time.Clock;
import java.util.List;
import net.javacrumbs.shedlock.core.LockProvider;

/**
 * 사이트가 덮어쓸 수 있는 KASL 빈의 닫힌 목록 (Spring Boot의 {@code @ConditionalOnMissingBean}에 해당).
 *
 * <p>
 * KASL의 자동 구성은 몇몇 빈을 "사이트에 같은 타입의 빈이 없을 때만" 만든다. 사이트가 그 타입의 빈을 두면 KASL의 것 대신 사이트의 것이 쓰인다. 그 가운데 사이트가 바꿔도 되는 것은 이 목록뿐이다.
 *
 * <ul>
 * <li>목록 밖의 빈(예: 감사 로그의 요청 문맥)을 사이트가 덮어쓰면 앱은 뜨지만 시작할 때 경고를 남긴다. 다음 버전에서 그 자리가 없어지거나 뜻이 바뀌어도 알리지 않는다.
 * <li>보안 빈({@link #FORBIDDEN_TYPE_NAMES}: 인증 관리자, 인증 정보 저장소, 세션 쿠키, 관리자 권한 판정, 패스키 검증)은 덮어쓰면 앱이 시작하지 않는다. 보안 설정
 * ({@code SecurityFilterChain})을 사이트가 두지 못하는 것과 같은 규칙이다.
 * <li>사이트가 어느 빈을 덮어썼는지는 {@code ./kasl site conditions}({@code --kasl.mode=conditions})가 보인다.
 * </ul>
 *
 * <p>
 * KASL 코드(패키지 {@code dev.isaacwell.kasl})가 정의한 빈은 덮어쓰기로 보지 않는다. {@code kasl-test}가 테스트용으로 바꿔 끼우는 시계·검사기·이미지 처리기도 같다.
 */
public final class OverridableBeans {

    /** 덮어쓸 수 있는 빈의 타입과 용도. */
    public record Entry(Class<?> type, String purpose) {
    }

    /** 덮어쓸 수 있는 빈. 순서는 문서의 표와 같다. */
    public static final List<Entry> ALLOWED = List.of(
            new Entry(Clock.class, "현재 시각의 출처. 기본은 UTC 시스템 시계"),
            new Entry(FileStore.class, "업로드 파일의 저장소. 기본은 서버 폴더(kasl.files.dir)"),
            new Entry(MalwareScanner.class, "업로드 파일의 악성 코드 검사. 기본은 clamd. 운영 환경은 테스트 전용 구현을 받지 않습니다"),
            new Entry(ImageProcessor.class, "이미지 변환. 기본은 imgproxy. 운영 환경은 테스트 전용 구현을 받지 않습니다"),
            new Entry(ImageIngest.class, "업로드한 이미지를 사본 폭에 맞춰 받는 방법"),
            new Entry(CachePurger.class, "CDN 캐시 비우기. 기본은 kasl.cache-purge.provider(운영 환경은 꼭 적으세요)"),
            new Entry(MailSender.class, "메일 보내기. 기본은 SMTP"),
            new Entry(LockProvider.class, "예약 작업의 잠금(ShedLock). 기본은 kasl.shedlock 테이블"));

    /**
     * 사이트가 덮어쓰면 앱이 시작하지 않는 보안 빈의 타입 이름. 내부 타입도 있어 이름으로 적는다.
     */
    public static final List<String> FORBIDDEN_TYPE_NAMES = List.of(
            "org.springframework.security.authentication.AuthenticationManager",
            "org.springframework.security.web.context.SecurityContextRepository",
            "org.springframework.session.web.http.CookieSerializer",
            "dev.isaacwell.kasl.security.AdminPermissionEvaluator",
            "dev.isaacwell.kasl.auth.internal.PasskeyVerifier");

    private OverridableBeans() {
    }

    /** 사이트가 덮어써도 되는 타입인가. */
    public static boolean isAllowed(Class<?> type) {
        return ALLOWED.stream()
                .anyMatch(entry -> entry.type()
                        .equals(type));
    }

    /** 사이트가 덮어쓰면 안 되는 보안 타입인가. */
    public static boolean isForbidden(Class<?> type) {
        return FORBIDDEN_TYPE_NAMES.contains(type.getName());
    }
}
