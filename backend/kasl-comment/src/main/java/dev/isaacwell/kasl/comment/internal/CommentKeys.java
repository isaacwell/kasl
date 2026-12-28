package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.security.IpHasher;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * 댓글 모듈의 비밀번호 해시와 서명. 운영 비밀 값을 늘리지 않고 키는 모두 서버의 마스터 키에서 용도별로 파생한다:
 *
 * <ul>
 * <li>{@link #PASSWORD_SEAL_PURPOSE}: 비회원 비밀번호의 Argon2id 해시를 {@link Sealer}로 잠근다. 키를 해시에 섞지 않고 해시를 잠그는 까닭은 마스터 키를 변경해도
 * 비밀번호를 모르는 채로 새 키로 옮길 수 있기 때문이다. 댓글 id를 자리로 넣어 다른 댓글에 옮겨 붙인 값은 맞지 않는다.
 * <li>{@code kasl.comment.form-token}: 작성 표의 서명(최소 작성 시간).
 * <li>{@code kasl.comment.notice-off}: 알림 메일의 "알림 끄기" 링크의 서명(댓글 하나의 답글 알림, 글 하나의 댓글 알림).
 * <li>{@code kasl.comment.guest-state}: 비회원이 승인 대기인 자기 댓글의 상태만 확인하는 값의 서명.
 * <li>{@code kasl.comment.guest-email}: 비회원이 남긴 이메일을 지우는 링크의 서명.
 * <li>{@code kasl.comment.email-code}: 비회원이 남길 이메일의 인증 코드(행 id와 코드의 HMAC. 6자리는 키 없는 해시로는 곧 되짚힌다).
 * <li>{@code kasl.comment.delete-link-address}: 주소의 키 있는 해시: 삭제 확인 링크와 인증 코드 메일의 주소별 한도 키, 인증 코드 행의 주소. 횟수 제한 표와 인증 코드
 * 표에 주소가 남지 않고 되짚을 수 없게 한다.
 * <li>{@code kasl.comment.notice-recipient}: 알림 메일의 받는 사람마다 하루 상한을 세는 키(회원 번호나 주소의 HMAC).
 * </ul>
 *
 * <p>
 * 마스터 키를 변경하면 서명은 지금 키의 것만 맞는다: 열어 둔 댓글 폼은 다시 열어야 하고, 이미 보낸 메일의 "알림 끄기" 링크는 쓸 수 없다(회원은 로그인해 내 정보에서 끄고, 비회원은 다음 알림 메일의
 * 링크로 끈다). 승인 대기인 비회원 댓글의 상태 확인 값도 맞지 않아 쓴 탭에서 더 보이지 않는다. 이미 보낸 주소 지우기 링크도 쓸 수 없고, 입력 중이던 인증 코드는 맞지 않아 새 코드를 받아야 한다.
 */
public class CommentKeys {

    /** 비회원 비밀번호의 해시를 잠그는 키의 용도 이름. */
    public static final String PASSWORD_SEAL_PURPOSE = "kasl.comment.password";

    private static final String PASSWORD_COLUMN = "kasl.comment.password_hash";

    /** 통지용 이메일을 두는 열. */
    static final String EMAIL_COLUMN = "kasl.comment.guest_email";

    private static final String HMAC = "HmacSHA256";

    private final Sealer passwordSealer;

    private final byte[] formTokenKey;

    private final byte[] noticeOffKey;

    private final byte[] guestEmailKey;

    private final byte[] guestStateKey;

    private final Argon2Hashing argon2;

    private final IpHasher addressHasher;

    private final IpHasher recipientHasher;

    private final KeyedHasher emailCodeHasher;

    private final String burnHash;

    /**
     * @param keys
     *            서버의 마스터 키
     * @param argon2
     *            Argon2id 계산(동시 계산 상한을 회원 비밀번호와 나눠 쓴다)
     */
    public CommentKeys(ServerKeys keys, Argon2Hashing argon2) {
        this.passwordSealer = passwordSealer(keys);
        this.formTokenKey = keys.derive("kasl.comment.form-token");
        this.noticeOffKey = keys.derive("kasl.comment.notice-off");
        this.guestEmailKey = keys.derive("kasl.comment.guest-email");
        this.guestStateKey = keys.derive("kasl.comment.guest-state");
        this.argon2 = argon2;
        this.addressHasher = new IpHasher(keys, "kasl.comment.delete-link-address");
        this.recipientHasher = new IpHasher(keys, "kasl.comment.notice-recipient");
        this.emailCodeHasher = new KeyedHasher(keys, "kasl.comment.email-code");
        this.burnHash = argon2.encode("kasl-comment-burn");
    }

    /**
     * 비회원 비밀번호의 해시를 잠그는 것.
     */
    public static Sealer passwordSealer(ServerKeys keys) {
        return new Sealer(keys, PASSWORD_SEAL_PURPOSE, PASSWORD_COLUMN);
    }

    /**
     * 통지용 이메일을 잠그는 것.
     */
    public static Sealer emailSealer(ServerKeys keys) {
        return new Sealer(keys, "kasl.comment.seal", EMAIL_COLUMN);
    }

    /**
     * 주소의 키 있는 해시(주소별 한도의 키, 인증 코드 행의 주소): 앞뒤 빈칸을 떼고 소문자로 바꾼 주소의 HMAC-SHA256(16진수 64자).
     */
    public String addressKey(String email) {
        return addressHasher.hash(email.strip()
                .toLowerCase(Locale.ROOT));
    }

    /**
     * 비회원 비밀번호의 Argon2id 해시. 저장할 때는 {@link #sealPassword}로 잠근다.
     */
    public String hashPassword(String password) {
        return argon2.encode(password);
    }

    /**
     * 비밀번호 해시의 저장 값.
     *
     * @param commentId
     *            댓글 id
     * @param hash
     *            {@link #hashPassword}의 결과
     */
    public String sealPassword(long commentId, String hash) {
        return passwordSealer.seal(PASSWORD_COLUMN, passwordContext(commentId), hash);
    }

    /** 비밀번호 해시를 잠글 때의 자리. 다시 잠글 때는 행에서 읽은 댓글 id를 그대로 준다. */
    public static String passwordContext(@Nullable Object commentId) {
        return "comment-password:" + commentId;
    }

    /**
     * 비밀번호가 저장 값과 맞는지. 저장 값이 없거나 풀리지 않으면 거짓이고, 그때도 해시 한 번만큼의 시간을 써서 응답 시간으로 구분되지 않게 한다.
     */
    public boolean matchesPassword(long commentId, String password, @Nullable String stored) {
        Optional<String> hash = stored == null
                ? Optional.empty()
                : passwordSealer.open(passwordContext(commentId), stored);
        boolean matches = argon2.matches(password, hash.orElse(burnHash));
        return hash.isPresent() && matches;
    }

    /**
     * 작성 표: {@code <발급 시각(밀리초)>.<서명>}. 서명은 종류·글 id·발급 시각의 HMAC이다. 기한은 없다(오래 쓰는 사람을 막지 않는다).
     */
    public String formToken(String type, long id, Instant issuedAt) {
        long millis = issuedAt.toEpochMilli();
        return millis + "." + sign(formTokenKey, type + ":" + id + ":" + millis);
    }

    /**
     * 작성 표를 읽는다. 서명이 맞지 않으면 비어 있다.
     *
     * @return 발급 시각
     */
    public Optional<Instant> readFormToken(@Nullable String token, String type, long id) {
        if (token == null) {
            return Optional.empty();
        }
        int dot = token.indexOf('.');
        if (dot < 1) {
            return Optional.empty();
        }
        long millis;
        try {
            millis = Long.parseLong(token.substring(0, dot));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        String expected = sign(formTokenKey, type + ":" + id + ":" + millis);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), token.substring(dot + 1)
                .getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        return Optional.of(Instant.ofEpochMilli(millis));
    }

    /**
     * 알림 메일의 받는 사람마다 하루 상한을 세는 키(HMAC-SHA256, 16진수 64자).
     *
     * @param who
     *            {@code member:<회원 id>}나 {@code guest:<소문자 주소>}
     */
    public String noticeRecipientKey(String who) {
        return recipientHasher.hash(who);
    }

    /**
     * 댓글 하나의 답글 알림을 끄는 링크의 값: {@code c<댓글 id>.<서명>}. 그 댓글의 알림을 끄는 일만 한다(기한 없음, 저장하지 않는다).
     */
    public String commentNoticeOffToken(long commentId) {
        return "c" + commentId + "." + sign(noticeOffKey, "notice-off:c:" + commentId);
    }

    /**
     * 글 하나의 댓글 알림을 끄는 링크의 값: {@code p<묶음 id>.<서명>}. 그 글의 알림을 끄는 일만 한다(기한 없음, 저장하지 않는다).
     */
    public String postNoticeOffToken(long threadId) {
        return "p" + threadId + "." + sign(noticeOffKey, "notice-off:p:" + threadId);
    }

    /**
     * 알림 끄기 링크의 값을 읽는다. 서명이 맞지 않으면 비어 있다.
     */
    public Optional<NoticeOff> readNoticeOffToken(@Nullable String token) {
        if (token == null || token.isEmpty()) {
            return Optional.empty();
        }
        char kind = token.charAt(0);
        if (kind != 'c' && kind != 'p') {
            return Optional.empty();
        }
        return readSigned(noticeOffKey, "notice-off:" + kind + ":", token.substring(1))
                .map(id -> new NoticeOff(kind == 'p', id));
    }

    /**
     * 알림 끄기 링크가 가리키는 것.
     *
     * @param post
     *            글의 댓글 알림이면 참, 댓글의 답글 알림이면 거짓
     * @param id
     *            글이면 묶음 id, 댓글이면 댓글 id
     */
    public record NoticeOff(boolean post, long id) {
    }

    /**
     * 비회원이 남길 이메일의 인증 코드의 해시(HMAC-SHA256, 16진수 64자). 행 id를 넣어 다른 행에 옮겨 붙인 값은 맞지 않는다. 지금 마스터 키만 본다: 코드의 수명이 짧아 마스터 키를
     * 변경하면 새 코드를 받으면 된다.
     */
    public String emailCodeHash(long rowId, String code) {
        return emailCodeHasher.hash(rowId + ":" + code);
    }

    /**
     * 비회원이 남긴 이메일을 지우는 링크의 값: {@code <댓글 id>.<서명>}. 주소를 지우는 일만 한다.
     */
    public String emailRemoveToken(long commentId) {
        return commentId + "." + sign(guestEmailKey, "remove:" + commentId);
    }

    /** 이메일 지우기 링크의 값을 읽는다: 댓글 id. 서명이 맞지 않으면 비어 있다. */
    public Optional<Long> readEmailRemoveToken(@Nullable String token) {
        return readSigned(guestEmailKey, "remove:", token);
    }

    /**
     * 비회원이 자기 댓글의 상태만 확인하는 값: {@code <기한(밀리초)>.<서명>}. 서명은 댓글 id와 기한의 HMAC이다. 본문을 읽거나 고치고 지우는 일에는 쓰지 못한다. 저장하지 않는다.
     */
    public String guestStateToken(long commentId, Instant expiresAt) {
        long millis = expiresAt.toEpochMilli();
        return millis + "." + sign(guestStateKey, "state:" + commentId + ":" + millis);
    }

    /** 상태 확인 값이 그 댓글의 것이고 기한 안인지. */
    public boolean matchesGuestState(@Nullable String token, long commentId, Instant now) {
        return readSigned(guestStateKey, "state:" + commentId + ":", token)
                .filter(expiresAt -> expiresAt > now.toEpochMilli())
                .isPresent();
    }

    /** {@code <번호>.<서명>}을 읽는다. 서명은 용도 글자 뒤에 id를 붙인 값의 것이라 다른 용도의 값은 맞지 않는다. */
    private static Optional<Long> readSigned(byte[] key, String prefix, @Nullable String token) {
        if (token == null) {
            return Optional.empty();
        }
        int dot = token.indexOf('.');
        if (dot < 1) {
            return Optional.empty();
        }
        long id;
        try {
            id = Long.parseLong(token.substring(0, dot));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        String expected = sign(key, prefix + id);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), token.substring(dot + 1)
                .getBytes(StandardCharsets.UTF_8)) ? Optional.of(id) : Optional.empty();
    }

    /**
     * 일회용 값의 SHA-256(16진수). DB에는 이것만 둔다.
     */
    public static String sha256(String token) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private static String sign(byte[] key, String value) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(mac(key, value));
    }

    private static byte[] mac(byte[] key, String value) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다", e);
        }
    }

    @Override
    public String toString() {
        return "CommentKeys[****]";
    }
}
