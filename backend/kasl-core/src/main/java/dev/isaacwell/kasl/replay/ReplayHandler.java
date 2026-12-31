package dev.isaacwell.kasl.replay;

/**
 * 한 종류의 기록을 복원된 DB에 다시 적용하는 처리기.
 *
 * <p>
 * 코어, 선택 모듈, 사이트 기능이 종류마다 하나씩 빈으로 등록한다. 같은 종류에 처리기가 둘이면 앱이 시작하지 않는다. 사이트 기능은 코어의 공개 상태·휴지통·파일을 거치지 않고 직접 지우거나 숨기는 데이터가
 * 있을 때만 등록한다.
 *
 * <p>
 * {@link #apply(ReplayRecord)}는 <b>여러 번 실행해도 결과가 같아야 한다.</b> 같은 기록이 두 번 적용될 수 있다(명령을 다시 실행). 대상이 이미 그 상태이거나 없으면
 * {@link ReplayResult#skipped(String)}를 돌려준다. 그대로 적용할 수 없으면(바꿀 역할이 복원된 DB에 없음 등) 더 닫힌 쪽(계정 중지, 비공개)으로 처리하고
 * {@link ReplayResult#appliedClosed(String)}로 알린다. 권한을 넓히는 변경은 기록하지도 다시 적용하지도 않는다.
 *
 * <p>
 * <b>건너뛴 처리기는 저장한 것이 없어야 한다.</b> {@link ReplayResult#skipped(String)}를 돌려주기 전에 저장한 것은 되돌려질 수 있고 보고에도 드러나지 않는다. 대상이 이미 그
 * 상태여도 세션 종료처럼 함께 한 변경이 있으면 {@link ReplayResult#applied()}를 돌려준다. 처리기가 부른 서비스가 트랜잭션을 되돌리기로 표시했거나 {@code @Transactional}
 * 메소드의 예외를 처리기가 잡았으면, 건너뛰었다고 답할 때만 되돌리고 건너뛴 것으로 보고한다. 적용했다고 답하면 실패로 보고한다.
 *
 * <p>
 * 실행기가 기록마다 트랜잭션을 열어 부른다. 예외를 던지면 그 기록만 되돌리고 실패로 보고한 뒤 다음 기록으로 간다.
 */
public interface ReplayHandler {

    /**
     * 이 처리기가 맡는 종류({@link ReplayLog#record}의 {@code kind}).
     */
    String kind();

    /**
     * 기록 하나를 다시 적용한다.
     */
    ReplayResult apply(ReplayRecord record);
}
