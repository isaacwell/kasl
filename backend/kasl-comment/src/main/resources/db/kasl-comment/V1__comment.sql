-- 댓글 선택 모듈 (kasl-comment). 기본 권한으로 app이 쓰므로 GRANT 없음.
-- 글은 기능(사이트·선택 모듈)의 테이블에 있어 외래 키를 걸지 않는다: owner_type·owner_id는 코어의 Owner 표기(조회수·태그와 같다).

-- 글 하나의 댓글 묶음. public_count: 공개 댓글 수(목록의 "댓글 n", 자리만 남은 행은 세지 않는다). 쓰기 트랜잭션에서 고치고 매일 다시 센다.
-- closed_at·closed_by: 관리자가 닫음(새 댓글·답글을 받지 않는다. 수정·삭제는 된다).
-- closed_mode: 닫은 방식. NEW_ONLY(새 댓글만 막음, 목록은 보인다) / HIDE_ALL(기존 댓글도 공개 목록에서 숨김).
--   숨김은 삭제가 아니다: 댓글 행·상태·보관 기간·신고는 그대로이고, 다시 열면 그대로 다시 보인다. 쓴 회원은 "내 댓글"에서 계속 본다.
-- closed_reason: 닫은 이유(관리자가 적는다, 필수). 감사 기록에도 남는다
-- 글을 영구 삭제하면 묶음을 지우고 댓글은 함께 지워진다(코어 ContentPurgedEvent).
-- owner_purged_at: 글이 영구 삭제됐는데 잠가 둔 댓글이 있어 남긴 묶음. 댓글이 모두 빠지면 매일 정리가 묶음을 지운다
-- owner_path: 댓글이 달린 원글의 공개 주소(댓글을 쓸 때 적는다). 원글이 영구 삭제되면 원글의 본문·제목·첨부·작성자 연결은
--   함께 사라지고, 잠가 둔 댓글(처리 중인 신고나 근거가 "기타"인 보류) 쪽에는 원글의 종류(owner_type, 게시판)와 id, 이 주소,
--   지운 시각(owner_purged_at)만 남는다. 댓글의 보류는 원글을 붙잡지 않는다. 영장·법원 명령이나 법령상 보존 의무의 보류는 걸 때
--   댓글과 원글의 이 흔적을 보존 스키마(kasl_retained)에 사본으로 따로 뜬다
-- author_notice: 글쓴이(CommentTarget.noticeTo)가 이 글의 새 댓글 알림을 받는지. 글쓴이가 글 화면이나 메일의 링크로 끈다
CREATE TABLE kasl.comment_thread (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    public_count integer NOT NULL DEFAULT 0,
    closed_at timestamptz,
    closed_by bigint,
    closed_mode text,
    closed_reason text,
    created_at timestamptz NOT NULL,
    owner_purged_at timestamptz,
    owner_path text,
    author_notice boolean NOT NULL DEFAULT true,
    CONSTRAINT comment_thread_owner_ux UNIQUE (owner_type, owner_id),
    CONSTRAINT comment_thread_count_ck CHECK (public_count >= 0),
    CONSTRAINT comment_thread_owner_path_ck CHECK (char_length(owner_path) BETWEEN 1 AND 2000),
    CONSTRAINT comment_thread_closed_mode_ck CHECK (closed_mode IN ('NEW_ONLY', 'HIDE_ALL')),
    CONSTRAINT comment_thread_closed_ck CHECK ((closed_at IS NULL) = (closed_mode IS NULL)
        AND (closed_at IS NULL) = (closed_reason IS NULL)),
    CONSTRAINT comment_thread_closed_reason_ck CHECK (char_length(closed_reason) BETWEEN 1 AND 500)
);

