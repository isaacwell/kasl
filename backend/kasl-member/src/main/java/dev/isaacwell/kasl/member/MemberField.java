package dev.isaacwell.kasl.member;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 사이트 부가 정보({@link MemberExtension})의 칸에 붙이는 분류. 부가 정보 record의 <b>모든 칸</b>에 붙인다. 하나라도 빠지면 앱이 시작하지 않으므로 사이트의 통합 테스트(빌드)가
 * 실패한다.
 *
 * <p>
 * 분류와 관계없이 모든 칸은 회원 본인이 언제든 고친다. 권한이나 등급을 가르는 값을 두지 않는다({@link MemberExtension}).
 *
 * 입력 형식은 항목의 타입으로 정한다. <b>그 밖의 타입이면 앱이 시작하지 않는다.</b>
 *
 * <ul>
 * <li>{@code String}: 한 줄. {@link #multiline()}이 참이면 여러 줄. {@code @Size(max)}가 길이 한도다
 * <li>{@code enum}: 선택 목록. 선택지의 문구는 메시지 키 {@code <label>.<상수 이름>}이고, 없으면 앱이 시작하지 않는다
 * <li>{@code LocalDate}: 날짜
 * <li>{@code boolean}, {@code Boolean}: 체크. 동의를 받는 데 쓰지 않는다(동의는 {@link MemberConsentItem})
 * <li>{@code Integer}, {@code Long}: 정수. {@code @Min}과 {@code @Max}의 범위를 화면도 알린다
 * </ul>
 *
 * <pre>
 * public record MemberProfile(
 *         &#64;MemberField(value = MemberFieldClass.GENERAL, label = "site.member.profile.department") String department,
 *         &#64;MemberField(value = MemberFieldClass.SENSITIVE, label = "site.member.profile.position") &#64;Nullable String position) {
 * }
 * </pre>
 */
@Target(ElementType.RECORD_COMPONENT)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface MemberField {

    /**
     * 칸의 분류.
     */
    MemberFieldClass value();

    /**
     * 칸 이름의 메시지 키. 가입 화면, 민감정보 동의 문구, 관리자 화면, 개인정보 처리방침에 쓴다.
     */
    String label();

    /**
     * 여러 줄 입력란으로 받을지. {@code String} 항목에만 쓴다. 길이 한도는 {@code @Size(max)}로 정한다.
     */
    boolean multiline() default false;
}
