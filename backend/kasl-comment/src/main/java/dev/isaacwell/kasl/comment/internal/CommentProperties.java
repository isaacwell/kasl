package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentTarget;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 댓글 모듈의 설정({@code kasl.comment.*}). 댓글을 쓸 수 있는 사람과 검토 방식은 여기가 아니라 기능의 {@link CommentTarget}과 관리자 화면 "댓글 설정"이 정한다.
 *
 * @param ipHashRetention
 *            작성자 IP 해시의 보관 기간(작성 뒤). 기본 7일, 1일~30일. 매시 작업이 실행 간격만큼 앞당겨 비운다
 * @param bodyMaxLength
 *            본문의 최대 글자 수. 기본 1,000, 상한 3,000
 * @param linkLimit
 *            본문의 링크가 이 수를 넘으면 승인 대기로 보낸다. 기본 2, 0~10(0이면 링크가 하나라도 있으면 대기)
 * @param minWriteTime
 *            작성 화면을 연 뒤 이 시간 안에 보낸 글은 승인 대기로 보낸다(자동 등록기 거르기). 기본 3초
 * @param adminDisplayName
 *            관리자 답글의 표시 이름. 기본 "운영자"
 * @param illegalFilmingNotice
 *            댓글 폼의 불법촬영물 사전 안내를 보일지. 기본 보임. <b>사전조치의무사업자(전기통신사업법 시행령 제30조의6 ② 4호, 유통방지 고시 제8조)는 끌 수 없다</b>:
 *            {@code kasl.legal.preventive-measure-operator}가 {@code yes}인데 끄면 앱이 시작하지 않는다
 * @param reservedNicknames
 *            닉네임에 쓸 수 없는 낱말(정규화해, 영문 낱말은 낱말 단위로 비교한다). 관리자·운영자·admin·탈퇴한 회원 등 기본 낱말, 사이트 주소, 사이트 이름에 더한다. 회원의 닉네임에도
 *            적용된다: 회원 댓글에도 닉네임이 보인다
 * @param deleteLinkPerAddressHour
 *            삭제 확인 링크 요청의 주소별 한 시간 한도. 기본 3번, 1~20. 주소가 맞든 틀리든 센다. 넘으면 같은 204로 답하고 메일은 보내지 않는다
 * @param deleteLinkPerAddressDay
 *            삭제 확인 링크 요청의 주소별 하루 한도. 기본 10번, 1~100
 * @param deleteLinkPerCommentHour
 *            삭제 확인 링크 요청의 댓글별 한 시간 한도. 기본 3번, 1~20
 */
@Validated
@ConfigurationProperties("kasl.comment")
public record CommentProperties(
        @DefaultValue("7d") @NotNull @DurationMin(days = 1) @DurationMax(days = 30) Duration ipHashRetention,
        @DefaultValue("1000") @Min(1) @Max(3000) int bodyMaxLength, @DefaultValue("2") @Min(0) @Max(10) int linkLimit,
        @DefaultValue("3s") @NotNull @DurationMax(minutes = 1) Duration minWriteTime,
        @DefaultValue("운영자") @NotBlank @Size(max = 20) String adminDisplayName,
        @DefaultValue("true") boolean illegalFilmingNotice,
        @DefaultValue List<@NotBlank @Size(max = 20) String> reservedNicknames,
        @DefaultValue("3") @Min(1) @Max(20) int deleteLinkPerAddressHour,
        @DefaultValue("10") @Min(1) @Max(100) int deleteLinkPerAddressDay,
        @DefaultValue("3") @Min(1) @Max(20) int deleteLinkPerCommentHour) {
}