-- 댓글. 답글은 한 단계: parent_depth(생성 열)와 (id, depth) 유일로 "원 댓글만 답글을 받는다"를 DB가 지킨다.
-- author_kind: GUEST(비회원: nickname·password_hash가 있다) / MEMBER(회원: comment_member_author가 잇는다. 탈퇴하면 연결만 사라진다)
--   / ADMIN(관리자 답글: 표시 이름은 사이트 설정, 누가 썼는지는 감사 기록에만)
-- password_hash: 비밀번호의 Argon2id 해시(표준 형식)를 암호화한 값(Sealer, 마스터 키의 용도 kasl.comment.password)
-- password_failed_count·password_locked_until: 댓글 하나의 비밀번호 추측 제한(5번 틀리면 30분)
-- guest_email: 비회원이 남긴 이메일(선택)의 암호문(Sealer, 마스터 키의 용도 kasl.comment.seal). 쓸 때 인증 코드로 확인한 주소만 저장한다.
--   정보통신망법 제44조의2의 조치 통지, 관리자가 숨기거나 지운 사실의 안내, 유출 통지, 본인 삭제 확인 링크, 등록 안내 메일에 쓰고, 따로
--   동의하면 답글 알림에도 쓴다. 보관은 댓글과 같고, 본인이 메일의 링크로 먼저 지울 수 있다
-- reply_notice: 이 댓글의 작성자가 답글 알림을 받는지. 회원의 원 댓글은 쓸 때 참, 비회원은 쓸 때 동의하면 참. 지우면 거짓
-- hide_notified: 관리자가 숨긴 사실을 작성자에게 이메일로 알렸고 아직 숨겨져 있는지. 참일 때만 숨김을 풀 때도 알린다: 알린 적이 없는데 알리면
--   숨겨졌던 사실이 드러난다. 숨김을 풀면 거짓으로 돌린다
-- noticed: 이 댓글이 공개되어 알림 묶음에 한 번 더해졌는지(고친 뒤 다시 승인되어도 두 번 알리지 않는다)
-- ip_hash: 작성자 방문자 단위의 HMAC(마스터 키의 용도 kasl.comment.ip-hash). 작성 뒤 kasl.comment.ip-hash-retention(기본 7일, 1~30일)에 비운다
-- status: PENDING(승인 대기) / PUBLISHED(공개) / HIDDEN(관리자 숨김) / DELETED(지움: 그 자리에서 내용·닉네임·해시·이메일을 비운다)
-- report_blocked: 신고 조치로 막음(임시조치·불법촬영물 즉시 차단). report_removed: 신고로 지움(DELETED와 함께)
-- author_hidden: 보호자 동의 필요 회원의 글. detached: 탈퇴하며 삭제를 고른 회원의 글(야간에 내용 파기)
-- flag_reasons: 승인 대기로 보낸 까닭(review, banned-word, links, too-fast, personal-data, blocked-visitor). 관리자 큐에만 보인다
-- flag_word: 금지어에 걸렸으면 그 낱말(관리자 큐에 보인다)
-- delete_held_at: 내용을 남긴 채 지운 것으로 표시한 시각. 처리 중인 신고가 있는 댓글을 작성자 쪽에서 지웠거나(본인 삭제, 삭제 확인
--   링크, 탈퇴하며 "내 글 삭제", 탈퇴한 회원 글의 삭제 요구), 처리 중인 신고나 근거가 "기타"인 보류가 걸린 댓글이 달린 글이 영구
--   삭제된 경우다. 상태는 DELETED라 공개·작성자 화면에서는 지운 댓글과 같지만, 내용(본문·닉네임·통지용 이메일·IP 해시)은 그 신고나
--   보류가 끝날 때까지 남는다(본문과 작성자는 관리자 신고 상세에서만 보인다). 비밀번호 해시는 이때 비운다. 끝나면 내용을 비우고 이 값도
--   비운다
-- delete_held_by_author: 작성자가 지워 잠가 둔 댓글이면 참. 글이 영구 삭제돼 잠가 둔 댓글은 거짓이다. 본인이 지운 댓글은
--   보류가 붙잡지 않는다: 처리 중인 신고가 끝나면 보류와 상관없이 내용을 비운다(근거가 "기타"인 보류는 본인의 삭제를 막지 않고,
--   영장·법원 명령이나 법령상 보존 의무의 보류는 걸 때 뜬 사본이 따로 남는다). 내용을 비울 때 거짓으로 돌린다
CREATE TABLE kasl.comment (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    thread_id bigint NOT NULL REFERENCES kasl.comment_thread (id) ON DELETE CASCADE,
    parent_id bigint,
    depth integer NOT NULL,
    parent_depth integer GENERATED ALWAYS AS (CASE WHEN parent_id IS NULL THEN NULL ELSE 0 END) STORED,
    author_kind text NOT NULL,
    nickname text,
    password_hash text,
    password_failed_count integer NOT NULL DEFAULT 0,
    password_locked_until timestamptz,
    guest_email text,
    ip_hash text,
    body text,
    status text NOT NULL,
    report_blocked boolean NOT NULL DEFAULT false,
    report_removed boolean NOT NULL DEFAULT false,
    author_hidden boolean NOT NULL DEFAULT false,
    detached boolean NOT NULL DEFAULT false,
    flag_reasons text[],
    flag_word text,
    created_at timestamptz NOT NULL,
    edited_at timestamptz,
    status_changed_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    -- 본문을 고친 횟수. 고치는 화면에 주는 버전이다: version은 승인·숨김·임시조치에도 올라, 공개 화면에 주면 관리자의 처리 이력이 드러난다
    body_version bigint NOT NULL DEFAULT 0,
    delete_held_at timestamptz,
    delete_held_by_author boolean NOT NULL DEFAULT false,
    reply_notice boolean NOT NULL DEFAULT false,
    hide_notified boolean NOT NULL DEFAULT false,
    noticed boolean NOT NULL DEFAULT false,
    CONSTRAINT comment_depth_ux UNIQUE (id, depth),
    CONSTRAINT comment_parent_fk FOREIGN KEY (parent_id, parent_depth) REFERENCES kasl.comment (id, depth)
        ON DELETE CASCADE,
    CONSTRAINT comment_depth_ck CHECK (depth IN (0, 1) AND ((parent_id IS NULL) = (depth = 0))),
    CONSTRAINT comment_author_kind_ck CHECK (author_kind IN ('GUEST', 'MEMBER', 'ADMIN')),
    CONSTRAINT comment_status_ck CHECK (status IN ('PENDING', 'PUBLISHED', 'HIDDEN', 'DELETED')),
    CONSTRAINT comment_guest_ck CHECK (status = 'DELETED'
        OR ((author_kind = 'GUEST') = (nickname IS NOT NULL AND password_hash IS NOT NULL))),
    CONSTRAINT comment_not_guest_ck CHECK (author_kind = 'GUEST'
        OR (nickname IS NULL AND password_hash IS NULL AND guest_email IS NULL)),
    CONSTRAINT comment_body_ck CHECK (status = 'DELETED' OR (body IS NOT NULL AND char_length(body) BETWEEN 1 AND 3000)),
    CONSTRAINT comment_deleted_ck CHECK (status <> 'DELETED' OR delete_held_at IS NOT NULL
        OR (body IS NULL AND nickname IS NULL AND password_hash IS NULL AND guest_email IS NULL AND ip_hash IS NULL)),
    CONSTRAINT comment_delete_held_ck CHECK (delete_held_at IS NULL OR (status = 'DELETED' AND password_hash IS NULL)),
    CONSTRAINT comment_nickname_ck CHECK (nickname IS NULL OR char_length(nickname) BETWEEN 1 AND 20),
    CONSTRAINT comment_flag_word_ck CHECK (flag_word IS NULL OR char_length(flag_word) <= 50),
    CONSTRAINT comment_reply_notice_ck CHECK (NOT reply_notice
        OR (depth = 0 AND status <> 'DELETED' AND author_kind <> 'ADMIN'
            AND (author_kind <> 'GUEST' OR guest_email IS NOT NULL)))
);

