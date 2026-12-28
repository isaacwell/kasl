package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import java.util.List;

/**
 * AI 게이트웨이. AI 호출은 이 한 곳으로만 나간다.
 *
 * <p>
 * {@link #run}은 순서대로 한다: 허용 확인(모듈·끄기 스위치·작업·요청자 권한) → 개인정보 처리 → 한도 확인 → 호출 → 검증·정화 → 기록. 보낸 본문과 응답은 저장하지 않고 감사 로그에 해시와
 * 토큰 수, 비용, 프롬프트 버전만 남긴다. 결과는 제안일 뿐이고 게이트웨이는 아무것도 저장·공개하지 않는다.
 *
 * <p>
 * 공급자 호출이 끝날 때까지 기다리므로 <b>DB 트랜잭션 안에서 부르지 않는다</b>(연결을 쥔 채 오래 기다린다). 트랜잭션 안에서 부르면 예외다.
 */
public interface AiGateway {

    /**
     * 작업 하나를 실행한다.
     *
     * @throws dev.isaacwell.kasl.core.ApiException
     *             부를 수 없거나(꺼짐·일시 중지·권한·한도·개인정보) 결과를 쓸 수 없을 때(거절·형식 오류·호출 실패). 오류의 {@code code}는 화면이 글을 읽지 않고 가르는 고정된
     *             이름이다
     */
    AiResult run(AiRequest request);

    /**
     * 대화 엔진을 위한 모델 호출 한 번(도구 정의를 주고 도구 호출을 돌려받는다). 허용 확인, 한도, 호출, 기록은 {@link #run}과 같은 한 곳에서 한다. 도구의 실행과 반복은 호출하는 대화
     * 엔진이 한다.
     *
     * @throws dev.isaacwell.kasl.core.ApiException
     *             {@link #run}과 같다. 거절과 잘림은 예외가 아니라 결과의 {@code stopReason}으로 돌려준다
     */
    AiConverseResult converse(AiConverseRequest request);

    /** AI를 지금 쓸 수 있는지: 모듈을 켰고({@code kasl.ai.enabled}) 일시 중지하지 않았다. */
    boolean available();

    /** 그 관리자가 지금 부를 수 있는 작업(켠 작업 가운데 권한이 맞는 것). AI를 쓸 수 없으면 빈 목록이다. */
    List<AiTask> tasksFor(AdminPrincipal admin);
}
