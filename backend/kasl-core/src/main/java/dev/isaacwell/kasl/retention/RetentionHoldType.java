package dev.isaacwell.kasl.retention;

import java.util.Optional;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;

/**
 * 자동 삭제 보류를 걸 수 있는 대상의 종류와 그 대상을 찾는 방법. <b>그 종류를 자동으로 지우는 작업이 {@link RetentionHolds}에 묻도록 고친 영역만</b> 빈으로 등록한다: 등록되지 않은
 * 종류는 보류를 받지 않는다(받기만 하고 지키지 못하는 보류를 만들지 않는다).
 *
 * <p>
 * 종류는 대상을 찾는 방법({@link RetentionHoldTargetSearch}) 없이 만들 수 없다(팩토리의 필수 인자): 보류 등록 화면은 번호를 직접 받지 않고 찾아 고르게 한다. 찾기는 종류에
 * 묶이므로 종류의 이름을 따로 적지 않는다. SQL 한 줄이면 {@link RetentionHoldTargetSearch#sql}로 만든다.
 *
 * <pre>
 * &#64;Bean
 * RetentionHoldType counselRetentionHoldType(JdbcClient jdbc) {
 *     return RetentionHoldType.of("counsel", "site.counsel.name", HoldTargetReauth.NOT_REQUIRED,
 *             RetentionHoldTargetSearch.sql(jdbc, CounselRepository.HOLD_SEARCH_SQL), counselSnapshots);
 * }
 * </pre>
 *
 * <p>
 * 종류는 보류를 거는 순간 대상의 내용을 내주는 쪽({@link HoldSnapshotSource})도 필수 인자로 받는다: 근거가 영장·법원 명령이나 법령상 보존 의무인 보류를 등록하면 코어가 같은 트랜잭션에서
 * 사본을 떠 보존 스키마에 둔다. 사본을 내주는 쪽 없이 종류를 등록하는 코드는 컴파일되지 않는다.
 *
 * <p>
 * 대상의 내용을 원래 보이는 관리자 화면이 재인증을 받는지({@link HoldTargetReauth})도 필수 인자다: 받는 종류는 재인증 없이 부르는 화면(감사 로그의 대상 찾기)에서도 재인증을 받아야
 * 찾는다.
 *
 * <p>
 * 코어의 영구 삭제 확인({@code ContentPurges.hold})을 거치는 콘텐츠 종류({@code ContentType})는 코어가 스스로 넣고 제목으로 찾으므로 따로 등록하지 않는다. 휴지통 없이
 * 글을 지우는 기능이 {@code ContentPurges.hold}를 묻는다면({@code docs/recipes/modules.md}) 그 종류를 이 빈으로 등록한다.
 *
 */
public final class RetentionHoldType {

    private final String type;

    private final String labelKey;

    private final boolean memberScope;

    private final HoldTargetReauth reauth;

    private final @Nullable RetentionHoldTargetSearch search;

    private final @Nullable HoldSnapshotSource snapshot;

    private final @Nullable LongConsumer targetLock;

    RetentionHoldType(String type, String labelKey, boolean memberScope, HoldTargetReauth reauth,
            @Nullable RetentionHoldTargetSearch search, @Nullable HoldSnapshotSource snapshot,
            @Nullable LongConsumer targetLock) {
        if (!type.matches("[a-z][a-z0-9-]{0,49}")) {
            throw new IllegalArgumentException("자동 삭제 보류의 종류 이름이 규칙에 맞지 않습니다: " + type);
        }
        this.type = type;
        this.labelKey = labelKey;
        this.memberScope = memberScope;
        this.reauth = reauth;
        this.search = search;
        this.snapshot = snapshot;
        this.targetLock = targetLock;
    }

    /**
     * 글·기록 하나를 가리키는 종류.
     *
     * @param type
     *            종류의 이름. 소문자로 시작하고 소문자, 숫자, 붙임표만 쓴다(50자까지)
     * @param labelKey
     *            표시 이름의 메시지 키
     * @param reauth
     *            이 종류의 내용을 원래 보이는 관리자 화면이 재인증을 받는지
     * @param search
     *            보류 등록 화면에서 이 종류의 대상을 찾는 방법
     * @param snapshot
     *            보류를 거는 순간 대상의 내용을 내주는 쪽
     */
    public static RetentionHoldType of(String type, String labelKey, HoldTargetReauth reauth,
            RetentionHoldTargetSearch search, HoldSnapshotSource snapshot) {
        return new RetentionHoldType(type, labelKey, false, reauth, search, snapshot, null);
    }

