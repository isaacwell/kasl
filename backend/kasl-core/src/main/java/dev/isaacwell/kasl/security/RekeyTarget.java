package dev.isaacwell.kasl.security;

import java.util.Map;

/**
 * 마스터 키를 변경한 뒤 지금 키로 다시 잠글 값이 있는 곳 하나. 흔한 경우(열 하나에 {@link Sealer}로 잠근 값)는 {@link SealedColumn}을 쓴다.
 *
 * <p>
 * 이 대상으로 하는 일은 셋이다: 매시 예약 작업이 예전 키의 값을 다시 잠그고, 남은 건수가 0이면 예전 키를 지워도 된다고 운영자에게 알리고, 설정에 없는 키의 값이 남아 있으면 운영 환경에서 앱이 시작하지
 * 않게 한다. 값마다 어느 키로 잠갔는지는 값의 앞머리에 있는 지문으로 안다: 따로 두는 진행 상태가 없어, 중간에 멈춰도 다음 실행이 남은 것만 한다.
 */
public interface RekeyTarget {

    /**
     * 이 값을 잠근 {@link Sealer}의 용도(예: {@code kasl.report.seal}).
     */
    String purpose();

    /**
     * 이 대상이 다시 잠그는 열({@code 스키마.테이블.열}). {@link Sealer}를 만들 때 적은 이름과 같다. 대상 하나는 열 하나를 맡는다.
     */
    String column();

    /**
     * 로그·알림 메일·시작 실패 문장에 보이는 이름의 메시지 키(예: {@code kasl.rekey.target.file-vault}). 개인정보가 아니라 자료의 종류를 적는다.
     */
    String nameKey();

    /**
     * 마스터 키의 지문마다 그 키로 잠근 값의 수. 잠근 값의 모양이 아닌 값은 빈 글({@code ""}) 아래에 센다. 없으면 빈 맵.
     */
    Map<String, Long> countByKeyId();

    /**
     * 설정에 있는 예전 키로 잠근 값을 지금 키로 다시 잠근다. 설정에 없는 키의 값은 건드리지 않는다. 그 사이에 다른 요청이 바꾼 값은 덮어쓰지 않는다. 풀리지 않는 값은 그대로 두고 센다.
     *
     * @param maxRows
     *            한 번에 다시 잠글 행의 상한. 남은 것은 다음 실행이 잇는다
     */
    RekeyResult rekey(int maxRows);
}
