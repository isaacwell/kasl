package dev.isaacwell.kasl.trash;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 휴지통에 든 글 하나. 휴지통 화면의 한 줄이다.
 *
 * @param type
 *            콘텐츠 종류
 * @param typeLabel
 *            종류의 이름(화면에 보일 글)
 * @param id
 *            글의 id
 * @param title
 *            제목
 * @param deletedAt
 *            휴지통으로 옮긴 시각
 * @param deletedBy
 *            옮긴 관리자의 id
 * @param deletedByName
 *            옮긴 관리자의 이름(지금의 이름). 예약 작업이나 다시 적용이 옮겼으면 {@code null}
 * @param purgeAt
 *            이 시각이 지나면 자동으로 영구 삭제된다
 * @param purgeHeldAt
 *            영구 삭제를 요청했지만 신고 처리가 끝나지 않아 내용을 남겨 두기 시작한 시각. 이런 글은 복구할 수 없고 신고 처리가 끝나면 영구 삭제된다. 아니면 {@code null}
 * @param purgeCheck
 *            관리자가 지금 영구 삭제할 수 있는지: 자동 삭제 보류가 막는지, 까닭을 받아야 하는지. 화면이 버튼을 누르기 전에 본다
 * @param locale
 *            글의 언어(BCP 47). 글마다 언어를 갖지 않는 종류는 {@code null}. 화면은 사이트 언어가 둘 이상일 때만 보인다
 * @param publishable
 *            공개 상태(공개·비공개)가 있는 종류인지. 있으면 복구한 글은 비공개다. 없으면(팝업존, 정렬 목록형) 복구한 글이 바로 다시 보인다
 */
@ModuleApi
public record TrashedItem(String type, String typeLabel, long id, String title, Instant deletedAt,
        @Nullable Long deletedBy, @Nullable String deletedByName, Instant purgeAt, @Nullable Instant purgeHeldAt,
        AdminPurgeCheck purgeCheck, @Nullable String locale, boolean publishable) {

    /**
     * 영구 삭제의 답을 바꾼 사본.
     */
    public TrashedItem withPurgeCheck(AdminPurgeCheck check) {
        return new TrashedItem(type, typeLabel, id, title, deletedAt, deletedBy, deletedByName, purgeAt, purgeHeldAt,
                check, locale, publishable);
    }
}
