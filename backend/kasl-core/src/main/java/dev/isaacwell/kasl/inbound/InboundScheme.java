package dev.isaacwell.kasl.inbound;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Duration;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;

/**
 * 외부 서버의 요청을 확인하는 방식의 선언({@link InboundVerifier#scheme}). 업체의 규격에 맞는 것 하나를 선택하고, 안전성이 낮은 방식은 이유를 함께 적는다.
 *
 * <ul>
 * <li>{@link #signed}: 서명과 서명 시각이 있다. 먼저 검토할 방식이다.
 * <li>{@link #signedWithoutTimestamp}: 서명이나 비밀 값은 있지만 서명 시각이 없다.
 * <li>{@link #lookup}: 서명이 없어 업체의 조회 API로 사실을 확인한다.
 * </ul>
 *
 * <p>
 * 값은 변경되지 않는다. 아래 메소드는 바뀐 선언을 새로 돌려준다.
 */
public final class InboundScheme {

    private static final Duration DEFAULT_TOLERANCE = Duration.ofMinutes(5);

    private static final Duration MIN_TOLERANCE = Duration.ofMinutes(1);

    private static final Duration MAX_TOLERANCE = Duration.ofMinutes(60);

    private static final int MAX_BODY_LENGTH = 1000;

    private static final Pattern DEVELOPMENT_SECRET = Pattern.compile("[\\x21-\\x7E]{32,512}");

    private final Kind kind;

    private final Duration tolerance;

    private final boolean issuedSecret;

    private final boolean sharedSecret;

    private final MediaType successType;

    private final String successBody;

    private final @Nullable String developmentSecret;

    private InboundScheme(Kind kind, Duration tolerance, boolean issuedSecret, boolean sharedSecret,
            MediaType successType, String successBody, @Nullable String developmentSecret) {
        this.kind = kind;
        this.tolerance = tolerance;
        this.issuedSecret = issuedSecret;
        this.sharedSecret = sharedSecret;
        this.successType = successType;
        this.successBody = successBody;
        this.developmentSecret = developmentSecret;
    }

    /**
     * 서명과 서명 시각을 확인한다. 서명 시각이 지금과 5분 넘게 차이 나면 거부한다({@link #tolerance}). 서명 시각은 서명 대상에 포함된 값이어야 한다: 포함되지 않은 시각은 누구나 변경할
     * 수 있다.
     */
    public static InboundScheme signed() {
        return create(Kind.SIGNED, true);
    }

    /**
     * 서명이나 비밀 값은 확인하지만 서명 시각이 없다. 중복 기록의 보관 기간({@code kasl.inbound.event-retention}, 기본 30일)이 지난 재전송은 확인할 수 없으므로 같은 요청을
     * 다시 처리해도 결과가 같게 구현한다.
     *
     * @param reason
     *            서명 시각을 확인할 수 없는 이유(예: 업체의 규격에 시각이 없음)
     */
    public static InboundScheme signedWithoutTimestamp(String reason) {
        requireReason(reason);
        return create(Kind.SIGNED_WITHOUT_TIMESTAMP, true);
    }

    /**
     * 서명을 제공하지 않는 업체다. 받은 본문은 사실로 취급하지 않고 조회할 번호만 얻는 데 사용한다. {@link InboundVerifier#verify}가 업체의 조회 API를 호출하고, 처리 메소드에는
     * 조회로 확인한 내용({@link InboundCheck#confirmed})만 전달된다.
     *
     * <p>
     * 누구나 위조한 요청을 보낼 수 있으므로 코어가 조회 횟수를 제한한다: 호출자의 한도({@link InboundCall#limit})를 조회하기 전에 집계하고, 확인되지 않은 요청과 이미 처리한 이벤트의
     * 요청은 IP마다 제한한다.
     *
     * @param reason
     *            서명을 확인할 수 없는 이유(예: 업체가 통지에 서명을 제공하지 않음)
     */
    public static InboundScheme lookup(String reason) {
        requireReason(reason);
        return create(Kind.LOOKUP, false);
    }

    private static InboundScheme create(Kind kind, boolean sharedSecret) {
        return new InboundScheme(kind, DEFAULT_TOLERANCE, false, sharedSecret, MediaType.TEXT_PLAIN, "", null);
    }

    /**
     * 서명 시각과 지금의 차이를 허용하는 시간. {@link #signed}에서만 정한다.
     *
     * @param allowed
     *            1분부터 60분까지
     */
    public InboundScheme tolerance(Duration allowed) {
        if (kind != Kind.SIGNED) {
            throw new IllegalStateException("서명 시각의 허용 시간은 signed()에서만 정합니다");
        }
        if (allowed.compareTo(MIN_TOLERANCE) < 0 || allowed.compareTo(MAX_TOLERANCE) > 0) {
            throw new IllegalArgumentException("서명 시각의 허용 시간은 1분부터 60분까지입니다: " + allowed);
        }
        return new InboundScheme(kind, allowed, issuedSecret, sharedSecret, successType, successBody,
                developmentSecret);
    }

