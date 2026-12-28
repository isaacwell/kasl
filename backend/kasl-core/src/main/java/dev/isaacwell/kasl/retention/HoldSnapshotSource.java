package dev.isaacwell.kasl.retention;

import java.util.Optional;

/**
 * 보류를 거는 순간 대상의 내용을 내주는 쪽. {@link RetentionHoldType}을 만들 때 필수 인자로 넘긴다: 사본을 내주는 쪽 없이 종류를 등록하는 코드는 컴파일되지 않는다.
 *
 * <p>
 * 근거가 영장·법원 명령이나 법령상 보존 의무인 보류를 등록하면 코어가 같은 트랜잭션에서 {@link #snapshot}을 불러 보존 스키마({@code kasl_retained})에 사본을 둔다. 그 뒤의
 * 수정·삭제·탈퇴는 평소대로 처리되고 사본은 보류가 끝날 때까지 남는다(해제하면 바로, 만료되면 매시 작업이 지운다). 근거가 "기타"인 보류는 사본을 뜨지 않는다.
 *
 * <pre>
 * &#64;Bean
 * RetentionHoldType counselRetentionHoldType(JdbcClient jdbc, CounselRepository counsels) {
 *     return RetentionHoldType.of("counsel", "site.counsel.name", HoldTargetReauth.NOT_REQUIRED,
 *             RetentionHoldTargetSearch.sql(jdbc, CounselRepository.HOLD_SEARCH_SQL), new HoldSnapshotSource() {
 *
 *                 public Optional&lt;HoldSnapshot&gt; snapshot(long targetId) {
 *                     return counsels.find(targetId)
 *                             .map(counsel -&gt; HoldSnapshot.of(List.of(
 *                                     new RetainedField("site.counsel.field.body", counsel.body())),
 *                                     counsel.memberId(), counsel.createdAt()));
 *                 }
 *
 *                 public MemberAuthored memberAuthored() {
 *                     return MemberAuthored.by(counsels::idsWrittenBy);
 *                 }
 *             });
 * }
 * </pre>
 *
 * <p>
 * 계약 테스트는 {@code kasl-test}의 {@code HoldSnapshotContractTest}를 상속한다.
 */
public interface HoldSnapshotSource {

    /**
     * 대상의 지금 저장된 내용. 보류를 등록하는 트랜잭션에서 불린다. 대상이 없으면 빈 값(직접 건 보류는 등록이 400으로 거절된다). 실패하면 예외를 던진다: 보류 등록 전체가 되돌려진다.
     *
     * @param targetId
     *            대상의 id
     */
    Optional<HoldSnapshot> snapshot(long targetId);

    /**
     * 대상에 직접 건 보류의 사본. 보류에 적은 범위에 따라 담을 것이 달라지는 종류가 고쳐 쓴다(회원: "영장·요청서에 포함됨"으로 표시한 동의 항목만). 기본은
     * {@link #snapshot(long)}이다. 회원 보류가 함께 뜨는 대상({@link MemberAuthored#by})에는 {@link #snapshot(long)}을 부른다.
     *
     * @param targetId
     *            대상의 id
     * @param hold
     *            지금 등록하는 보류
     */
    default Optional<HoldSnapshot> snapshot(long targetId, RetentionHold hold) {
        return snapshot(targetId);
    }

    /**
     * 회원 보류가 이 종류의 대상을 함께 뜨는지. 꼭 정한다.
     */
    MemberAuthored memberAuthored();
}
