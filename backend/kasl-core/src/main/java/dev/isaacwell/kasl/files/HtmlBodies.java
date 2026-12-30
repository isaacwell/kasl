package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.internal.BodyHtmlRenderer;
import dev.isaacwell.kasl.files.internal.BodySaveCheck;
import dev.isaacwell.kasl.html.HtmlIssue;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.html.SanitizedHtml;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * 에디터 본문을 다루는 한 곳: 저장({@link #save}), 편집 화면에 넣기({@link #forEdit}), 화면용 출력({@link #render}, {@link #renderPreview})
 * ({@code docs/recipes/README.md} "코어가 제공하는 기능").
 *
 * <pre>
 * // 글을 저장하는 트랜잭션 안에서 (글은 이미 저장돼 id가 있어야 한다)
 * SavedBody body = bodies.save(admin, Owner.of("notice", id), request.body());
 * notice.changeBody(body.html(), body.sanitizerVersion());
 *
 * // 공개 응답을 만들 때
 * RenderedHtml html = bodies.render(Owner.of("notice", id), notice.getBody(), locale);
 * </pre>
 *
 * <p>
 * 저장본과 출력본은 다르다. 저장본의 이미지는 파일 id만 갖고, 출력할 때 주소·{@code srcset}·가로세로·대체 텍스트를 채운다. 그래서 media 도메인을 바꾸거나 다른 관리자가 이미지 설명을 채워도
 * 본문을 다시 저장하지 않는다.
 */
@Transactional
public class HtmlBodies {

    private final HtmlSanitizer sanitizer;

    private final LinkedImages images;

    private final BodyHtmlRenderer renderer;

    /**
     * 회원이 쓰는 본문의 최대 길이(태그까지 센 글자 수). 요청이 넘으면 정화하지 않고 거부한다. 정화한 저장본에도 같은 한도를 둔다: 저장본이 요청보다 길어질 수 있고, 한도를 넘는 저장본을 두면 글쓴이가
     * 그 글을 다시 저장하지 못한다.
     */
    public static final int MEMBER_MAX_LENGTH = 200_000;

    /**
     * 회원이 쓰는 본문에 든 태그의 최대 수(여는 것과 닫는 것을 따로 센다). 짧은 태그만 이어 붙인 요청이 정화와 출력에 드는 시간을 길게 만들지 못하게 한다. 가장 큰 표 하나(칸 2,000개)는
     * 들어간다. 정화한 저장본에도 같은 한도를 둔다.
     */
    public static final int MEMBER_MAX_TAGS = 20_000;

    /** 회원이 쓰는 본문에 든 표의 칸을 모두 합친 최대 수. 가장 큰 표(칸 2,000개) 둘이 들어간다. */
    public static final int MEMBER_MAX_TABLE_CELLS = 4_000;

    /** 회원이 쓰는 본문에 넣을 수 있는 이미지 수(같은 이미지를 두 번 넣으면 둘로 센다). */
    public static final int MEMBER_MAX_IMAGES = 20;

    /** 회원이 쓰는 본문에 넣을 수 있는 동영상 수. */
    public static final int MEMBER_MAX_VIDEOS = 10;

    private final Supplier<List<BodySaveCheck>> checks;

    private final FileOwnerTypes ownerTypes;

    /**
     * @param sanitizer
     *            HTML 정화
     * @param images
     *            이미지 연결과 설명 반영
     * @param renderer
     *            출력 함수의 구현
     * @param checks
     *            저장 전의 검사(개인정보 노출 경고 등). 저장할 때마다 꺼낸다
     * @param ownerTypes
     *            등록된 소유자 종류(회원이 쓴 본문인지 가린다)
     */
    public HtmlBodies(HtmlSanitizer sanitizer, LinkedImages images, BodyHtmlRenderer renderer,
            Supplier<List<BodySaveCheck>> checks, FileOwnerTypes ownerTypes) {
        this.sanitizer = sanitizer;
        this.images = images;
        this.renderer = renderer;
        this.checks = checks;
        this.ownerTypes = ownerTypes;
    }

    /**
     * 본문을 저장할 준비를 한다: 정화하고, 본문의 이미지를 글에 연결하고, 이미지 설명을 반영한다. 글의 본문 자리({@link StoredFiles#BODY_ROLE})와 요청의 {@code body}
     * 필드를 쓴다.
     *
     * @see #save(AdminPrincipal, Owner, String, String, BodyRequest)
     */
    public SavedBody save(AdminPrincipal admin, Owner owner, BodyRequest body) {
        return save(admin, owner, StoredFiles.BODY_ROLE, "body", body);
    }

    /**
     * 본문을 저장할 준비를 한다. 글을 저장하는 트랜잭션 안에서 부른다.
     *
     * <ol>
     * <li>HTML을 정화한다. 저장을 막아야 하는 문제(대비가 낮은 글자 색, 제목 없는 표, 허용하지 않는 동영상, 제목·소리·자막·화면 해설·대본을 갖추지 않은 동영상)가 있으면 거부한다.
     * <li>본문에 새로 들어온 이미지가 이 관리자가 붙여도 되는 파일인지 본다(자기가 올린 임시 파일이거나, 볼 수 있는 글에 쓰인 파일). 남의 파일 id를 본문에 적어 붙일 수 없다.
     * <li>본문의 이미지와 글의 연결을 맞춘다: 새로 들어온 이미지는 연결하고, 빠진 이미지는 연결을 푼다(다른 글이 쓰지 않으면 지워진다).
     * <li>이미지 설명을 반영한다. 바뀐 설명은 감사 로그에 남는다. 설명 상태를 정하지 않은 이미지가 남으면 거부한다.
     * <li>등록된 저장 전 검사({@link BodySaveCheck})를 부른다. 제목·본문에 개인정보 노출 후보가 있는데 아직 확인하지 않은 요청이면 422
     * {@code exposure-warning}이다.
     * </ol>
     *
     * @param admin
     *            저장하는 관리자
     * @param owner
     *            글. 종류는 {@link FileOwnerType}으로 등록한 것이어야 한다
     * @param role
     *            이 본문의 이미지가 연결되는 자리
     * @param field
     *            요청에서 이 본문의 필드 이름(오류 응답의 {@code errors[].field}에 쓴다)
     * @param body
     *            에디터가 보낸 본문
     * @return 엔티티에 적을 저장본과 정화 규칙 버전
     * @throws InvalidInputException
     *             위의 거부 사유
     * @throws DescriptionRequiredException
     *             이미 공개된 글의 이미지를 설명 요청으로 바꾸려 할 때(409 {@code description-required}와 이미지 수 {@code imageCount})
     */
    public SavedBody save(AdminPrincipal admin, Owner owner, String role, String field, BodyRequest body) {
        requireAdminBody(owner);
        SanitizedHtml sanitized = sanitize(field, body, false);
        images.save(admin, owner, role, field + ".images", sanitized.fileIds(),
                Objects.requireNonNullElse(body.images(), List.<ImageDescriptionRequest>of()));
        for (BodySaveCheck check : checks.get()) {
            check.check(owner, field, sanitized.html());
        }
        return new SavedBody(sanitized.html(), sanitized.version());
    }

    /**
     * 회원이 쓴 본문을 저장할 준비를 한다. 회원 모듈의 {@code MemberBodies}가 부른다. 사이트 코드는 이것이 아니라 {@code MemberBodies.save}를 쓴다.
     *
     * <p>
     * 정화는 관리자의 {@link #save}와 같다. 다른 것:
     * <ul>
     * <li>본문의 크기, 태그·표의 칸·이미지·동영상 수의 한도를 본다. 크기와 태그 수는 정화하기 전과 뒤에 모두 본다.
     * <li>접근성 문제({@link HtmlIssue#accessibility()})는 저장을 막지 않는다. 편집기가 안내한다. 이미지마다 대체 텍스트를 입력하거나 장식용을 고르는 것만 꼭 있어야 한다.
     * 기준에 못 미치는 글자 색은 정화에서 빠져 기본 글자 색으로 저장된다.
     * <li>새로 붙이는 이미지는 {@code author}가 허락한 것만 받고, "설명 요청"을 받지 않고, 이미지 설명을 감사 로그에 남기지 않는다.
     * <li>등록된 저장 전 검사({@link BodySaveCheck})는 부르지 않는다: 개인정보 노출 검사는 제목과 함께, 가린 글인지에 따라 다르게 기능이
     * 부른다({@code MemberBodies.exposureText}).
     * </ul>
     *
     * @throws IllegalStateException
     *             {@link FileOwnerType#withMemberBody}로 등록하지 않은 종류일 때
     * @throws InvalidInputException
     *             위의 거부 사유
     */
    public SavedBody saveByMember(BodyAuthor author, Owner owner, String field, BodyRequest body) {
        requireMemberBody(owner);
        requireWithinLimits(field, body);
        SanitizedHtml sanitized = sanitize(field, body, true);
        requireMarkupWithinLimits(field, sanitized.html());
        if (count(sanitized.html(), "<td") + count(sanitized.html(), "<th") > MEMBER_MAX_TABLE_CELLS) {
            throw limit(field, "kasl.html.error.body-too-many-cells", MEMBER_MAX_TABLE_CELLS);
        }
        if (count(sanitized.html(), "<img ") > MEMBER_MAX_IMAGES) {
            throw limit(field, "kasl.html.error.body-too-many-images", MEMBER_MAX_IMAGES);
        }
        if (count(sanitized.html(), "<div data-kasl-video=") > MEMBER_MAX_VIDEOS) {
            throw limit(field, "kasl.html.error.body-too-many-videos", MEMBER_MAX_VIDEOS);
        }
        images.saveByMember(author, owner, StoredFiles.BODY_ROLE, field + ".images", sanitized.fileIds(),
                Objects.requireNonNullElse(body.images(), List.<ImageDescriptionRequest>of()));
        return new SavedBody(sanitized.html(), sanitized.version());
    }

    private SanitizedHtml sanitize(String field, BodyRequest body, boolean member) {
        SanitizedHtml sanitized = sanitizer.sanitize(body.html());
        List<FieldMessage> messages = new ArrayList<>();
        for (Map.Entry<HtmlIssue, Integer> issue : sanitized.issues()
                .entrySet()) {
            if (member && issue.getKey()
                    .accessibility()) {
                continue;
            }
            messages.add(FieldMessage.of(field + ".html", issue.getKey()
                    .messageKey(), issue.getValue()));
        }
        if (!messages.isEmpty()) {
            throw new InvalidInputException(messages);
        }
        return sanitized;
    }

    private static void requireWithinLimits(String field, BodyRequest body) {
        requireMarkupWithinLimits(field, body.html());
        List<ImageDescriptionRequest> descriptions = body.images();
        if (descriptions != null && descriptions.size() > MEMBER_MAX_IMAGES) {
            throw limit(field, "kasl.html.error.body-too-many-images", MEMBER_MAX_IMAGES);
        }
    }

    private static void requireMarkupWithinLimits(String field, String html) {
        if (html.length() > MEMBER_MAX_LENGTH) {
            throw limit(field, "kasl.html.error.body-too-long", MEMBER_MAX_LENGTH);
        }
        if (count(html, "<") > MEMBER_MAX_TAGS) {
            throw limit(field, "kasl.html.error.body-too-complex");
        }
    }

    private static InvalidInputException limit(String field, String key, Object... arguments) {
        return new InvalidInputException(List.of(FieldMessage.of(field + ".html", key, arguments)));
    }

    private static int count(String text, String part) {
        int found = 0;
        for (int index = text.indexOf(part); index >= 0; index = text.indexOf(part, index + part.length())) {
            found++;
        }
        return found;
    }

    private void requireMemberBody(Owner owner) {
        if (!memberBody(owner)) {
            throw new IllegalStateException("회원이 쓴 본문을 담는 종류로 등록하지 않았습니다(FileOwnerType의 withMemberBody): " + owner
                    .type());
        }
    }

    /** 회원이 쓴 본문을 관리자 본문의 함수로 다루면 바깥 링크의 rel이 빠지고 비공개 이미지가 사라진다. */
    private void requireAdminBody(Owner owner) {
        if (memberBody(owner)) {
            throw new IllegalStateException("회원이 쓴 본문은 MemberBodies로 저장하고 내보내세요: " + owner.type());
        }
    }

    private boolean memberBody(Owner owner) {
        return ownerTypes.find(owner.type())
                .filter(FileOwnerType::memberBody)
                .isPresent();
    }

    /**
     * 글을 열 때 에디터에 넣을 본문(저장본과 이미지 설명 목록).
     */
    @Transactional(readOnly = true)
    public BodyView forEdit(Owner owner, String storedHtml) {
        return forEdit(owner, StoredFiles.BODY_ROLE, storedHtml);
    }

    /**
     * {@link #forEdit(Owner, String)}과 같되 자리를 지정한다.
     */
    @Transactional(readOnly = true)
    public BodyView forEdit(Owner owner, String role, String storedHtml) {
        return new BodyView(storedHtml, images.forEdit(owner, role));
    }

    /**
     * 저장본을 <b>공개 화면용</b> 출력본으로 바꾼다. 공개 API와 첫 HTML이 쓴다.
     *
     * <ul>
     * <li>이미지: media 주소, {@code content} 슬롯 사본으로 만든 {@code srcset}·{@code sizes}, 보관본의 {@code width}·{@code height},
     * 연결의 대체 텍스트(장식용은 빈 값). 이미지 내용을 옮긴 글은 이미지 아래의 접는 영역으로. 공개가 아닌 파일, 격리된 파일, 연결이 풀린 파일, 설명이 정해지지 않은 이미지는 내지 않는다.
     * <li>글자 색: 전용 속성을 {@code style}의 변수로({@code --kasl-text-light}, 공개 다크 모드를 켠 사이트는 밝기를 보정한
     * {@code --kasl-text-dark}도).
     * <li>표: 병합한 칸이 있으면 제목 칸에 {@code id}, 내용 칸에 {@code headers}를 넣는다. {@code id}는 글마다 달라 한 페이지 안에서 겹치지 않는다. 병합이 없으면 제목
     * 칸에 {@code scope}를 넣는다.
     * <li>새 창 링크: "새 창" 글자를 붙인다 (KWCAG 7.2.1).
     * <li>동영상: 허용한 출처의 {@code iframe}(관리자가 입력한 제목. 없는 옛 저장본은 "YouTube 동영상 1"처럼 순번), 화면 해설판 링크, "배경 음악뿐" 알림, 그 아래의 대본.
     * </ul>
     * 출력 전에 저장본을 지금의 규칙으로 한 번 더 정화한다. 옛 규칙으로 저장된 글이 그대로 나가지 않게 하는 두 번째 방어선이다.
     *
     * @param locale
     *            글의 언어(붙이는 글자 "새 창" 등의 언어)
     */
    @Transactional(readOnly = true)
    public RenderedHtml render(Owner owner, String storedHtml, Locale locale) {
        requireAdminBody(owner);
        return renderer.render(owner, StoredFiles.BODY_ROLE, storedHtml, locale, BodyHtmlRenderer.Audience.PUBLIC);
    }

    /**
     * 저장본을 <b>관리자 미리보기용</b> 출력본으로 바꾼다. 공개용과 같되 이미지를 서명된 임시 주소(10분)로 내고, 설명이 아직 없는 이미지도 보여 준다.
     */
    @Transactional(readOnly = true)
    public RenderedHtml renderPreview(Owner owner, String storedHtml, Locale locale) {
        requireAdminBody(owner);
        return renderer.render(owner, StoredFiles.BODY_ROLE, storedHtml, locale, BodyHtmlRenderer.Audience.PREVIEW);
    }

    /**
     * 자리를 지정하는 출력.
     *
     * @param preview
     *            관리자 미리보기용인지
     */
    @Transactional(readOnly = true)
    public RenderedHtml render(Owner owner, String role, String storedHtml, Locale locale, boolean preview) {
        requireAdminBody(owner);
        return renderer.render(owner, role, storedHtml, locale, preview
                ? BodyHtmlRenderer.Audience.PREVIEW
                : BodyHtmlRenderer.Audience.PUBLIC);
    }

    /**
     * 회원이 쓴 저장본을 화면용 출력본으로 바꾼다. 회원 모듈의 {@code MemberBodies}가 부른다. {@link #render}와 같이 지금의 규칙으로 한 번 더 정화한다. 다른 것: 바깥 링크에
     * {@code rel="ugc nofollow noopener"}를 붙이고, 비공개 이미지는 서명된 임시 주소(10분)로 낸다. 부르는 쪽이 "이 사람이 이 글을 봐도 되는가"를 먼저 확인한다.
     */
    @Transactional(readOnly = true)
    public RenderedHtml renderByMember(Owner owner, String storedHtml, Locale locale) {
        requireMemberBody(owner);
        return renderer.render(owner, StoredFiles.BODY_ROLE, storedHtml, locale, BodyHtmlRenderer.Audience.MEMBER);
    }

    /**
     * 저장본을 <b>글자만의 글</b>로 바꾼다. 관리자가 신고나 개인정보 노출을 판단할 때 HTML로 그리지 않고 읽는 글이다. 구조는 글자로 남는다: 목록의 "-"와 번호, 표의 행마다 한 줄, 인용의
     * "&gt;", 링크의 주소, 이미지의 대체 텍스트와 이미지 내용을 옮긴 글, 동영상의 제목·주소·대본.
     *
     * @param locale
     *            붙이는 말("이미지", "동영상")의 언어
     */
    @Transactional(readOnly = true)
    public String reviewText(Owner owner, String storedHtml, Locale locale) {
        return renderer.text(owner, StoredFiles.BODY_ROLE, storedHtml, locale);
    }

    /**
     * 개인정보 노출 검사에 넘길 글: 본문의 글자에 이미지의 대체 텍스트와 이미지 내용을 옮긴 글, 표와 동영상의 제목·대본, 전화·이메일 링크의 번호와 주소를 더한 것이다. 언어에 따라 달라지지 않는다:
     * 검사기가 같은 글인지 비교한다.
     */
    @Transactional(readOnly = true)
    public String exposureText(Owner owner, String storedHtml) {
        return renderer.text(owner, StoredFiles.BODY_ROLE, storedHtml, null);
    }
}
