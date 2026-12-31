package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.InvalidInputException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 파일의 생애주기와 공개 상태.
 *
 * <pre>
 * 업로드 ─▶ 임시(연결 없음, 비공개) ─ link ─▶ 사용 중 ─ 마지막 연결 해제 ─▶ 삭제 대기 ─ 커밋 직후 ─▶ 디스크 삭제 + 캐시 퍼지
 * </pre>
 *
 * <ul>
 * <li>기능은 글을 저장하는 <b>같은 트랜잭션</b>에서 {@link #link}를 부른다. 글 저장이 되돌려지면 연결도, 파일 삭제도 되돌려진다.
 * <li>파일은 여러 글이 함께 쓸 수 있다. 연결이 모두 풀려야 지운다. 디스크 삭제와 캐시 퍼지는 커밋된 뒤에 하고, 실패하면 1분마다 다시 한다.
 * <li>공개 상태는 연결에서 계산한다: 공개 글에 하나라도 연결되면 공개. 기능은 글의 상태가 바뀔 때 {@link #setOwnerVisibility}를 부른다(보통
 * {@code publishing.change}가 대신 부른다). 공개에서 비공개가 된 파일은 커밋 뒤에 캐시에서 지운다.
 * <li>격리된 파일은 연결과 관계없이 비공개이고 새로 연결할 수 없다({@link FileQuarantine}).
 * </ul>
 *
 * <p>
 * 누가 그 파일을 연결해도 되는지(올린 사람인지, 그 파일이 쓰인 글을 볼 수 있는지)는 이 서비스가 보지 않는다. 요청을 받는 쪽이 {@link FileAccess#requireLinkable}로 먼저
 * 확인한다.
 */
public interface StoredFiles {

    /** 본문 에디터의 이미지가 연결되는 자리. */
    String BODY_ROLE = "body";

    /**
     * 파일 id로 파일을 찾는다.
     */
    Optional<StoredFile> find(String fileId);

    /**
     * 글에 연결된 파일 전부(자리, 순서대로).
     */
    List<FileLink> links(Owner owner);

    /**
     * 글의 한 자리에 연결된 파일(순서대로).
     */
    List<FileLink> links(Owner owner, String role);

    /**
     * 글의 한 자리에 연결된 이미지를 공개 API가 내보내는 모양({@link PublicImage})으로 돌려준다(순서대로). 기능은 이 값을 응답에 그대로 넣는다.
     *
     * <p>
     * 주소는 media 도메인까지 채운다. 사본은 폭이 이름인 것만 넣는다({@code og} 사본은 {@link #ogImage}로 따로 얻는다). 대체 텍스트는 장식용이면 빈 문자열이다. 문서와 격리된
     * 파일은 넣지 않는다. 설명이 정해지지 않았거나 설명 요청 상태인 이미지는 공개 글에 있을 수 없지만(공개 전 검사가 막는다), 있더라도 설명 없는 이미지를 내보내지 않도록 결과에서 뺀다.
     *
     * @param owner
     *            글
     * @param role
     *            글 안에서의 자리
     */
    List<PublicImage> publicImages(Owner owner, String role);

    /**
     * {@link #publicImages(Owner, String)}와 같은 이미지를 파일 id로 찾을 수 있게 돌려준다. 기능이 자기 행(사진첩의 사진, 상품의 옵션 등)과 이미지를 대응시킬 때 사용한다.
     * 파일 id는 서버 안에서만 사용하고 공개 응답에는 {@link PublicImage}만 넣는다.
     *
     * <p>
     * 순회하는 순서는 연결의 순서다. {@link #publicImages(Owner, String)}가 제외하는 이미지(격리된 파일, 설명이 정해지지 않은 이미지)와 문서는 여기에도 없으므로, 행의 이미지를
     * 찾지 못하는 경우를 처리한다.
     *
     * @return 파일 id와 이미지. 수정할 수 없다
     */
    Map<String, PublicImage> publicImagesByFile(Owner owner, String role);

    /**
     * 여러 글의 같은 자리에 연결된 이미지를 한 번에 읽는다. 목록 응답에 대표 이미지를 넣을 때 글마다 {@link #publicImages(Owner, String)}를 부르면 글 수만큼 조회가
     * 되풀이되므로 목록은 이 메소드를 쓴다. 글마다의 결과는 {@link #publicImages(Owner, String)}와 같다.
     *
     * <pre>
     * Map&lt;Owner, List&lt;PublicImage&gt;&gt; covers = files.publicImages(rows.stream()
     *         .map(row -&gt; Owner.of("notice", row.id()))
     *         .toList(), "cover");
     * </pre>
     *
     * @param owners
     *            글들. 한 쪽 목록에 담을 만큼만 준다. 종류가 섞여 있어도 된다
     * @param role
     *            글 안에서의 자리
     * @return 글마다의 이미지(순서대로). 준 글이 준 순서대로 모두 들어 있고, 이미지가 없는 글은 빈 목록이다
     */
    default Map<Owner, List<PublicImage>> publicImages(Collection<Owner> owners, String role) {
        Map<Owner, List<PublicImage>> images = new LinkedHashMap<>();
        for (Owner owner : owners) {
            images.computeIfAbsent(owner, key -> publicImages(key, role));
        }
        return images;
    }

    /**
     * {@link #publicImages}와 같은 모양이되 관리자 미리보기용이다: 주소가 서명된 임시 주소(10분)이고, 설명을 아직 정하지 않은 이미지도 넣는다(대체 텍스트는 빈 문자열).
     */
    List<PublicImage> previewImages(Owner owner, String role);

    /**
     * 글의 한 자리에 연결된 문서를 공개 API가 내보내는 모양({@link PublicDocument})으로 돌려준다(순서대로). 공개가 아닌 파일과 격리된 파일은 넣지 않는다.
     */
    List<PublicDocument> publicDocuments(Owner owner, String role);

    /**
     * {@link #publicDocuments}와 같은 모양이되 관리자 미리보기용이다: 주소가 서명된 임시 주소다.
     */
    List<PublicDocument> previewDocuments(Owner owner, String role);

    /**
     * 공개하지 않는 글(회원 공개 콘텐츠 등)의 이미지를 {@link PublicImage} 모양으로 돌려준다: 주소가 <b>서명된 임시 주소</b>(10분)다. 파일의 공개 범위는 비공개 그대로이고, 이
     * 응답을 받은 사람만 그 시간 동안 볼 수 있다. 부르는 쪽이 "이 사람이 이 글을 봐도 되는가"를 먼저 확인한다. 응답은 캐시되지 않게 내보낸다.
     *
     * <p>
     * 회원이 올린 이미지는 설명을 강제하지 않으므로 설명을 정하지 않은 이미지도 넣는다(대체 텍스트는 빈 문자열).
     */
    List<PublicImage> signedImages(Owner owner, String role);

    /**
     * 공개하지 않는 글의 첨부 문서를 서명된 임시 주소로 돌려준다. {@link #signedImages}와 같은 조건이다.
     */
    List<PublicDocument> signedDocuments(Owner owner, String role);

    /**
     * 글의 공유 이미지({@code og:image}): 대표 이미지 자리({@link FileOwnerType#representativeRole()})의 첫 이미지에서 기준점 중심으로 자른 1200×630
     * 사본.
     *
     * <p>
     * 사본은 커밋 뒤에 만들어지므로 아직 없을 수 있다(또는 imaging이 멈춰 있다). 그때는 보관본과 사본 가운데 폭이 1200에 가장 가까운 것을 돌려준다.
     *
     * @return 대표 이미지 자리가 없는 종류이거나 그 자리에 이미지가 없으면 빈 값
     */
    Optional<OgImage> ogImage(Owner owner);

    /**
     * 글의 한 자리에 연결된 파일을 이 목록으로 맞춘다. 바뀐 연결만 반영한다: 목록에 없어진 파일은 연결을 풀고(다른 글이 쓰지 않으면 지운다), 새로 생긴 파일은 연결하고, 순서를 목록대로 맞춘다. 남아
     * 있는 연결의 설명과 기준점은 그대로다.
     *
     * <p>
     * 새 연결은 글의 지금 공개 범위({@link #setOwnerVisibility}로 정한 값, 기본 비공개)를 이어받는다. 이미 공개된 글에 파일을 붙이면 그 파일은 바로 공개된다. 이미지의 새 연결은
     * 올릴 때 적은 기본 설명이 있으면 그것으로 시작하고, 없으면 설명 상태가 정해지지 않은 채로 시작한다(글을 저장할 때 {@link LinkedImages#save}로 정한다).
     *
     * @param owner
     *            파일을 쓰는 글. 종류는 {@link FileOwnerType}으로 등록한 것이어야 한다
     * @param role
     *            글 안에서의 자리(예: {@code cover}, {@code attachment}, {@code body})
     * @param fileIds
     *            연결할 파일 id(순서대로). 같은 id가 두 번 있으면 한 번으로 본다
     * @throws InvalidInputException
     *             없는 파일이거나 격리된 파일을 새로 연결하려 할 때, 그 자리의 규칙({@link DocumentRule})이나 사이트 전체의 설정이 받지 않는 문서를 새로 연결하려 할 때
     */
    void link(Owner owner, String role, List<String> fileIds);

    /**
     * 글의 연결을 모두 푼다. 글을 영구 삭제할 때 부른다. 다른 글이 쓰지 않는 파일은 지운다.
     */
    void unlinkAll(Owner owner);

    /**
     * 글의 공개 범위를 알린다. 그 글의 연결({@code file_link.owner_visibility})을 바꾸고, 같은 트랜잭션에서 관련 파일의 공개 상태를 다시 계산한다. 공개에서 비공개가 된 파일은
     * 커밋 뒤에 캐시에서 지운다. 연결이 하나도 없는 글이어도 값은 남아, 나중에 붙이는 파일이 이어받는다.
     *
     * <p>
     * 설명이 끝나지 않은 이미지가 있는 글을 공개해도 되는지는 여기서 보지 않는다. 공개 전 검사는 {@code publishing.change}가 한다.
     *
     * <p>
     * <b>회원만 보는 글</b>(콘텐츠 종류 {@code ContentType.of(…).membersOnly(…)}, 또는 신고 대상의 {@code visibility()}가
     * {@code ContentVisibility.membersOnly(…)}이고 소유자 종류가 그 대상과 같은 이름)은 공개해도 파일을 공개하지 않는다(늘 비공개): 공개 파일은 로그인 없이 누구나 받고
     * 캐시에 남는다. 그 글의 이미지는 회원 API가 서명된 임시 주소({@link #signedImages})로 낸다.
     */
    void setOwnerVisibility(Owner owner, OwnerVisibility visibility);
}