    /**
     * 비밀 값을 업체가 발급해 길이를 정할 수 없다. 이때는 16자부터 허용한다. 직접 정하는 비밀 값은 32자 이상이어야 한다.
     */
    public InboundScheme issuedSecret() {
        requireSharedSecret();
        return new InboundScheme(kind, tolerance, true, true, successType, successBody, developmentSecret);
    }

    /**
     * 업체의 공개 키로 서명을 확인하는 등 나누어 가진 비밀 값이 없다. 비밀 값의 설정을 요구하지 않는다.
     *
     * @param reason
     *            비밀 값 없이 보낸 쪽을 확인할 수 있는 이유
     */
    public InboundScheme withoutSharedSecret(String reason) {
        requireReason(reason);
        requireSharedSecret();
        return new InboundScheme(kind, tolerance, false, false, successType, successBody, null);
    }

    /**
     * 처리했을 때 돌려줄 응답의 본문. 업체가 정해진 글을 요구할 때만 정한다. 이미 처리한 이벤트에도 같은 본문으로 답한다.
     *
     * @param type
     *            본문의 형식(예: {@code MediaType.TEXT_PLAIN})
     * @param body
     *            본문
     */
    public InboundScheme successBody(MediaType type, String body) {
        if (body.isEmpty() || body.length() > MAX_BODY_LENGTH) {
            throw new IllegalArgumentException("성공 응답의 본문은 1자부터 " + MAX_BODY_LENGTH + "자까지입니다");
        }
        return new InboundScheme(kind, tolerance, issuedSecret, sharedSecret, Objects.requireNonNull(type), body,
                developmentSecret);
    }

    /**
     * 개발 환경({@code kasl.environment=development})에서 비밀 값을 설정하지 않았을 때 대신 사용할 값. 모듈의 모의 연동이 설정 없이 동작하게 할 때 사용한다. 코드에 있어
     * 누구나 알 수 있는 값이므로 운영 환경에서는 사용하지 않는다: 비밀 값이 없으면 시작하지 않고, 설정한 비밀 값이 이 값과 같아도 시작하지 않는다.
     *
     * @param secret
     *            공백 없는 영문·숫자·기호 32자 이상
     */
    @ModuleApi
    public InboundScheme developmentSecret(String secret) {
        if (!sharedSecret) {
            throw new IllegalStateException("비밀 값이 없는 방식에는 개발용 비밀 값을 선언하지 않습니다");
        }
        if (!DEVELOPMENT_SECRET.matcher(secret)
                .matches()) {
            throw new IllegalArgumentException("개발용 비밀 값은 공백 없는 영문, 숫자, 기호 32~512자여야 합니다");
        }
        return new InboundScheme(kind, tolerance, issuedSecret, true, successType, successBody, secret);
    }

    private void requireSharedSecret() {
        if (!sharedSecret) {
            throw new IllegalStateException("비밀 값이 없는 방식입니다. issuedSecret()과 withoutSharedSecret()은 함께 선언하지 않습니다");
        }
        if (issuedSecret) {
            throw new IllegalStateException("비밀 값의 선언은 한 번만 합니다");
        }
    }

    private static void requireReason(@Nullable String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("이 방식을 선택한 이유를 작성하세요");
        }
    }

    /** 방식. */
    @ModuleApi
    public Kind kind() {
        return kind;
    }

    /** 서명 시각의 허용 시간. */
    @ModuleApi
    public Duration tolerance() {
        return tolerance;
    }

    /** 비밀 값을 업체가 발급하는지. */
    @ModuleApi
    public boolean hasIssuedSecret() {
        return issuedSecret;
    }

    /** 비밀 값을 나누어 가지는지. */
    @ModuleApi
    public boolean hasSharedSecret() {
        return sharedSecret;
    }

    /** 개발 환경에서만 사용할 비밀 값. 선언하지 않았으면 {@code null}. */
    @ModuleApi
    public @Nullable String developmentSecret() {
        return developmentSecret;
    }

    /** 성공 응답의 형식. */
    @ModuleApi
    public MediaType successType() {
        return successType;
    }

    /** 성공 응답의 본문. 정하지 않았으면 빈 글. */
    @ModuleApi
    public String successBody() {
        return successBody;
    }

    /** 확인하는 방식. */
    @ModuleApi
    public enum Kind {

        /** 서명과 서명 시각. */
        SIGNED,

        /** 서명만. */
        SIGNED_WITHOUT_TIMESTAMP,

        /** 업체의 조회 API. */
        LOOKUP
    }
}
