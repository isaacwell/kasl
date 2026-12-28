package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.TextInputs;
import dev.isaacwell.kasl.exposure.ExposureDetector;
import dev.isaacwell.kasl.exposure.ExposureFinding;
import dev.isaacwell.kasl.html.PersonalDataKind;
import dev.isaacwell.kasl.html.PersonalDataPatterns;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 도배 방지. 외부 캡차 없이 여러 겹으로 막고, <b>애매하면 버리지 않고 승인 대기로 보낸다</b>(정상 글이 조용히 사라지지 않게): 금지어, 링크 수, 빠른 작성, 개인정보 패턴, 막은 방문자. 금지어와
 * 막은 방문자의 관리도 여기서 한다. 부른 쪽의 트랜잭션 안에서 돈다.
 */
public class CommentGuards {

    /** 대기 까닭: 검토 방식이 "승인 뒤"다. */
    public static final String REVIEW = "review";

    /** 대기 까닭: 금지어. */
    public static final String BANNED_WORD = "banned-word";

    /** 대기 까닭: 링크가 많다. */
    public static final String LINKS = "links";

    /** 대기 까닭: 작성 화면을 연 뒤 너무 빨리 보냈다. */
    public static final String TOO_FAST = "too-fast";

    /** 대기 까닭: 개인정보로 보이는 글을 그대로 보냈다. */
    public static final String PERSONAL_DATA = "personal-data";

    /** 대기 까닭: 막은 방문자. */
    public static final String BLOCKED_VISITOR = "blocked-visitor";

    /** 막기 기한의 상한. 처리방침 사실 {@code comment.block-max}로도 나간다. */
    public static final int BLOCK_MAX_DAYS = 30;

    private final JdbcClient jdbcClient;

    private final AuditLog auditLog;

    private final CommentProperties properties;

    private final Clock clock;

    private final PersonalDataPatterns personalData = new PersonalDataPatterns();

    private final ExposureDetector exposureDetector;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param auditLog
     *            감사 로그
     * @param properties
     *            설정
     * @param clock
     *            현재 시각의 출처
     */
    public CommentGuards(JdbcClient jdbcClient, AuditLog auditLog, CommentProperties properties, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.auditLog = auditLog;
        this.properties = properties;
        this.clock = clock;
        this.exposureDetector = new ExposureDetector(clock);
    }

    /**
     * 글과 닉네임을 검사한다.
     *
     * @param body
     *            정규화한 본문
     * @param nickname
     *            비회원 닉네임(회원·관리자면 {@code null})
     * @param ipHash
     *            작성자 IP 해시(없으면 {@code null})
     * @param issuedAt
     *            작성 표의 발급 시각(수정이면 {@code null}: 빠른 작성을 보지 않는다)
     * @param personalDataConfirmed
     *            개인정보 경고를 본 뒤 그대로 보냈는지
     * @return 걸린 까닭과 금지어
     * @throws CommentException
     *             개인정보로 보이는 글을 아직 확인하지 않았을 때(422, 화면이 경고한다)
     */
    public Verdict check(String body, @Nullable String nickname, @Nullable String ipHash, @Nullable Instant issuedAt,
            boolean personalDataConfirmed) {
        List<String> reasons = new ArrayList<>();
        String word = bannedWordIn(body, nickname);
        if (word != null) {
            reasons.add(BANNED_WORD);
        }
        int links = CommentTexts.links(body)
                .size();
        if (links > properties.linkLimit()) {
            reasons.add(LINKS);
        }
        if (issuedAt != null && Duration.between(issuedAt, clock.instant())
                .compareTo(properties.minWriteTime()) < 0) {
            reasons.add(TOO_FAST);
        }
        Set<PersonalDataKind> kinds = personalDataKinds(body);
        if (!kinds.isEmpty()) {
            if (!personalDataConfirmed) {
                throw CommentException.personalData(kinds.stream()
                        .map(PersonalDataKind::name)
                        .sorted()
                        .toList());
            }
            reasons.add(PERSONAL_DATA);
        }
        if (ipHash != null && blocked(ipHash)) {
            reasons.add(BLOCKED_VISITOR);
        }
        return new Verdict(List.copyOf(reasons), word);
    }

