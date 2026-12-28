package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 파일 영역이 감사 로그에 남기는 작업 종류. 상세에는 파일 id, 종류, 크기, 탐지 이름처럼 파일을 가리키는 값만 넣고 파일 내용과 서명된 주소는 넣지 않는다.
 */
public enum FileAuditAction implements AuditActionType {

    /** 파일을 올렸다. */
    UPLOAD("file.upload", AuditCategory.CONTENT),

    /**
     * 올리려던 파일을 악성프로그램 검사기가 탐지했거나 서버의 실시간 백신이 막아 저장하지 않았다. {@code detail}에 막은 곳({@code detected_by})과, 검사기면 탐지
     * 이름({@code signature}), 서버 백신이면 원인({@code cause})이 있다.
     */
    UPLOAD_BLOCKED("file.upload.blocked", AuditCategory.SECURITY),

    /**
     * 업로드 차단의 운영 알림 메일을 묶어 보냈다. {@code detail}에 건수({@code count}), 탐지한 곳별 건수({@code scanner}, {@code host}), 받는 사람 수,
     * 보낸 시각이 있다. 건마다의 기록은 {@link #UPLOAD_BLOCKED}다.
     */
    UPLOAD_BLOCKED_ALERT("file.upload.blocked-alert", AuditCategory.SYSTEM),

    /** 삭제했거나 비공개로 바꾼 파일을 캐시나 디스크에서 오래 지우지 못하고 있다고 운영 알림 메일로 알렸다. */
    PURGE_ALERT("file.purge-alert", AuditCategory.SYSTEM),

    /** 파일을 지웠다(마지막 연결 해제, 임시 파일 정리, 관리자의 임시 파일 삭제). {@code detail}에 사유가 있다. */
    DELETE("file.delete", AuditCategory.CONTENT),

    /** 이미지 설명을 입력하거나 바꿨다. 누가 설명을 썼는지 남긴다. */
    DESCRIPTION_CHANGE("file.description.change", AuditCategory.CONTENT),

    /**
     * 본문의 동영상에 "화면 해설 필요 없음(중요한 정보가 모두 소리로 전해짐)"을 골라 저장했다. 누가 언제 그렇게 판단했는지 남긴다. {@code detail}에 글과 동영상(출처:id)이 있다. 본문을
     * 저장할 때마다 그 본문에 이 선택이 남아 있으면 기록한다.
     */
    VIDEO_DESCRIPTION_NOT_NEEDED("file.video.description-not-needed", AuditCategory.CONTENT),

    /** 야간 검사에서 탐지된 파일을 격리했다. */
    QUARANTINE("file.quarantine", AuditCategory.SECURITY),

    /** 관리자가 받은 서류를 암호화해 보관했다. {@code detail}에 둔 곳, 사유, SHA-256이 있다. */
    VAULT_SEAL("file.vault.seal", AuditCategory.SECURITY),

    /** 암호화 보관한 서류를 풀어 봤다(화면, 메일 첨부). {@code detail}에 부른 쪽이 더한 값(사유, 요청 번호, 메일 종류)이 있다. */
    VAULT_VIEW("file.vault.view", AuditCategory.SECURITY),

    /** 보관 기간이 지나 암호화 보관한 서류를 파기했다(키와 암호문). {@code detail}에 결과와 까닭이 있다. */
    VAULT_DESTROY("file.vault.destroy", AuditCategory.SECURITY),

    /**
     * 다른 글의 이미지를 이 글에 쓰려고 서버가 사본을 만들었다. {@code detail}에 원본 파일 id, SHA-256이 있다(설명 내용은 없다). 대상은 새 파일이다.
     */
    COPY("file.copy", AuditCategory.CONTENT),

    /**
     * 불법촬영물등으로 확인한 신고의 글을 지우면서 같은 이미지(SHA-256)를 다른 글에서 함께 격리했다. {@code detail}에 그 글, 신고, SHA-256, 쓰던 글이 있다.
     */
    QUARANTINE_SAME_IMAGE("file.quarantine.same-image", AuditCategory.SECURITY),

    /** 일관성 점검 결과(디스크에만 있는 파일, DB에만 있는 파일의 수). */
    CONSISTENCY_CHECK("file.consistency-check", AuditCategory.SYSTEM);

    private final String code;

    private final AuditCategory category;

    FileAuditAction(String code, AuditCategory category) {
        this.code = code;
        this.category = category;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return category;
    }
}
