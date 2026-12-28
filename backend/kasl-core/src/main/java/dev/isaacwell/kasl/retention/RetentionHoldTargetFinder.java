package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import java.util.Optional;

/**
 * 종류와 찾는 말로 글·기록 하나를 찾는다. 자동 삭제 보류의 대상 찾기와 같은 찾기다: 등록된 보류 종류는 종류에 묶인 {@link RetentionHoldTargetSearch}로, 콘텐츠 종류는 그 테이블의
 * 제목 열로 찾는다. 보류 등록 화면 말고도 관리자가 글·기록 하나를 번호 대신 찾아 고르는 화면(기관·개인 요청과 법적 요청의 대상 글, 감사 로그의 대상 필터)이 이것을 쓴다.
 *
 * <p>
 * 권한, 재인증과 열람 기록은 부르는 API가 맡는다: {@code @RequiresReauth}가 없는 API는 찾기 전에 {@link #requiresReauth}를 묻는다. 결과는 개인정보일 수 있으므로
 * 결과를 보여 주는 API는 열람 기록(참조 {@code <종류>:<id>})을 남기고, 찾은 말은 남기지 않는다. 웹 앱 모드에만 빈이 있다.
 */
@ModuleApi
public interface RetentionHoldTargetFinder {

    /**
     * 이 종류를 찾을 수 있는지: 등록된 보류 종류이거나 콘텐츠 종류이고, 찾는 방법이 있다(접속 로그처럼 대상이 아니라 날짜로 정하는 종류는 거짓).
     *
     * @param type
     *            종류의 이름
     */
    boolean searchable(String type);

    /**
     * 이 종류를 재인증한 관리자에게만 찾아 줄 것인지: 원래 화면이 재인증을 받는 종류다({@link HoldTargetReauth#REQUIRED}). 찾을 수 없는 종류이면 거짓이다.
     *
     * @param type
     *            종류의 이름
     */
    boolean requiresReauth(String type);

    /**
     * 대상을 찾아 한 페이지와 전체 건수를 돌려준다. 최근 것부터이고 같은 날짜이면 번호가 큰 것부터다.
     *
     * @param type
     *            종류의 이름
     * @param query
     *            찾는 말(앞뒤 공백을 떼고 1~100자). 숫자만이면 번호로도 찾는다
     * @param page
     *            페이지와 한 페이지의 행 수
     * @throws NotFoundException
     *             찾을 수 없는 종류일 때
     * @throws InvalidInputException
     *             찾는 말이 비었거나 너무 길 때(칸 이름 {@code q})
     */
    PageResponse<RetentionHoldCandidate> search(String type, String query, PageRequestParams page);

    /**
     * 번호로 고른 대상 하나를 다시 보인다(주소로 번호가 들어온 화면이 이름을 보일 때). 찾을 수 없는 종류이거나 없는 대상이면 빈 값이다.
     *
     * @param type
     *            종류의 이름
     * @param id
     *            대상의 id
     */
    Optional<RetentionHoldCandidate> find(String type, long id);
}
