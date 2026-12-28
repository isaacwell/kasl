package dev.isaacwell.kasl.exposure;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.files.Owner;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 개인정보 노출 예방 (개인정보 보호법 제34조의2 ①). 자기 표에 글을 쓰는 모듈·기능이 주입받아 쓴다. 관리자가 쓰는 본문({@code HtmlBodies.save})과 콘텐츠 종류의 글은 코어가 알아서
 * 본다.
 *
 * <ul>
 * <li><b>저장 전 경고</b>({@link #checkWrite}): 저장 트랜잭션에서 부른다. 찾으면 아직 확인하지 않은 요청은 422 {@code exposure-warning}으로 돌려보내고, 확인한
 * 요청(헤더 {@value ExposureFeature#CONFIRM_HEADER})은 감사 로그에 남기고 그 글을 "개인정보 노출 점검" 목록에 올린다. 막지 않는다.
 * <li><b>밤마다의 점검</b>({@link #scan}): 등록된 콘텐츠 종류의 공개 글(휴지통 제외)과 {@link ExposureSource}가 내주는 글을 모두 다시 본다. 예약 작업이 부르므로
 * 사이트는 테스트에서만 부른다.
 * <li><b>작성자의 고침</b>: 가린 글은 작성자 본인에게만 이유({@link #hiddenNotice})와 함께 보인다. 작성자가 고쳐 저장하면({@link #checkAuthorEdit}) 바로 다시
 * 검사하고, 가린 채로 관리자의 확인을 기다린다.
 * <li><b>다른 경로의 삭제와 숨김 해제</b>: 글을 지우거나 다시 보이게 한 트랜잭션에서 {@link #targetDeleted}, {@link #targetShown}으로 알린다.
 * </ul>
 * 목록과 처리([가리기]·[되돌리기]·[문제없음])는 코어의 "개인정보 노출 점검" 화면이 한다. 숨긴 글은 {@value ComplianceDefaults#TEMPORARY_MEASURE_MAX_DAYS}일
 * 안에 관리자가 처리를 정한다. 찾은 값은 어디에도 저장하지 않는다.
 */
public interface Exposures {

    /**
     * 저장하려는 글을 본다. 저장 트랜잭션 안에서 부른다.
     *
     * @param owner
     *            글
     * @param fields
     *            자리 이름 → 글(HTML이어도 된다)
     * @throws ExposureWarningException
     *             찾았는데 아직 확인하지 않은 요청일 때
     */
    void checkWrite(Owner owner, Map<String, String> fields);

    /**
     * 등록된 모든 종류를 이어서 본다. 종류마다 {@value ExposureFeature#SCAN_BUDGET}개까지 보고, 다 못 보면 다음 실행이 이어서 본다. 검사 규칙의 버전이 바뀌었으면 처음부터
     * 본다. 끝에 처리 기한을 넘긴 숨긴 글을 감사 로그에 남긴다.
     *
     * @return 이번에 본 글 수
     */
    int scan();

    /**
     * 그 글이 개인정보 노출로 가려져 있으면 작성자에게 보일 이유. 모듈은 작성자 본인에게만 이 이유와 함께 글을 보이고, 다른 사람에게는 지금처럼 보이지 않는다. 부른 쪽의 트랜잭션에서 읽는다.
     *
     * @return 가린 글이 아니면 빈 값
     */
    Optional<HiddenNotice> hiddenNotice(Owner owner);

    /**
     * 작성자가 가린 글을 고쳐 저장할 때 부른다(저장 트랜잭션 안에서). 쓰기와 같이 노출 후보가 있는데 아직 확인하지 않은 요청은 422 {@code exposure-warning}으로 돌려보내고, 그
     * 밖에는 {@link #recordAuthorEdit(Owner, Map)}처럼 적는다. 확인 값을 요청 헤더로 받는 기능(회원 글 등)이 쓴다.
     *
     * @throws ExposureWarningException
     *             찾았는데 아직 확인하지 않은 요청일 때
     * @throws ConflictException
     *             가린 글이 아닐 때
     */
    AuthorEdit checkAuthorEdit(Owner owner, Map<String, String> fields);

    /**
     * 작성자가 가린 글을 고쳐 저장했다고 적는다(저장 트랜잭션 안에서, 경고 없이). 바로 다시 검사해 결과를 남기고 상태를 {@code AUTHOR_EDITED}로 둔다. 글은 가린 채로 두고 관리자가
     * 확인한 뒤 숨김을 해제한다. 고치기 전 원문은 남기지 않는다. 경고를 자기 방식으로 하는 모듈(댓글)이 쓴다.
     *
     * @throws ConflictException
     *             가린 글이 아닐 때
     */
    AuthorEdit recordAuthorEdit(Owner owner, Map<String, String> fields);

    /**
     * {@link #recordAuthorEdit(Owner, Map)}와 같고, 가리기 전 대상의 상태({@link ExposureSource#hide}가 돌려준 값)를 새 값으로 바꾼다. 고친 뒤 되돌릴
     * 상태가 달라지는 모듈(고치면 버전이 바뀌는 댓글)이 쓴다.
     *
     * @param hiddenState
     *            숨김을 해제할 때 {@link ExposureSource#unhide}에 돌려줄 값
     */
    AuthorEdit recordAuthorEdit(Owner owner, Map<String, String> fields, @Nullable String hiddenState);

    /**
     * 그 글을 지웠다고 알린다(지운 트랜잭션 안에서): 그 글의 점검 행을 지운다. 작성자가 고친 가린 글의 알림 건수가 그 자리에서 맞는다. 부르지 않는 삭제 경로도 밤마다의 점검이 맞춘다.
     *
     * @param owner
     *            지운 글
     */
    void targetDeleted(Owner owner);

    /**
     * 숨긴 글이 노출 점검이 아닌 다른 화면(모듈의 관리 화면)에서 다시 보이게 됐다고 알린다(바꾼 트랜잭션 안에서). 밤을 기다리지 않고 그 트랜잭션이 커밋하기 직전에 다시 본다: 찾은 것이 없으면 행을
     * 지우고, 남았으면 처리 전으로 돌린다. 숨긴 행이 없으면 아무것도 하지 않는다.
     *
     * @param owner
     *            다시 보이게 된 글
     */
    void targetShown(Owner owner);

    /**
     * 작성자에게 보일, 글을 가린 이유. 찾은 값은 없다.
     *
     * @param found
     *            가릴 때 찾은 것(자리·종류·등급별 건수)
     * @param hiddenAt
     *            가린 때. 모르면 {@code null}
     * @param authorEditedAt
     *            작성자가 고친 때(관리자의 확인을 기다린다). 고치지 않았으면 {@code null}
     * @param hiddenState
     *            가리기 전 대상의 상태({@link ExposureSource#hide}가 돌려준 값). 모듈이 고칠 때 되돌릴 상태를 정하는 데 쓴다. 작성자에게 보이지 않는다
     */
    record HiddenNotice(List<ExposureFinding> found, @Nullable Instant hiddenAt,
            @Nullable Instant authorEditedAt, @Nullable String hiddenState) {

        /** 목록을 바뀌지 않게 복사한다. */
        public HiddenNotice {
            found = List.copyOf(found);
        }
    }

    /**
     * 작성자의 고침을 적은 결과.
     *
     * @param recheck
     *            다시 검사해 찾은 것. 비었으면 찾은 것이 없다
     */
    record AuthorEdit(List<ExposureFinding> recheck) {

        /** 목록을 바뀌지 않게 복사한다. */
        public AuthorEdit {
            recheck = List.copyOf(recheck);
        }
    }
}
