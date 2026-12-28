package dev.isaacwell.kasl.policy;

import java.util.List;

/**
 * 처리방침·내부 관리계획에 적히는 사실을 내놓는 자리.
 *
 * <p>
 * 코어는 자기가 아는 것(켠 모듈, 공개 폼, 기록 보관 기간과 점검 주기)을 내놓는다. 선택 모듈과 사이트는 이 빈을 등록해 자기 사실(위탁사, 모듈의 보유 기간 등)을 더한다. 여기서 내놓는 값이 시행 중인
 * 버전을 만들 때의 값과 달라지면 점검 알림에 "갱신 필요"가 뜬다. 그러므로 실행할 때마다 바뀌는 값(시각, 건수)은 넣지 않는다.
 *
 * <p>
 * 사실마다 관리자가 읽는 이름을 문구 사전에 {@code kasl.policy.fact.<이름>}으로 둔다({@link PolicyFactLabels}). 없으면 사이트의 시작
 * 테스트({@code SiteStartupTest})가 실패한다.
 *
 * <p>
 * 사이트 기능이 개인정보를 처리하는 내용(근거, 목적, 항목, 보유 기간)은 여기가 아니라 {@link PersonalDataProcessing}으로 선언한다: 처리방침의 표에 행으로 들어간다.
 */
@FunctionalInterface
public interface PolicyFactProvider {

    /**
     * 지금의 사실들. 이름이 다른 제공자의 것과 겹치면 안 된다(모을 때 예외가 난다).
     */
    List<PolicyFact> facts();

    /**
     * 의존성에는 있지만 설정 파일로 꺼 둔 선택 모듈의 이름(예: {@code ai}). "켠 모듈" 사실({@code module.<이름>})에서 뺀다. 기본은 없다.
     */
    default List<String> disabledModules() {
        return List.of();
    }
}
