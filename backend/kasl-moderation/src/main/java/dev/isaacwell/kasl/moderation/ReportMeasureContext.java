package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 신고 모듈이 콘텐츠를 차단하거나 해제하거나 삭제할 때 기능에 전달하는 조치의 내용({@link ReportTarget#block(long, ReportMeasureContext)} 등).
 *
 * <p>
 * <b>게시자에게 표시할 내용은 이 값을 저장해 두었다가 표시하지 않는다.</b> 화면을 만들 때마다 {@link ReportLookup}으로 조회한다: 일반 사유로 임시조치한 뒤 관리자가 불법촬영물등으로
 * 표시하면 {@link #disclosure()}의 판정이 달라지는데, 저장한 값은 이전 판정을 계속 표시한다.
 *
 * <p>
 * 신고한 사람, 신고 내용, 처리 메모는 들어 있지 않다. 항목이 추가되어도 사이트 코드가 깨지지 않도록 record가 아니라 클래스로 둔다.
 */
public final class ReportMeasureContext {

    private final MeasureGround ground;

    private final @Nullable ReportReason reason;

    private final boolean illegalFilming;

    private final boolean automatic;

    private final AuthorDisclosure disclosure;

    private final @Nullable Instant until;

    private final boolean replay;

    private final @Nullable String legalBasis;

    private ReportMeasureContext(MeasureGround ground, @Nullable ReportReason reason, boolean illegalFilming,
            boolean automatic, AuthorDisclosure disclosure, @Nullable Instant until, boolean replay,
            @Nullable String legalBasis) {
        this.ground = ground;
        this.reason = reason;
        this.illegalFilming = illegalFilming;
        this.automatic = automatic;
        this.disclosure = disclosure;
        this.until = until;
        this.replay = replay;
        this.legalBasis = legalBasis;
    }

    /**
     * 신고 모듈이 만드는 값.
     */
    @ModuleApi
    public static ReportMeasureContext of(MeasureGround ground, @Nullable ReportReason reason, boolean illegalFilming,
            boolean automatic, AuthorDisclosure disclosure, @Nullable Instant until, boolean replay,
            @Nullable String legalBasis) {
        return new ReportMeasureContext(ground, reason, illegalFilming, automatic, disclosure, until, replay,
                legalBasis);
    }

    /**
     * 기능의 테스트에서 사용할 값. 사유, 기한, 근거는 비어 있고 자동 조치와 다시 적용이 아니다. {@code disclosure}가
     * {@link AuthorDisclosure#HIDDEN_FACT_ONLY}이면 불법촬영물등에 대한 조치로 만든다.
     *
     * @param ground
     *            조치의 출처
     * @param disclosure
     *            게시자에게 알려도 되는 범위
     */
    public static ReportMeasureContext forTest(MeasureGround ground, AuthorDisclosure disclosure) {
        return new ReportMeasureContext(ground, null, disclosure == AuthorDisclosure.HIDDEN_FACT_ONLY, false,
                disclosure, null, false, null);
    }

    /** 조치의 출처. */
    public MeasureGround ground() {
        return ground;
    }

    /**
     * 접수할 때 선택한 사유. 관리자가 처리하면서 불법촬영물등으로 표시한 신고도 접수 사유를 그대로 돌려주므로, 불법촬영물등인지는 {@link #illegalFilming()}으로 확인한다. 복원한 뒤 다시
     * 적용하는 조치에서는 표시한 신고의 사유가 {@link ReportReason#ILLEGAL_FILMING}이다.
     */
    public Optional<ReportReason> reason() {
        return Optional.ofNullable(reason);
    }

    /** 불법촬영물등에 대한 조치인지: 접수 사유가 불법촬영물등이거나 관리자가 처리하면서 불법촬영물등으로 표시했다. */
    public boolean illegalFilming() {
        return illegalFilming;
    }

    /**
     * 접수에 따라 자동으로 한 조치인지: 접수 즉시 차단과 정식 신고서 접수에 따른 차단이면 참, 관리자가 처리하거나 등록한 조치이면 거짓이다. 0.1.x에서 남긴 기록을 복원한 뒤 다시 적용할 때는 구분할
     * 수 없어 거짓이다.
     */
    public boolean automatic() {
        return automatic;
    }

    /**
     * 이 조치에 대해 게시자에게 알려도 되는 범위. 같은 콘텐츠에 처리 중인 불법촬영물등 신고가 하나라도 있으면 다른 사유의 조치도
     * {@link AuthorDisclosure#HIDDEN_FACT_ONLY}다: 두 조치를 나란히 표시하면 신고가 여러 건이라는 것이 드러난다.
     */
    public AuthorDisclosure disclosure() {
        return disclosure;
    }

    /** 임시조치가 끝나는 시각. 임시조치가 아니면 {@code null}. */
    public @Nullable Instant until() {
        return until;
    }

    /** 백업에서 복원한 뒤 조치를 다시 적용하는 것인지. 참이면 메일이나 알림을 보내지 않는다. */
    public boolean replay() {
        return replay;
    }

    /** 기관 등의 법적 요청이나 저작권 게시중단이면 그 근거의 이름({@link ReportLookup#legalBlockBasis}와 같은 값). */
    public Optional<String> legalBasis() {
        return Optional.ofNullable(legalBasis);
    }

    @Override
    public String toString() {
        return "ReportMeasureContext[ground=" + ground + ", illegalFilming=" + illegalFilming + ", automatic="
                + automatic + ", disclosure=" + disclosure + ", replay=" + replay + "]";
    }
}