    /**
     * 개인정보로 보이는 종류. 전화번호·이메일은 패턴 그대로 보고, 주민등록번호 같은 고유식별정보와 카드번호는 노출 검사기의 형식 검증(있는 날짜, 문맥어, 견본 값 제외)을 거친 것만 남겨 오탐을 줄인다.
     */
    private Set<PersonalDataKind> personalDataKinds(String body) {
        Set<PersonalDataKind> kinds = EnumSet.noneOf(PersonalDataKind.class);
        kinds.addAll(personalData.find(body));
        if (kinds.stream()
                .noneMatch(PersonalDataKind::neverSent)) {
            return kinds;
        }
        Set<String> validated = new HashSet<>();
        for (ExposureFinding finding : exposureDetector.detect("body", body, Set.of())) {
            validated.add(finding.kind()
                    .name());
        }
        kinds.removeIf(kind -> kind.neverSent() && !validated.contains(kind.name()));
        return kinds;
    }

    /** 막은 방문자인지. */
    public boolean blocked(String ipHash) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.comment_block WHERE ip_hash = :hash AND until > :now")
                .param("hash", ipHash)
                .param("now", Timestamp.from(clock.instant()))
                .query(Integer.class)
                .single() > 0;
    }

    private @Nullable String bannedWordIn(String body, @Nullable String nickname) {
        String key = TextInputs.matchKey(body) + "\n" + (nickname == null ? "" : TextInputs.matchKey(nickname));
        for (String word : words()) {
            if (key.contains(word)) {
                return word;
            }
        }
        return null;
    }

    private List<String> words() {
        return jdbcClient.sql("SELECT word FROM kasl.comment_banned_word ORDER BY id")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    // ---- 금지어 ----

    /** 금지어 목록. */
    public List<BannedWordView> bannedWords() {
        return jdbcClient.sql("SELECT id, word, created_at FROM kasl.comment_banned_word ORDER BY word")
                .query((result, rowNumber) -> new BannedWordView(result.getLong(1), String.valueOf(result.getString(
                        2)), result.getTimestamp(3)
                                .toInstant()))
                .list();
    }

    /**
     * 금지어를 더한다(정규화해 둔다).
     *
     * @throws InvalidInputException
     *             정규화하면 빈 글이거나 이미 있거나 상한({@value CommentFeature#BANNED_WORD_LIMIT}개)에 이르렀을 때
     */
    public BannedWordView addBannedWord(BannedWordRequest request, AdminPrincipal admin) {
        String word = TextInputs.matchKey(request.word());
        if (word.isEmpty() || word.length() > 50) {
            throw InvalidInputException.of("word", "kasl.comment.error.banned-word");
        }
        int count = jdbcClient.sql("SELECT count(*) FROM kasl.comment_banned_word")
                .query(Integer.class)
                .single();
        if (count >= CommentFeature.BANNED_WORD_LIMIT) {
            throw InvalidInputException.of("word", "kasl.comment.error.banned-word-limit",
                    CommentFeature.BANNED_WORD_LIMIT);
        }
        Instant now = clock.instant();
        Optional<Long> id = jdbcClient.sql("""
                INSERT INTO kasl.comment_banned_word (word, created_by, created_at) VALUES (:word, :by, :now)
                ON CONFLICT (word) DO NOTHING RETURNING id
                """)
                .param("word", word)
                .param("by", admin.id())
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .optional();
        if (id.isEmpty()) {
            throw InvalidInputException.of("word", "kasl.comment.error.banned-word-exists");
        }
        auditLog.record(AuditEntry.builder(CommentAuditAction.BANNED_WORD_CREATE)
                .target("comment-banned-word", id.get())
                .build());
        return new BannedWordView(id.get(), word, now);
    }

    /**
     * 금지어를 지운다.
     *
     * @throws NotFoundException
     *             없는 금지어
     */
    public void deleteBannedWord(long id) {
        int deleted = jdbcClient.sql("DELETE FROM kasl.comment_banned_word WHERE id = :id")
                .param("id", id)
                .update();
        if (deleted == 0) {
            throw new NotFoundException();
        }
        auditLog.record(AuditEntry.builder(CommentAuditAction.BANNED_WORD_DELETE)
                .target("comment-banned-word", id)
                .build());
    }

    // ---- 막은 방문자 ----

    /** 지금 막고 있는 방문자(IP 해시는 내지 않는다). */
    public List<BlockView> blocks() {
        return jdbcClient.sql("""
                SELECT id, until, reason, created_at FROM kasl.comment_block WHERE until > :now ORDER BY until DESC
                """)
                .param("now", Timestamp.from(clock.instant()))
                .query((result, rowNumber) -> new BlockView(result.getLong(1), result.getTimestamp(2)
                        .toInstant(), result.getString(3),
                        result.getTimestamp(4)
                                .toInstant()))
                .list();
    }

    /**
     * 그 댓글을 쓴 방문자의 비회원 댓글을 막는다(IP 해시로, 기한 1~30일).
     *
     * @param ipHash
     *            댓글의 작성자 IP 해시
     * @throws ConflictException
     *             IP 해시가 이미 지워진 댓글(보관 기간이 지났다)
     */
    public BlockView block(@Nullable String ipHash, BlockRequest request, AdminPrincipal admin) {
        if (ipHash == null) {
            throw new ConflictException("kasl.comment.error.block-no-visitor");
        }
        Instant now = clock.instant();
        Instant until = now.plus(Duration.ofDays(request.days()));
        String reason = request.reason() == null || request.reason()
                .isBlank()
                        ? null
                        : request.reason()
                                .strip();
        long id = jdbcClient.sql("""
                INSERT INTO kasl.comment_block (ip_hash, until, reason, created_by, created_at)
                VALUES (:hash, :until, :reason, :by, :now) RETURNING id
                """)
                .param("hash", ipHash)
                .param("until", Timestamp.from(until))
                .param("reason", reason)
                .param("by", admin.id())
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
        auditLog.record(AuditEntry.builder(CommentAuditAction.BLOCK_CREATE)
                .target("comment-block", id)
                .detail("days", request.days())
                .build());
        return new BlockView(id, until, reason, now);
    }

    /**
     * 막기를 푼다.
     *
     * @throws NotFoundException
     *             없는 막기
     */
    public void unblock(long id) {
        int deleted = jdbcClient.sql("DELETE FROM kasl.comment_block WHERE id = :id")
                .param("id", id)
                .update();
        if (deleted == 0) {
            throw new NotFoundException();
        }
        auditLog.record(AuditEntry.builder(CommentAuditAction.BLOCK_DELETE)
                .target("comment-block", id)
                .build());
    }

    /** 기한이 지난 막기를 지운다. */
    public int purgeExpiredBlocks() {
        return jdbcClient.sql("DELETE FROM kasl.comment_block WHERE until <= :now")
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    /**
     * 검사 결과.
     *
     * @param reasons
     *            승인 대기로 보낼 까닭(없으면 빈 목록)
     * @param bannedWord
     *            걸린 금지어
     */
    public record Verdict(List<String> reasons, @Nullable String bannedWord) {
    }

    /** 금지어 하나. */
    public record BannedWordView(long id, String word, Instant createdAt) {
    }

    /** 금지어 더하기 요청. */
    public record BannedWordRequest(@NotBlank @Size(max = 50) String word) {
    }

    /** 막은 방문자 하나. IP 해시는 내지 않는다. */
    public record BlockView(long id, Instant until, @Nullable String reason, Instant createdAt) {
    }

    /**
     * 방문자 막기 요청.
     *
     * @param days
     *            기한(1~30일)
     * @param reason
     *            까닭(선택)
     */
    public record BlockRequest(@NotNull @Min(1) @Max(BLOCK_MAX_DAYS) Integer days,
            @Nullable @Size(max = 200) String reason) {
    }
}
