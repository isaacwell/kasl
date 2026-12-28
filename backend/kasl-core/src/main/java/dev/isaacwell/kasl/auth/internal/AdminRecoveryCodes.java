package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * 복구 코드의 발급, 대조, 사용.
 *
 * <ul>
 * <li>한 번에 {@value #BATCH_SIZE}개를 발급하고 원문은 그때 한 번만 돌려준다. 다시 발급하면 이전 코드는 모두 무효다.
 * <li>형식은 {@code XXXX-XXXX-XXXX}다. 글자는 헷갈리는 것(0·O·1·I·l)을 뺀 영문 대문자와 숫자 32가지라 60비트의 무작위 값이다.
 * <li>DB에는 코드의 SHA-256을 {@link Sealer}로 잠근 값만 둔다. 코드가 60비트의 무작위 값이라 느린 해시는 필요 없지만, 키 없는 해시만 두면 DB가 유출됐을 때 대입할 수 있어 잠근다.
 * 키 있는 해시가 아니라 잠근 값인 까닭은 마스터 키를 변경해도 새 키로 옮길 수 있어 코드를 다시 발급하지 않아도 되기 때문이다. 계정과 묶음을 자리로 넣어 잠그므로 다른 계정에 옮겨 붙인 값은 맞지 않는다.
 * <li>대조는 남은 코드를 모두 풀어 상수 시간으로 비교하고, 끝까지 본 뒤에 답한다.
 * <li>무효로 하거나 쓴 것은 다시 적용 기록에 남긴다.
 * </ul>
 */
public class AdminRecoveryCodes {

    /** 한 번에 발급하는 수. */
    public static final int BATCH_SIZE = 10;

    /** 남은 수가 이 값 이하이면 화면이 재발급을 안내한다. */
    public static final int LOW_THRESHOLD = 3;

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final int CODE_LENGTH = 12;

    private static final int GROUP_LENGTH = 4;

    /** 잠그는 키의 용도 이름. */
    public static final String SEAL_PURPOSE = "kasl.admin.recovery-code";

    private static final String SEAL_COLUMN = "kasl.admin_recovery_code.code_sealed";

    private final AdminRecoveryCodeRepository repository;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final ApplicationEventPublisher events;

    private final Clock clock;

    private final Sealer sealer;

    /** 계정이 없을 때 대신 푸는 값: 한 묶음만큼. */
    private final List<AdminRecoveryCodeRepository.StoredCode> decoys;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param jdbcClient
     *            DB 연결
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param events
     *            보안 알림 이벤트를 내는 곳
     * @param clock
     *            현재 시각의 출처
     * @param sealer
     *            코드의 해시를 잠근다({@link #sealer})
     */
    public AdminRecoveryCodes(JdbcClient jdbcClient, AuditLog auditLog, ReplayLog replayLog,
            ApplicationEventPublisher events, Clock clock, Sealer sealer) {
        this.repository = new AdminRecoveryCodeRepository(jdbcClient);
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.events = events;
        this.clock = clock;
        this.sealer = sealer;
        UUID batch = UUID.randomUUID();
        this.decoys = IntStream.range(0, BATCH_SIZE)
                .mapToObj(index -> new AdminRecoveryCodeRepository.StoredCode(index, batch,
                        sealer.seal(SEAL_COLUMN, context(0,
                                batch), hash(generate()))))
                .toList();
    }

    /** 코드의 해시를 잠그는 것. */
    public static Sealer sealer(ServerKeys keys) {
        return new Sealer(keys, SEAL_PURPOSE, SEAL_COLUMN);
    }

    /** 코드를 잠글 때의 자리. 다시 잠글 때는 행에서 읽은 계정 id({@code admin_user_id})와 묶음({@code batch_id})을 그대로 준다. */
    public static String context(@Nullable Object adminUserId, @Nullable Object batch) {
        return "admin-recovery-code:" + adminUserId + ":" + batch;
    }

    /**
     * 입력한 코드를 저장 형식에 맞게 다듬는다: 공백과 붙임표를 빼고 대문자로 바꾼다.
     */
    public static String normalize(@Nullable String code) {
        if (code == null) {
            return "";
        }
        StringBuilder normalized = new StringBuilder();
        for (char character : code.toUpperCase(Locale.ROOT)
                .toCharArray()) {
            if (character != '-' && !Character.isWhitespace(character)) {
                normalized.append(character);
            }
        }
        return normalized.toString();
    }

    /**
     * 아직 쓰지 않은 코드의 수.
     */
    @Transactional(readOnly = true)
    public int remaining(long adminUserId) {
        return repository.countUnused(adminUserId);
    }

    /**
     * 코드를 다시 발급한다. 이전 코드는 모두 무효가 된다. 본인에게 알림 메일이 간다.
     *
     * @return 새 코드 {@value #BATCH_SIZE}개의 원문. 다시 볼 수 없다
     */
    @Transactional
    public List<String> regenerate(long adminUserId) {
        List<String> codes = replace(adminUserId, "REGENERATE");
        events.publishEvent(new AdminSecurityEvent(AdminSecurityEvent.Type.RECOVERY_CODES_REGENERATED, adminUserId,
                clock.instant(), null));
        return codes;
    }

    /**
     * 첫 패스키를 등록한 직후의 발급. 부른 쪽의 트랜잭션 안에서 쓴다. 남아 있던 코드는 무효가 된다.
     *
     * @return 새 코드의 원문
     */
    public List<String> issueInitial(long adminUserId) {
        return replace(adminUserId, "SETUP");
    }

    /**
     * 복구로 새 패스키를 등록한 직후의 발급. 부른 쪽의 트랜잭션 안에서 쓴다. 남아 있던 코드는 무효가 된다.
     *
     * @return 새 코드의 원문
     */
    public List<String> issueAfterRecovery(long adminUserId) {
        return replace(adminUserId, "RECOVERY");
    }

    /**
     * 계정의 코드를 모두 무효로 한다(재설정 링크 발급). 부른 쪽의 트랜잭션 안에서 쓴다.
     *
     * @return 무효로 한 수
     */
    public int revokeAll(long adminUserId) {
        int removed = repository.deleteAll(adminUserId);
        if (removed > 0) {
            replayLog.record(AuthSupport.REPLAY_RECOVERY_CODE_REVOKE,
                    ReplayTarget.of(AuthSupport.TARGET_ADMIN, adminUserId), Map.of());
        }
        return removed;
    }

    /**
     * 입력한 코드가 그 계정의 쓰지 않은 코드와 맞는지 본다. 쓰지는 않는다.
     *
     * @return 맞은 코드의 id
     */
    @Transactional(readOnly = true)
    public Optional<Long> match(long adminUserId, @Nullable String code) {
        return Optional.ofNullable(compareAll(adminUserId, repository.unused(adminUserId), code));
    }

    /**
     * 계정이 없을 때도 {@link #match}와 같은 일을 한다: 같은 조회(어느 계정에도 없는 id로), 한 묶음만큼 풀고 비교하기. 계정이 있을 때와 처리 시간이 같아져 계정이 있는지 드러나지 않는다.
     */
    @Transactional(readOnly = true)
    public void matchNothing(@Nullable String code) {
        repository.unused(0L);
        compareAll(0L, decoys, code);
    }

    private @Nullable Long compareAll(long adminUserId, List<AdminRecoveryCodeRepository.StoredCode> stored,
            @Nullable String code) {
        byte[] entered = hash(normalize(code)).getBytes(StandardCharsets.UTF_8);
        Long matched = null;
        // 맞는 것을 찾아도 끝까지 풀고 비교한다(걸린 시간으로 몇 번째 코드인지 드러나지 않게).
        for (AdminRecoveryCodeRepository.StoredCode candidate : stored) {
            byte[] opened = sealer.open(context(adminUserId, candidate.batch()), candidate.sealed())
                    .orElse("")
                    .getBytes(StandardCharsets.UTF_8);
            if (MessageDigest.isEqual(opened, entered)) {
                matched = candidate.id();
            }
        }
        return matched;
    }

    /**
     * 코드 하나를 사용 처리한다. 부른 쪽의 트랜잭션 안에서 쓴다.
     *
     * @return 사용 처리했으면 참. 이미 썼거나 무효가 된 코드면 거짓
     */
    public boolean use(long adminUserId, long codeId) {
        int updated = repository.markUsed(adminUserId, codeId, clock.instant());
        if (updated == 0) {
            return false;
        }
        replayLog.record(AuthSupport.REPLAY_RECOVERY_CODE_USE, new ReplayTarget("admin-recovery-code", Long.toString(
                codeId)), Map.of("adminUserId", adminUserId));
        return true;
    }

    private List<String> replace(long adminUserId, String via) {
        int removed = revokeAll(adminUserId);
        UUID batch = UUID.randomUUID();
        Timestamp now = Timestamp.from(clock.instant());
        List<String> codes = new ArrayList<>();
        for (int index = 0; index < BATCH_SIZE; index++) {
            String raw = generate();
            repository.insert(adminUserId, sealer.seal(SEAL_COLUMN, context(adminUserId, batch), hash(raw)), batch,
                    now);
            codes.add(format(raw));
        }
        // 코드는 기록하지 않는다.
        auditLog.record(AuditEntry.builder(AuthAuditAction.RECOVERY_CODES_ISSUE)
                .target(AuthSupport.TARGET_ADMIN, adminUserId)
                .detail("via", via)
                .detail("count", BATCH_SIZE)
                .detail("invalidated", removed)
                .build());
        return codes;
    }

    private String generate() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int index = 0; index < CODE_LENGTH; index++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    private static String format(String raw) {
        StringBuilder formatted = new StringBuilder();
        for (int index = 0; index < raw.length(); index += GROUP_LENGTH) {
            if (index > 0) {
                formatted.append('-');
            }
            formatted.append(raw, index, index + GROUP_LENGTH);
        }
        return formatted.toString();
    }

    private static String hash(String normalizedCode) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(normalizedCode.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }
}