-- 글 하나의 원 댓글 목록(오래된 순), 댓글을 쓰고 지울 때마다 묶음의 공개 댓글 수를 다시 세는 조회, 글을 영구 삭제할 때의 외래 키 확인.
-- 답글도 넣는다(WHERE depth = 0을 붙이지 않는다): 뒤의 둘은 답글까지 읽으므로 원 댓글만 든 인덱스로는 댓글 전체를 읽는다.
CREATE INDEX comment_thread_ix ON kasl.comment (thread_id, depth, id);
CREATE INDEX comment_replies_ix ON kasl.comment (parent_id, id) WHERE parent_id IS NOT NULL;
CREATE INDEX comment_pending_ix ON kasl.comment (created_at, id) WHERE status = 'PENDING';
CREATE INDEX comment_ip_hash_ix ON kasl.comment (ip_hash, created_at) WHERE ip_hash IS NOT NULL;
CREATE INDEX comment_deleted_ix ON kasl.comment (status_changed_at) WHERE status = 'DELETED';
CREATE INDEX comment_created_ix ON kasl.comment (created_at DESC, id DESC);

-- 관리자가 바꾼 받는 사람·검토 방식. 없으면 코드의 기본값(CommentTarget.defaults). scope: 기능 전체는 '*', 게시판은 게시판 id.
CREATE TABLE kasl.comment_target_setting (
    owner_type text NOT NULL,
    scope text NOT NULL,
    audience text NOT NULL,
    member_review text NOT NULL,
    guest_review text NOT NULL,
    updated_by bigint,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (owner_type, scope),
    CONSTRAINT comment_target_setting_audience_ck CHECK (audience IN ('OFF', 'MEMBERS', 'GUESTS', 'BOTH')),
    CONSTRAINT comment_target_setting_review_ck CHECK (member_review IN ('IMMEDIATE', 'APPROVAL')
        AND guest_review IN ('IMMEDIATE', 'APPROVAL'))
);

