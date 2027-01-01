package dev.isaacwell.kasl.forms;

import java.util.function.Consumer;

/**
 * 공개 폼의 접수를 저장할 때 사이트가 함께 할 일(정원 확인, 자리 잡기). 빈으로 등록하면 코어가 접수마다 부른다. 폼 하나에 하나만 등록한다.
 *
 * <pre>
 * &#64;Bean
 * PublicFormHandler seminarHandler(SeminarSeats seats) {
 *     return PublicFormHandler.of("seminar", seats::reserve);
 * }
 * </pre>
 *
 * <ul>
 * <li>접수와 같은 트랜잭션에서, 값과 동의의 검사가 끝나고 접수를 저장한 뒤에 부른다. 예외를 던지면 접수와 동의 기록, 담당자에게 보낼 알림, 처리기가 쓴 것이 모두 저장되지 않는다
 * <li>방문자가 고칠 수 있는 이유로 거절할 때는 {@link PublicFormSubmission#rejected(String, String, Object...)}를 던진다. 화면이 그 항목 옆에 문구를
 * 보인다. 그 밖의 예외는 방문자에게 처리하지 못했다고만 알린다
 * <li>사람에게 보이지 않는 칸을 채운 자동 등록과, 같은 제출을 다시 보낸 요청에는 부르지 않는다
 * <li>방문자가 기다리는 동안 돌고 트랜잭션을 잡고 있으므로 외부 서버를 부르지 않는다. 메일은 코어의 메일 보내기로 보낸다(접수가 저장되지 않으면 메일도 나가지 않는다)
 * <li>이름·연락처 같은 개인정보를 사이트의 테이블에 복사하지 않고 접수 번호({@link PublicFormSubmission#id()})와 정원 계산에 필요한 값만 저장한다. 복사한 값에는 코어의 보유
 * 기간과 파기가 닿지 않는다
 * <li>접수를 파기할 때는 부르지 않는다
 * </ul>
 */
public interface PublicFormHandler {

    /**
     * 접수를 처리할 폼의 이름({@link PublicForm#key()}). 등록하지 않은 폼이면 앱이 시작하지 않는다.
     */
    String form();

    /**
     * 접수 하나를 처리한다.
     */
    void handle(PublicFormSubmission submission);

    /**
     * 폼 이름과 할 일로 처리기를 만든다.
     *
     * @param form
     *            폼 이름
     * @param action
     *            접수마다 할 일
     */
    static PublicFormHandler of(String form, Consumer<PublicFormSubmission> action) {
        return new PublicFormHandler() {

            @Override
            public String form() {
                return form;
            }

            @Override
            public void handle(PublicFormSubmission submission) {
                action.accept(submission);
            }
        };
    }
}
