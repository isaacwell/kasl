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
}
