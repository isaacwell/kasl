package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.core.ApiException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 댓글 API가 던지는 오류. 화면이 글을 읽지 않고 써야 하는 값(남은 횟수, 풀리는 시각 등)은 응답의 속성으로 싣는다.
 */
public final class CommentException extends ApiException {

    private static final long serialVersionUID = 1L;

    private final transient Map<String, Object> properties;

    private CommentException(HttpStatus status, String code, String messageKey, Map<String, Object> properties,
            Object... arguments) {
        super(status, code, messageKey, arguments);
        this.properties = Map.copyOf(properties);
    }

    /** 회원만 받는 글에 비회원이 썼다(403 {@code comment-audience}). */
    public static CommentException audience() {
        return new CommentException(HttpStatus.FORBIDDEN, "comment-audience", "kasl.comment.error.audience", Map.of());
    }

    /** 댓글을 쓴 회원과 지금 로그인한 회원이 다르다(409 {@code writer-changed}). 회원 글의 같은 오류와 이름이 같다. */
    public static CommentException writerChanged() {
        return new CommentException(HttpStatus.CONFLICT, "writer-changed", "kasl.comment.error.writer-changed", Map
                .of());
    }

    /** 댓글을 닫은 글(409 {@code comments-closed}). */
    public static CommentException closed() {
        return new CommentException(HttpStatus.CONFLICT, "comments-closed", "kasl.comment.error.closed", Map.of());
    }

    /** 원 댓글의 답글이 상한에 이르렀다(409 {@code comment-reply-limit}). */
    public static CommentException replyLimit(int limit) {
        return new CommentException(HttpStatus.CONFLICT, "comment-reply-limit", "kasl.comment.error.reply-limit",
                Map.of("limit", limit), limit);
    }

    /** 비밀번호가 틀렸다(403 {@code comment-password}). */
    public static CommentException password(int remaining) {
        return new CommentException(HttpStatus.FORBIDDEN, "comment-password", "kasl.comment.error.password",
                Map.of("remaining", remaining), remaining);
    }

    /** 비밀번호 확인이 잠겼다(429 {@code comment-password-locked}). */
    public static CommentException passwordLocked(Instant until) {
        return new CommentException(HttpStatus.TOO_MANY_REQUESTS, "comment-password-locked",
                "kasl.comment.error.password-locked", Map.of("lockedUntil", until.toString()));
    }

    /** 개인정보로 보이는 글이 있다(422 {@code comment-personal-data}). 화면이 먼저 경고하고, 그대로 보내면 승인 대기로 받는다. */
    public static CommentException personalData(List<String> kinds) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("kinds", List.copyOf(kinds));
        return new CommentException(HttpStatus.UNPROCESSABLE_CONTENT, "comment-personal-data",
                "kasl.comment.error.personal-data", properties);
    }

    /** 이메일을 적었는데 이 브라우저가 인증하지 않은 주소다(409 {@code comment-email-unverified}). 화면이 인증 코드 단계로 간다. */
    public static CommentException emailUnverified() {
        return new CommentException(HttpStatus.CONFLICT, "comment-email-unverified",
                "kasl.comment.error.email-unverified", Map.of());
    }

    /** 이메일 인증 코드가 틀렸다(400 {@code code-invalid}). 회원의 코드와 같은 이름이라 화면의 코드 단계가 함께 읽는다. */
    public static CommentException codeInvalid(int attemptsLeft) {
        return new CommentException(HttpStatus.BAD_REQUEST, "code-invalid", "kasl.comment.error.code-invalid",
                Map.of("attemptsLeft", attemptsLeft), attemptsLeft);
    }

    /** 쓸 수 있는 인증 코드가 없다(400 {@code code-expired}): 기한, 다 틀림, 다른 브라우저, 이미 맞힘. */
    public static CommentException codeExpired() {
        return new CommentException(HttpStatus.BAD_REQUEST, "code-expired", "kasl.comment.error.code-expired", Map
                .of());
    }

    /** 인증 코드를 더 연장할 수 없다(409 {@code code-extension-limit}). */
    public static CommentException codeExtensionLimit(int limit) {
        return new CommentException(HttpStatus.CONFLICT, "code-extension-limit",
                "kasl.comment.error.code-extension-limit", Map.of("limit", limit), limit);
    }

    @Override
    public Map<String, Object> properties() {
        return properties;
    }
}
