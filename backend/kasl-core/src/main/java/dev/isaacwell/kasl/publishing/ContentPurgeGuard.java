package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.files.Owner;
import org.jspecify.annotations.Nullable;

/**
 * 영구 삭제 전의 확인 장치. 글의 내용이 아직 필요한 선택 모듈이 빈으로 등록한다(신고 모듈: 그 글에 처리 중인 신고가 있다. 댓글 모듈: 그 글에 달린 댓글에 처리 중인 신고가 있다). 코어는 이 모듈들을
 * 모른다.
 *
 * <p>
 * 코어는 글을 영구 삭제하기 직전에({@link ContentPurges#hold}: 휴지통 비우기, 보관 기간 만료, 복원 뒤 다시 적용, 휴지통 없이 지우는 기능) 등록된 장치 모두에 묻는다. 하나라도 참이면
 * 지우지 않고 내용을 남겨 둔다. 남길 까닭이 사라지면 장치가 {@link ContentPurges#release}로 알리고, 코어는 모든 장치에 다시 물어 아무도 막지 않을 때 영구 삭제를 마무리한다. 알림을
 * 놓쳐도 매시 작업이 다시 묻는다.
 *
 * <p>
 * 장치는 영구 삭제를 부른 까닭({@link ContentPurgeCause})을 함께 받는다. <b>본인의 삭제</b>({@link ContentPurgeCause#AUTHOR})는 법적 근거가 있는 까닭으로만
 * 막는다: 자동 삭제 보류는 본인의 삭제를 막지 않는다(근거가 "기타"이면 법적 근거가 없고, 영장·법원 명령이나 법령상 보존 의무이면 걸 때 사본을 떠 두었다). 처리 중인 신고처럼 까닭과 상관없이 남겨야 하는
 * 장치는 까닭을 보지 않는다.
 */
public interface ContentPurgeGuard {

    /**
     * 이 글의 영구 삭제를 미뤄야 하는지. 영구 삭제를 요청한 트랜잭션, 그리고 마무리할 수 있는지 다시 보는 트랜잭션 안에서 불린다. 여러 번 불려도 결과가 같아야 한다(요청을 받은 사실을 적는 일은 처음
     * 한 번만).
     *
     * <p>
     * 자기 모듈의 행을 잠근다면 여기서 잠근다: 코어는 글의 행을 건드리기 전에 묻는다.
     *
     * @param owner
     *            영구 삭제하려는 글
     * @param cause
     *            영구 삭제를 부른 까닭. 다시 물을 때는 처음 요청의 까닭이다(본인의 삭제가 한 번이라도 있었으면 {@link ContentPurgeCause#AUTHOR})
     * @return 내용을 남겨야 하면 참
     */
    boolean holdsPurge(Owner owner, ContentPurgeCause cause);

    /**
     * {@link #holdsPurge}나, 자동 삭제이면 {@link #pausesAutoPurge}가 참일지 미리 본다. 아무것도 적거나 잠그지 않는다. 관리 화면이 지울 수 없는 글을 고르기 전에 알리는
     * 데 쓴다.
     *
     * @param owner
     *            영구 삭제하려는 글
     * @param cause
     *            영구 삭제를 부르려는 까닭
     */
    boolean wouldHoldPurge(Owner owner, ContentPurgeCause cause);

    /**
     * 기간이 지나 저절로 하는 영구 삭제({@link ContentPurgeCause#SYSTEM})를 지금 모두 쉬어야 하는지: 백업에서 복원한 뒤, 사라진 보류를 최고관리자가 다시 등록할 때까지다. 참이면
     * 새로 지우려는 글은 남겨 두고, 이미 남겨 둔 글의 마무리도 미룬다. 본인·관리자의 삭제와 다시 적용은 쉬지 않는다. 지우려는 쪽만 묻는다: 처음 물은 날부터 쉬는 날을 센다. 기본은 쉬지 않는다.
     */
    default boolean pausesAutoPurge() {
        return false;
    }

    /**
     * 관리자가 이 글을 직접 영구 삭제하려 할 때의 답. 관리 화면이 버튼을 누르기 전에 보고, 영구 삭제 요청은 {@link #confirmAdminPurge}로 다시 확인한다. 기본은 막지 않는다.
     *
     * @param owner
     *            영구 삭제하려는 글
     */
    default AdminPurgeCheck adminPurgeCheck(Owner owner) {
        return AdminPurgeCheck.FREE;
    }

    /**
     * 관리자의 영구 삭제 요청을 확인한다. 막아야 하면 예외를 던지고(409), 까닭이 필요한데 없으면 입력 오류(400)를 던지며, 까닭을 받았으면 감사 로그에 남긴다. 기본은 아무것도 하지 않는다. 이
     * 확인을 지난 요청만 {@link #holdsPurge}에 {@link ContentPurgeCause#ADMIN}으로 온다.
     *
     * @param owner
     *            영구 삭제하려는 글
     * @param reason
     *            관리자가 적은 까닭. 없으면 {@code null}
     */
    default void confirmAdminPurge(Owner owner, @Nullable String reason) {
        // 기본은 막지 않는다
    }
}
