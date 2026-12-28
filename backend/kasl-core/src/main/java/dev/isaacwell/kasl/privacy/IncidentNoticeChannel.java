package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;

/**
 * 유출 통지를 보내는 채널 하나. 코어의 폼 제출자 메일({@code form-mail}), 회원 모듈의 회원 메일({@code member-mail}), 댓글 모듈의 비회원 댓글
 * 메일({@code comment-mail})이 빈으로 등록한다. 화면은 등록된 채널만 보인다.
 *
 * <p>
 * 채널은 자기 주소({@code /api/admin/privacy-incidents/{id}/<채널>-notices}와 {@code …/preview})에서 대상을 고르고 미리 보기·보내기를 하며, 보낼 때 같은
 * 트랜잭션에서 {@link PrivacyIncidents#recordChannelNotice}로 통지를 사고에 적는다. 요청에는 화면이 읽은 사고의 버전을 담아 두 번 눌러도 한 번만 나가게 한다. 받은 사람은
 * 채널의 표에 id로만 남기고 주소는 복사하지 않는다.
 */
@ModuleApi
public interface IncidentNoticeChannel {

    /** 채널의 이름(소문자와 붙임표, 예: {@code member-mail}). 통지 기록의 {@code channel}에 남는다. */
    String key();

    /** 채널 이름의 메시지 키. */
    String labelKey();

    /** 이 채널이 닿는 무리. 사고의 "유출된 무리"와 비교해 화면이 권한다. */
    PrivacyIncident.Group group();

    /** 미리 보기·보내기 주소의 끝 부분(예: {@code member-notices}). */
    String path();

    /**
     * 유출 가능성을 이 채널의 이메일로 받았지만 결과는 받지 못한 사람 가운데, 지금도 이메일로 알릴 수 있는 사람 수. 탈퇴·파기·삭제로 연락처가 없어진 사람은 더 알릴 수 없으므로 넣지 않는다. 수만
     * 돌려주고 누구인지는 내지 않는다.
     *
     * @param possibilityNotices
     *            이 채널로 보낸 유출 가능성 통지의 id(하나 이상)
     * @param resultNotices
     *            이 채널로 보낸 유출 통지와 유출되지 않음 통지의 id(없을 수 있다)
     */
    int awaitingResult(List<Long> possibilityNotices, List<Long> resultNotices);

    /**
     * 그 통지의 이메일을 받기로 한 사람의 기록과 지금 이메일. 전송하지 못한 사람을 찾을 때 쓴다. 탈퇴·파기·삭제로 이메일이 없어진 기록은 넣지 않는다.
     *
     * @param noticeId
     *            이 채널로 보낸 통지의 id
     */
    List<NoticeRecipient> recipients(long noticeId);

    /**
     * 통지를 받기로 한 기록 하나. 한 사람의 기록이 여럿이면 이메일이 같다.
     *
     * @param type
     *            정보주체의 종류({@link DataSubjectKind#type()})
     * @param id
     *            그 종류의 기록 id
     * @param email
     *            지금 이메일
     */
    record NoticeRecipient(String type, long id, String email) {

        /** 기록에 이메일이 남지 않게 한다. */
        @Override
        public String toString() {
            return "NoticeRecipient[" + type + ":" + id + "]";
        }
    }
}
