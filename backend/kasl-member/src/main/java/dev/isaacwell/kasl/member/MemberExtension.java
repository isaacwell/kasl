package dev.isaacwell.kasl.member;

import org.jspecify.annotations.Nullable;

/**
 * 사이트 부가 정보의 연결 지점 ({@code docs/recipes/modules.md} "회원"). 직분·소속 같은 사이트별 회원 정보를 사이트의 테이블에 두고, 이 인터페이스의 빈으로 회원 모듈에 잇는다:
 * 가입(승인 신청)·초대 가입의 요청에 칸이 더해지고, 내 정보에서 열람·수정되고, 관리자의 회원 상세에 보인다.
 *
 * <ul>
 * <li>값은 record 하나다. 칸의 타입이 입력 형식을 정한다(쓸 수 있는 타입은 {@link MemberField}). <b>모든 칸에 {@link MemberField}로 분류를 붙인다</b>(없으면
 * 앱이 시작하지 않는다). 입력 검증은 칸에 붙인 Bean Validation 애너테이션으로 한다.
 * <li>민감정보로 분류한 칸이 하나라도 있으면 모듈이 동의 항목 {@code sensitive-<key>}를 만들어 별도 동의를 강제한다(끌 수 없다). 동의 없이 민감정보 칸에 값이 오면 저장을 거부하고,
 * 동의를 철회하면 민감정보 칸을 비운다. 그래서 민감정보 칸은 비울 수 있는 타입({@code @Nullable})이어야 한다.
 * <li>칸의 이름과 필수·선택, 분류는 개인정보 처리방침의 초안에 자동으로 들어가고, 바꾸면 처리방침이 "갱신 필요"가 된다.
 * <li><b>값은 회원 본인이 적는다</b>: 가입할 때 적고 내 정보에서 언제든 모든 칸을 고친다. 관리자는 볼 수만 있다. 그래서 권한이나 등급을 가르는 데 쓰지 않는다. 관리자가 정하는 값(등급, 승인
 * 여부 등)은 사이트의 다른 테이블에 두고 관리자 화면에서 고친다.
 * <li>테이블은 사이트의 것이고 {@code kasl.member (id)}를 {@code ON DELETE CASCADE}로 참조한다. 회원 파기 검사가 그 참조로 남은 행을 찾는다. 파기(탈퇴, 강제 탈퇴,
 * 자동 파기)할 때는 회원 모듈이 {@link #delete}를 불러 지우므로, 외래 키를 빠뜨려도 값이 남지 않는다.
 * <li>{@link #save}와 {@link #delete}는 회원 모듈의 트랜잭션 안에서 불린다.
 * </ul>
 *
 * @param <T>
 *            부가 정보의 값(record)
 */
public interface MemberExtension<T extends Record> {

    /**
     * 부가 정보의 이름. 요청과 응답의 {@code extensions.<key>}에 쓴다. 소문자로 시작하고 소문자, 숫자, 붙임표만 쓴다.
     */
    String key();

    /**
     * 값의 타입.
     */
    Class<T> type();

    /**
     * 그 회원의 값. 없으면 {@code null}.
     *
     * <p>
     * 저장된 값을 지금의 타입으로 읽지 못하면(없앤 enum 상수 등) 그 칸을 {@code null}로 바꾸지 말고 예외를 던진다. 그러면 화면이 이 부가 정보를 읽지 못했다고 알리고 수정을 받지 않는다.
     * {@code null}로 바꾸면 회원이 다른 칸을 저장할 때 남아 있던 값이 지워진다. enum 상수를 없앨 때는 저장된 값을 옮기는 스키마 변경을 함께 넣는다.
     */
    @Nullable
    T find(long memberId);

    /**
     * 그 회원의 값을 저장한다(있으면 고친다).
     */
    void save(long memberId, T value);

    /**
     * 그 회원의 값을 지운다. 회원을 파기하는 트랜잭션에서 회원 행을 지우기 전에 불린다. 부른 뒤에도 {@link #find}가 값을 돌려주면 파기가 실패하고 되돌아간다. 값이 없어도 오류를 내지 않는다.
     */
    void delete(long memberId);

    /**
     * 가입(승인 신청)할 때 꼭 받아야 하는지. 참이면 가입 요청에 이 부가 정보가 없을 때 400이고, 가입 화면은 비울 수 없는 칸({@code @Nullable}이 아니거나 검증이 빈 값을 거부하는
     * 칸)에만 필수를 표시한다.
     */
    default boolean requiredAtSignup() {
        return false;
    }

    /**
     * 민감정보 동의 문구의 버전. 민감정보로 분류한 칸을 더하거나 빼면 올린다.
     */
    default String sensitiveConsentVersion() {
        return "1";
    }
}
