package dev.isaacwell.kasl.files;

import java.util.function.LongPredicate;
import org.jspecify.annotations.Nullable;

/**
 * 파일 소유자의 종류 하나를 등록한다. 기능이 빈으로 등록한다.
 *
 * <p>
 * 파일에는 메뉴가 없으므로 "이 관리자가 이 파일을 봐도 되는가"는 파일이 연결된 글의 메뉴 권한으로 판단한다. 그래서 소유자 종류마다 어느 관리자 메뉴의 것인지 알려야 한다. 등록하지 않은 종류로는 파일을
 * 연결할 수 없다(연결은 됐는데 아무도 미리 볼 수 없는 파일이 생기지 않게).
 *
 * <pre>
 * &#64;Bean
 * FileOwnerType noticeFiles() {
 *     return FileOwnerType.of("notice", "notice")
 *             .withRepresentativeRole("cover");
 * }
 * </pre>
 *
 * @param type
 *            소유자 종류({@link Owner#type()})
 * @param menu
 *            그 글을 다루는 관리자 메뉴의 키. 이 메뉴의 보기 권한이 있으면 연결된 파일을 미리 볼 수 있다. {@code null}이면 최고관리자만 본다
 * @param representativeRole
 *            대표 이미지가 연결되는 자리의 이름(예: {@code cover}). 이 자리에 이미지가 연결되거나 그 기준점이 바뀌면 공유 이미지({@code og}) 사본을 만든다. 대표 이미지가 없는
 *            종류는 {@code null}
 * @param editableByAuthor
 *            회원이 편집기로 쓴 본문을 담는 종류면 "글쓴이가 지금 이 글을 고칠 수 있는가"({@link #withMemberBody}). 그 밖의 종류는 {@code null}
 */
public record FileOwnerType(String type, @Nullable String menu, @Nullable String representativeRole,
        @Nullable LongPredicate editableByAuthor) {

    /** 회원이 편집기로 쓴 본문을 담는 종류인지. */
    public boolean memberBody() {
        return editableByAuthor != null;
    }

    /**
     * 메뉴에 묶인 소유자 종류.
     */
    public static FileOwnerType of(String type, String menu) {
        return new FileOwnerType(type, menu, null, null);
    }

    /**
     * 메뉴가 없는 소유자 종류. 연결된 파일은 최고관리자만 미리 볼 수 있다.
     */
    public static FileOwnerType superAdminOnly(String type) {
        return new FileOwnerType(type, null, null, null);
    }

    /**
     * 대표 이미지의 자리를 정한 소유자 종류. 그 자리의 첫 이미지가 글의 공유 이미지({@code og:image})가 된다({@link StoredFiles#ogImage(Owner)}).
     *
     * @param role
     *            {@link StoredFiles#link}에 쓰는 자리 이름
     */
    public FileOwnerType withRepresentativeRole(String role) {
        return new FileOwnerType(type, menu, role, editableByAuthor);
    }

    /**
     * 회원이 편집기로 쓴 본문을 담는 소유자 종류. 회원 모듈의 {@code MemberBodies}로만 본문을 저장하고 내보낸다: 이미지는 그 회원이 올린 것만 붙고, 바깥 링크에는
     * {@code rel="ugc nofollow noopener"}가 붙는다. 관리자 본문의 저장과 출력({@link HtmlBodies})에 이 종류의 글을 넘기면 실패한다. 사이트는 이 종류마다 계약
     * 테스트({@code kasl-test}의 {@code MemberBodyContractTest})를 둔다.
     *
     * @param editableByAuthor
     *            글의 id를 받아, 글쓴이가 지금 이 글을 고칠 수 있으면 참. 신고로 가리거나 지운 글, 없는 글이면 거짓이다. 거짓인 글에만 쓰인 이미지는 올린 회원에게도 편집용 주소를 주지
     *            않는다. 읽기만 하고, 글쓴이인지는 보지 않는다
     */
    public FileOwnerType withMemberBody(LongPredicate editableByAuthor) {
        return new FileOwnerType(type, menu, representativeRole, editableByAuthor);
    }
}
