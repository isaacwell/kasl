package dev.isaacwell.kasl.security;

/**
 * {@link PublicWrite} 처리가 받은 값을 어떻게 다루는지.
 *
 * <p>
 * <b>개인정보를 받아 저장하는 처리는 여기에 없다.</b> 동의, 처리방침, 보관 기간과 파기가 함께 있어야 하므로 공개 폼({@code PublicForm})으로 만든다.
 */
public enum PublicWriteData {

    /**
     * 받은 값을 저장하지 않고 결과만 돌려준다(계산, 파일 만들기). 자유로운 글을 받을 수 있다. 처리하는 동안 코어가 DB 쓰기를 막으므로, 저장하거나 메일을 보내기로 하면 첫 실행에서 오류가 난다. 받은
     * 값을 로그에 남기거나 다른 서비스로 보내는 것은 코어가 막지 못하므로 하지 않는다.
     */
    NOT_STORED,

    /**
     * 저장하되 개인정보가 아닌 값만 받는다(투표, 고르는 설문). 받을 수 있는 형식은 enum, 정수, 불리언, {@code UUID}, {@code LocalDate}, 무늬와 길이를 정한 짧은
     * 글자뿐이다.
     */
    NO_PERSONAL_DATA
}
