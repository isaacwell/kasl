package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.BodyView;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.member.internal.MemberProperties;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * 회원이 편집기로 쓴 본문의 저장과 출력. 회원이 글을 쓰는 기능은 본문을 이 클래스로만 다룬다({@code docs/recipes/member-writing.md}).
 *
 * <pre>
 * // 글의 파일 소유자 종류: 회원이 쓰는 본문임을 표시하고, 글쓴이가 지금 고칠 수 있는 글인지 답한다
 * FileOwnerType.superAdminOnly("club-post").withMemberBody(id -&gt; repository.isEditable(id))
 *
 * // 컨트롤러: 트랜잭션을 열기 전에 횟수를 센다(빠뜨리면 save가 센다)
 * bodies.countWrite(member);
 *
 * // 저장: 글을 저장하는 트랜잭션 안에서. 저장본과 정화 규칙 버전을 함께 적는다
 * SavedBody saved = bodies.save(member, owner, request.body());
 * exposures.checkWrite(owner, Map.of("title", title, "body", bodies.exposureText(owner, saved.html())));
 *
 * // 읽기
 * bodies.render(owner, storedHtml, locale);      // 화면에 그릴 HTML
 * bodies.forEdit(owner, storedHtml);             // 글쓴이의 편집기에 넣을 본문
 * bodies.reviewText(owner, storedHtml, locale);  // 관리자가 신고·노출 점검에서 읽을 글자
 * </pre>
 *
 * <p>
 * 편집기, 정화 규칙, 이미지 설명은 관리자의 본문({@link HtmlBodies})과 같다. 다른 것:
 * <ul>
 * <li>본문에 새로 넣는 이미지는 그 회원이 올린 것만 받는다. 회원 업로드를 켜지 않은 사이트에서는 새 이미지를 받지 않는다. 남의 파일과 없는 파일은 똑같이 거부한다.
 * <li>접근성 문제(제목 없는 표, 자막을 확인하지 않은 동영상 등)는 편집기가 안내만 하고 저장을 막지 않는다. 이미지마다 대체 텍스트를 입력하거나 장식용을 고르는 것만 꼭 있어야 한다.
 * <li>크기와 태그·표의 칸·이미지·동영상 수의 한도가 있다({@link HtmlBodies#MEMBER_MAX_LENGTH} 등).
 * <li>회원마다 쓰고 고치는 횟수의 한도가 있다(기본 10분에 20번, {@code kasl.member.writing.member-per-ten-minutes}). 이 클래스로 저장하는 기능을 모두 합쳐
 * 센다.
 * <li>글을 쓰기 시작한 회원과 지금 로그인한 회원이 다르면 저장하지 않는다.
 * <li>바깥 링크에 {@code rel="ugc nofollow noopener"}를 붙여 내보낸다.
 * </ul>
 */
public class MemberBodies {

    /** 이 요청에서 이미 횟수를 센 회원의 id를 두는 요청 속성. */
    private static final String COUNTED = MemberBodies.class.getName() + ".counted";

    private final HtmlBodies bodies;

    private final MemberUploads uploads;

    private final RateLimiter rateLimiter;

    private final RateLimitPolicy writePolicy;

    MemberBodies(HtmlBodies bodies, MemberUploads uploads, RateLimiter rateLimiter, MemberProperties.Writing settings) {
        this.bodies = bodies;
        this.uploads = uploads;
        this.rateLimiter = rateLimiter;
        this.writePolicy = RateLimitPolicy.of("member-write", settings.memberPerTenMinutes(), Duration.ofMinutes(10));
    }

    /**
     * 이 회원의 쓰기(고치기 포함) 한 번을 센다. 컨트롤러가 트랜잭션을 열기 전에 부른다: 횟수는 따로 커밋하므로 트랜잭션 안에서 세면 요청 하나가 DB 연결 둘을 겹쳐 잡는다. 부르지 않은 요청은
     * {@link #save}가 세므로 빠뜨려도 한도는 있고, 불렀으면 {@link #save}가 다시 세지 않는다.
     *
     * @throws RateLimitExceededException
     *             한도를 넘었을 때(429)
     */
    public void countWrite(MemberPrincipal member) {
        RateLimitResult result = rateLimiter.hit(writePolicy, "member:" + member.id());
        if (!result.allowed()) {
            throw new RateLimitExceededException(result);
        }
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            request.setAttribute(COUNTED, member.id(), RequestAttributes.SCOPE_REQUEST);
        }
    }

    /** 이 요청에서 {@link #countWrite}로 센 것이 있으면 쓰고, 없으면 지금 센다. */
    private void countOnce(MemberPrincipal member) {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request == null || !Long.valueOf(member.id())
                .equals(request.getAttribute(COUNTED, RequestAttributes.SCOPE_REQUEST))) {
            countWrite(member);
        }
        if (request != null) {
            request.removeAttribute(COUNTED, RequestAttributes.SCOPE_REQUEST);
        }
    }

    /**
     * 글을 쓰기 시작한 회원이 지금 로그인한 회원인지 본다. {@link #save}가 부르므로 새 글에서는 따로 부르지 않는다. 고칠 때는 글쓴이인지 확인하기 전에 부른다: 그러지 않으면 회원이 바뀐
     * 것인데도 "권한이 없습니다"로 끝나 까닭을 알 수 없다.
     *
     * @throws InvalidInputException
     *             글을 쓰기 시작한 회원의 id가 없을 때(400)
     * @throws MemberWriterChangedException
     *             다른 회원일 때(409)
     */
    public void requireSameWriter(MemberPrincipal member, MemberBodyRequest body) {
        // 기능의 요청이 본문에 @Valid를 빠뜨렸으면 검증을 거치지 않은 값이 온다: 비교를 건너뛰지 않고 거부한다
        Long writerId = body.writerId();
        if (Objects.isNull(writerId)) {
            throw new InvalidInputException(List.of(FieldMessage.of("body.writerId", "kasl.validation.required")));
        }
        if (writerId != member.id()) {
            throw new MemberWriterChangedException();
        }
    }

    /**
     * 요청의 {@code body} 필드로 받은 본문을 저장할 준비를 한다: 정화하고, 이미지를 글에 연결하고, 이미지 설명을 반영한다. 글을 저장하는 트랜잭션 안에서, 이 회원이 이 글을 고쳐도 되는지
     * 확인한 뒤에 부른다. 이어서 {@link #exposureText}로 개인정보 노출 검사를 부른다.
     *
     * @return 글에 적을 저장본과 정화 규칙 버전({@code html_sanitizer_version} 열). 읽을 것이 없으면 {@link SavedBody#isEmpty()}가 참이다
     * @throws InvalidInputException
     *             글을 쓰기 시작한 회원의 id가 없거나, 한도를 넘었거나, 허용하지 않는 출처의 동영상이 있거나, 붙일 수 없는 이미지이거나, 대체 텍스트와 장식용 가운데 고르지 않은 이미지가 있을
     *             때
     * @throws MemberWriterChangedException
     *             글을 쓰기 시작한 회원과 지금 로그인한 회원이 다를 때(409)
     * @throws RateLimitExceededException
     *             쓰고 고치는 횟수의 한도를 넘었을 때(429)
     * @throws IllegalStateException
     *             글의 종류를 {@code FileOwnerType.withMemberBody}로 등록하지 않았을 때
     */
    public SavedBody save(MemberPrincipal member, Owner owner, MemberBodyRequest body) {
        requireSameWriter(member, body);
        countOnce(member);
        return bodies.saveByMember(fileId -> uploads.findLinkable(member, fileId), owner, "body", body
                .toBodyRequest());
    }

    /**
     * 글쓴이의 편집기에 넣을 본문(저장본과 이미지 설명 목록). 글쓴이 본인에게만 내보낸다.
     */
    public BodyView forEdit(Owner owner, String storedHtml) {
        return bodies.forEdit(owner, storedHtml);
    }

    /**
     * 화면에 그릴 HTML. 지금의 규칙으로 한 번 더 정화한다. 비공개 이미지는 서명된 임시 주소(10분)로 나가므로, 이 글을 읽어도 되는 사람인지 확인한 뒤에 부른다.
     *
     * @param locale
     *            붙이는 글자("새 창" 등)의 언어
     */
    public RenderedHtml render(Owner owner, String storedHtml, Locale locale) {
        return bodies.renderByMember(owner, storedHtml, locale);
    }

    /**
     * 관리자가 신고나 노출 점검에서 읽을 글: 글자만이라 화면에 그려도 링크·이미지·동영상이 살아 있지 않다. 목록·표의 구조, 링크의 주소, 이미지의 대체 텍스트와 이미지 내용, 동영상의 제목·주소·대본이
     * 글자로 들어 있다.
     */
    public String reviewText(Owner owner, String storedHtml, Locale locale) {
        return bodies.reviewText(owner, storedHtml, locale);
    }

    /**
     * 개인정보 노출 검사({@code Exposures})에 넘길 글. 쓰기, 고치기, 점검({@code ExposureSource})이 모두 이 값을 넘겨야 같은 글로 알아본다. 이미지의 대체 텍스트와
     * 이미지 내용, 전화·이메일 링크의 번호와 주소도 들어가므로 {@link #save} 뒤에 부른다.
     */
    public String exposureText(Owner owner, String storedHtml) {
        return bodies.exposureText(owner, storedHtml);
    }
}
