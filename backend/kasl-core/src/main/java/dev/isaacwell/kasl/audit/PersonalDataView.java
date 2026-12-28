package dev.isaacwell.kasl.audit;

/**
 * 개인정보를 담은 관리자 API 응답이 "누구의 정보인지"를 내놓는 자리.
 *
 * <p>
 * "개인정보 처리" 메뉴({@code AdminMenu.withPersonalData()})의 조회 API가 돌려주는 응답 DTO(목록이면 항목의 DTO)는 이 인터페이스를 구현한다. 코어가 응답을 쓰기 직전에
 * 이 값을 모아 감사 로그에 열람 기록을 남기므로, 기능 코드는 열람 기록을 따로 부르지 않는다. 구현하지 않은 응답을 돌려주는 조회 API가 있으면 앱이 시작하지 않는다.
 *
 * <pre>
 * public record MemberSummary(long id, String maskedEmail) implements PersonalDataView {
 *
 *     &#64;Override
 *     public String subjectRef() {
 *         return "member:" + id;
 *     }
 * }
 * </pre>
 */
public interface PersonalDataView {

    /**
     * 이 응답이 보여 준 정보주체의 참조. {@code <종류>:<id>} 형식으로 적는다(예: {@code member:42}, {@code form-submission:7}).
     *
     * <p>
     * 이름·이메일 같은 개인정보 자체가 아니라 그 사람(또는 그 사람의 기록)을 가리키는 내부 값이어야 한다. 감사 로그는 3년 동안 남고 서버 밖으로 내보내기 때문이다. 영문자, 숫자,
     * {@code . _ : -}만 쓴다(목록의 참조를 쉼표로 이어 저장한다).
     */
    String subjectRef();
}