    /**
     * 회원을 가리키는 종류. 이름은 {@link RetentionHoldOperations#MEMBER_TYPE}이다. 보류에 기간을 둘 수 있고(끝은 등록일을 넘지 못한다), 그 회원이 그 기간에 쓴 것을
     * 가진 모듈이 함께 보류한다. 근거가 영장·법원 명령이나 법령상 보존 의무이면 회원의 사본과 함께, {@link MemberAuthored#by}로 정한 종류마다 그 회원이 쓴 것의 사본을 뜬다. 회원
     * 목록 화면은 재인증을 받지 않으므로 찾기도 받지 않는다.
     *
     * @param labelKey
     *            표시 이름의 메시지 키
     * @param search
     *            보류 등록 화면에서 회원을 찾는 방법
     * @param snapshot
     *            보류를 거는 순간 회원 정보를 내주는 쪽. 회원 자신의 종류이므로 {@link HoldSnapshotSource#memberAuthored()}는
     *            {@link MemberAuthored#none}이다
     */
    public static RetentionHoldType member(String labelKey, RetentionHoldTargetSearch search,
            HoldSnapshotSource snapshot) {
        return new RetentionHoldType(RetentionHoldOperations.MEMBER_TYPE, labelKey, true, HoldTargetReauth.NOT_REQUIRED,
                search,
                snapshot, null);
    }

    /**
     * 코어가 스스로 넣는 종류(콘텐츠 종류, 접속 로그). 찾기는 코어가 따로 한다(콘텐츠는 제목 열, 접속 로그는 대상이 아니라 날짜·IP로 정한다). 공개하지 않는다: 사이트·모듈이 찾기 없는 종류를 만들
     * 길을 두지 않는다.
     *
     * @param snapshot
     *            사본을 내주는 쪽. 콘텐츠 종류는 코어가 행과 파일을 뜬다. 접속 로그는 서버 쪽 장치가 따로 보전하므로 {@code null}
     */
    static RetentionHoldType builtIn(String type, String labelKey, @Nullable HoldSnapshotSource snapshot) {
        return new RetentionHoldType(type, labelKey, false, HoldTargetReauth.NOT_REQUIRED, null, snapshot, null);
    }

    /**
     * 보류를 등록하는 트랜잭션이 대상을 먼저 잠그게 한 것. 대상 하나를 둘로 나누며 보류를 이어 거는 기능({@link RetentionHolds#carryOver})이 있는 종류는 나눌 때 잡는 것과 같은
     * 행을 잠근다. 그러지 않으면 나누는 중에 등록한 보류가 옮겨진 내용을 덮지 못한다.
     *
     * @param lock
     *            대상의 id를 받아 그 행을 {@code FOR UPDATE}로 잠그는 것. 없는 대상이면 아무것도 하지 않는다
     */
    public RetentionHoldType lockedBy(LongConsumer lock) {
        return new RetentionHoldType(type, labelKey, memberScope, reauth, search, snapshot, lock);
    }

    /** 보류를 등록하기 전에 대상을 잠근다. 잠그는 방법을 받지 않은 종류이면 아무것도 하지 않는다. */
    void lockTarget(long targetId) {
        if (targetLock != null) {
            targetLock.accept(targetId);
        }
    }

    /** 종류의 이름. */
    public String type() {
        return type;
    }

    /** 표시 이름의 메시지 키. */
    public String labelKey() {
        return labelKey;
    }

    /** 회원을 가리키는 종류인지. 참이면 보류에 기간을 둘 수 있다. */
    public boolean memberScope() {
        return memberScope;
    }

    /** 대상의 내용을 원래 보이는 관리자 화면이 재인증을 받는지. */
    public HoldTargetReauth reauth() {
        return reauth;
    }

    /**
     * 대상을 찾는 방법. 영역·모듈·사이트가 등록한 종류에는 언제나 있다. 코어가 스스로 넣는 종류(콘텐츠 종류, 접속 로그)만 비어 있다.
     */
    public Optional<RetentionHoldTargetSearch> search() {
        return Optional.ofNullable(search);
    }

    /**
     * 보류를 거는 순간 대상의 내용을 내주는 쪽. 영역·모듈·사이트가 등록한 종류와 콘텐츠 종류에는 언제나 있다. 접속 로그만 비어 있다(서버 쪽 장치가 보전한다).
     */
    public Optional<HoldSnapshotSource> snapshotSource() {
        return Optional.ofNullable(snapshot);
    }

    @Override
    public String toString() {
        return "RetentionHoldType[" + type + "]";
    }
}