-- 금지어. 사이트 하나에 한 목록(500개). word는 정규화(NFKC, 소문자, 보이지 않는 글자·공백·구두점 제거)한 값이다.
-- 걸린 글은 거부하지 않고 승인 대기로 보낸다.
CREATE TABLE kasl.comment_banned_word (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    word text NOT NULL,
    created_by bigint,
    created_at timestamptz NOT NULL,
    CONSTRAINT comment_banned_word_ux UNIQUE (word),
    CONSTRAINT comment_banned_word_ck CHECK (char_length(word) BETWEEN 1 AND 50)
);

-- "이 방문자 댓글 막기": 작성자 IP 해시와 기한(1~30일). 막힌 방문자의 비회원 댓글은 승인 대기로 쌓인다.
-- 기한이 지나면 매시 정리 작업이 지운다. IP 원문은 두지 않는다.
CREATE TABLE kasl.comment_block (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ip_hash text NOT NULL,
    until timestamptz NOT NULL,
    reason text,
    created_by bigint,
    created_at timestamptz NOT NULL,
    CONSTRAINT comment_block_reason_ck CHECK (reason IS NULL OR char_length(reason) <= 200)
);

CREATE INDEX comment_block_ip_hash_ix ON kasl.comment_block (ip_hash, until);

-- 비회원 댓글의 본인 삭제 확인 링크. 통지용 이메일을 남긴 댓글만: 그 주소로 링크를 보내고, 링크를 열면 지운다.
-- 원문은 메일에만 있고 여기에는 SHA-256만 둔다. 기한 24시간, 댓글을 지우면 함께 지워진다.
CREATE TABLE kasl.comment_delete_token (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    comment_id bigint NOT NULL REFERENCES kasl.comment (id) ON DELETE CASCADE,
    token_hash text NOT NULL,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT comment_delete_token_hash_ux UNIQUE (token_hash)
);

CREATE INDEX comment_delete_token_comment_ix ON kasl.comment_delete_token (comment_id);
CREATE INDEX comment_delete_token_expires_ix ON kasl.comment_delete_token (expires_at);

-- 비회원이 댓글에 남길 이메일의 인증 코드. 브라우저 세션마다 한 행이다(새 코드를 받으면 앞 코드는 쓸 수 없다).
-- 주소는 두지 않는다: address_key는 주소의 키 있는 해시(CommentKeys.addressKey)이고, 댓글을 등록할 때 보낸 주소와 비교한다.
-- binding_hash는 세션에만 있는 무작위 값의 SHA-256, code_hash는 서버 키에서 파생한 키의 HMAC(행 id와 코드)이다.
-- 코드는 10분, 틀린 입력 5번, 연장 10번·만든 때부터 100분까지(CommentEmailCodes). 맞히면 verified_until(맞힌 때부터 30분)을
-- 적고 그때까지 같은 세션이 같은 주소로 쓰는 댓글에 코드를 다시 묻지 않는다. 기한이 지난 행은 매시 정리가 지운다.
CREATE TABLE kasl.comment_email_code (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    binding_hash text NOT NULL,
    address_key text NOT NULL,
    code_hash text NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    extensions integer NOT NULL DEFAULT 0,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    verified_until timestamptz,
    CONSTRAINT comment_email_code_binding_ux UNIQUE (binding_hash),
    CONSTRAINT comment_email_code_attempts_ck CHECK (attempts BETWEEN 0 AND 5),
    CONSTRAINT comment_email_code_extensions_ck CHECK (extensions BETWEEN 0 AND 10)
);

CREATE INDEX comment_email_code_expires_ix ON kasl.comment_email_code (expires_at);

-- 유출 통지의 비회원 댓글 메일 경로. 통지 하나(kasl.privacy_incident_notice)에서 메일을 받은 비회원
-- 댓글. 댓글이 지워지면 그 행만 사라지고 통지의 건수는 남는다.
CREATE TABLE kasl.comment_incident_recipient (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    notice_id bigint NOT NULL REFERENCES kasl.privacy_incident_notice (id) ON DELETE CASCADE,
    comment_id bigint NOT NULL REFERENCES kasl.comment (id) ON DELETE CASCADE,
    CONSTRAINT comment_incident_recipient_ux UNIQUE (notice_id, comment_id)
);

CREATE INDEX comment_incident_recipient_comment_ix ON kasl.comment_incident_recipient (comment_id);

-- 댓글 알림의 묶음. REPLY: 원 댓글(parent_id)에 남의 답글이 공개됨 → 그 댓글의 작성자(회원, 또는 알림에 동의한 비회원)에게.
-- POST: 글(thread_id)에 남의 원 댓글이 공개됨 → 글쓴이 회원(CommentTarget.noticeTo)에게.
-- 첫 건 뒤 한 시간이 지나면 한 통으로 보낸다. 받는 사람은 보낼 때 찾고 여기에 회원 번호·이메일을 두지 않는다.
-- 몇 건인지는 comment_notice_item에서 보낼 때 센다. sent_at: 보낸(또는 건너뛴) 시각. recipient_key: 보낸 묶음에만, 받는 사람의 키 있는 해시(하루 상한을 센다). 보낸 행은 이틀 뒤 지운다.
CREATE TABLE kasl.comment_notice (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind text NOT NULL,
    thread_id bigint NOT NULL REFERENCES kasl.comment_thread (id) ON DELETE CASCADE,
    parent_id bigint REFERENCES kasl.comment (id) ON DELETE CASCADE,
    first_at timestamptz NOT NULL,
    sent_at timestamptz,
    skipped boolean NOT NULL DEFAULT false,
    recipient_key text,
    CONSTRAINT comment_notice_kind_ck CHECK (kind IN ('REPLY', 'POST') AND (kind = 'REPLY') = (parent_id IS NOT NULL))
);

CREATE UNIQUE INDEX comment_notice_reply_ux ON kasl.comment_notice (parent_id) WHERE sent_at IS NULL AND kind = 'REPLY';
CREATE UNIQUE INDEX comment_notice_post_ux ON kasl.comment_notice (thread_id) WHERE sent_at IS NULL AND kind = 'POST';
CREATE INDEX comment_notice_due_ix ON kasl.comment_notice (first_at) WHERE sent_at IS NULL;
CREATE INDEX comment_notice_recipient_ix ON kasl.comment_notice (recipient_key, sent_at) WHERE recipient_key IS NOT NULL;
-- 묶음과 댓글을 지울 때의 외래 키 확인. 댓글마다 한 번씩 찾으므로, 보내기 전의 행만 든 위의 고유 인덱스로는 테이블 전체를 댓글 수만큼 읽는다.
CREATE INDEX comment_notice_thread_ix ON kasl.comment_notice (thread_id);
CREATE INDEX comment_notice_parent_ix ON kasl.comment_notice (parent_id) WHERE parent_id IS NOT NULL;

-- 알림 묶음에 든 댓글. 수만 더해 두면 보내기 전에 지우거나 숨긴 댓글까지 알리게 되므로 댓글을 적어 두고 보낼 때 보이는 것만 센다.
CREATE TABLE kasl.comment_notice_item (
    comment_id bigint PRIMARY KEY REFERENCES kasl.comment (id) ON DELETE CASCADE,
    notice_id bigint NOT NULL REFERENCES kasl.comment_notice (id) ON DELETE CASCADE
);

CREATE INDEX comment_notice_item_notice_ix ON kasl.comment_notice_item (notice_id);
