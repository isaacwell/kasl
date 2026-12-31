# 회원에게 알림 메일 보내기

사이트가 만든 기능이 회원에게 알림 메일을 보내는 방법입니다. 예제는 "질문과 답변" 기능에서 답변이 등록되면 질문한 회원에게 알리는 코드입니다. 같은 방식을 사용하는 KASL의 기능은 댓글 알림입니다(내 댓글의 답글, 내 글의 새 댓글). 메일의 공통 규칙은 [README.md](README.md) "기능 코드의 공통 규칙"의 "메일"에 있습니다.

| 할 일 | 사용하는 것 |
| --- | --- |
| 회원의 메일 주소와 언어 | `MemberLookup.contact(회원 번호)`(`dev.isaacwell.kasl.member`) |
| 회원의 가입 시각 | `MemberLookup.joinedAt(회원 번호)` |
| 메일이나 화면에 표시될 회원의 닉네임 | `MemberLookup.nicknames(회원 번호 목록)`. 여러 회원을 한 번에 조회합니다 |
| 메일 만들기 | `MailTemplate`과 `MailComposer`(`dev.isaacwell.kasl.mail`) |
| 메일 보내기 | `MailOutbox.enqueue(종류, 메시지)`. 회원 모두에게 보내는 안내처럼 받는 사람이 여럿이면 묶음([README.md](README.md) "여러 사람에게 보내는 메일") |

`contact`와 `joinedAt`은 **지금 사용할 수 있는 계정(활성)만** 답합니다. 정지된 회원, 가입 승인을 기다리는 회원, 보호자 동의가 필요한 회원, 탈퇴한 회원이면 빈 값이고, 그때는 메일을 보내지 않습니다. `kasl.member` 테이블을 SQL로 직접 읽지 않습니다. `id` 말고 다른 열은 예고 없이 변경됩니다.

**닉네임을 기능의 테이블에 저장하지 않습니다.** 회원 번호만 저장하고, 화면이나 메일을 만들 때마다 `nicknames`로 지금 닉네임을 조회합니다. 저장해 두면 회원이 닉네임을 변경한 뒤에도 옛 닉네임(실명일 수 있습니다)이 옛 글에 계속 보이고, 회원이 정정을 요구해도 그 글에는 반영되지 않습니다. `nicknames`는 이미 작성된 글의 글쓴이를 표시하는 용도라 정지된 회원 등의 닉네임도 답하고, 탈퇴한 회원만 결과에서 제외됩니다. 결과에 없는 회원은 "탈퇴한 회원"으로 표시됩니다.

신고와 기관 요청의 처리 결과는 신고 모듈이 알리므로 이 방법으로 다시 보내지 않습니다.

## 예제

```java
/** 질문한 회원에게 답변이 등록됐다고 알린다. */
@Service
public class QuestionNotices {

    private static final String KEY = "site.question.mail.answered.";

    private final MemberLookup members;

    private final QuestionNoticeSettings settings;

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final KaslLocales locales;

    private final String baseUrl;

    QuestionNotices(MemberLookup members, QuestionNoticeSettings settings, MailComposer composer,
            MailOutbox outbox, KaslLocales locales,
            @Value("${kasl.site.base-url:http://localhost:8080}") String baseUrl) {
        this.members = members;
        this.settings = settings;
        this.composer = composer;
        this.outbox = outbox;
        this.locales = locales;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** 답변을 저장하는 트랜잭션 안에서 부른다. 밖에서 부르면 예외가 난다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void answered(long questionId, long askerId, String title) {
        if (!settings.wanted(askerId)) {
            return;
        }
        members.contact(askerId)
                .ifPresent(contact -> outbox.enqueue("question.answered", compose(contact, questionId, title)));
    }

    private MailMessage compose(MemberContact contact, long questionId, String title) {
        Locale locale = contact.locale();
        String site = baseUrl + locales.pathPrefix(locale);
        MailTemplate template = MailTemplate.builder(KEY + "subject")
                .paragraph(KEY + "body", composer.siteLabel(locale), title)
                .link(KEY + "action", site + "/questions/" + questionId)
                .paragraph(KEY + "off-help")
                .link(KEY + "off", site + MemberFeature.ME_PAGE + "?tab=records")
                .build();
        return composer.compose(contact.email(), locale, template);
    }
}
```

```properties
# messages/site/question.properties
site.question.mail.answered.subject=질문에 답변이 등록되었습니다
site.question.mail.answered.body={0}에 남기신 "{1}" 질문에 답변이 등록되었습니다.
site.question.mail.answered.action=답변 보기
site.question.mail.answered.off-help=답변 알림을 그만 받으시려면 아래 화면에서 로그인한 뒤 "답변 알림"에서 해제하세요.
site.question.mail.answered.off=답변 알림 설정
kasl.audit.value.mail.kind.question.answered=질문한 회원에게 답변 알림
```

- **주소는 보낼 때마다 조회하고 사이트의 테이블에 저장하지 않습니다.** 사이트의 테이블에는 회원 번호(`kasl.member (id)` 외래 키)만 둡니다. 저장해 두면 회원이 주소를 변경한 뒤에도 옛 주소로 메일이 가고, 탈퇴한 뒤에도 주소가 남습니다. 모아서 나중에 보내는 알림도 묶음에는 회원 번호만 두고 보내는 시점에 조회합니다.
- **`enqueue`는 업무 데이터를 저장하는 트랜잭션 안에서 호출합니다.** 저장이 취소되면 메일도 나가지 않습니다. 예제의 `Propagation.MANDATORY`는 트랜잭션 밖에서 호출하는 실수를 예외로 드러냅니다.
- **로그인하지 않고 사용할 수 있는 토큰을 본문에 포함하지 않습니다.** `enqueue`로 등록한 본문은 보낼 때까지 DB에 남습니다. 예제의 링크는 토큰이 없는 화면 주소입니다.
- **다른 사람이 작성한 글의 본문을 메일에 싣지 않습니다.** 댓글 알림도 글의 제목과 건수, 링크만 보냅니다. 보낸 뒤에 글을 숨기거나 삭제해도 메일의 내용은 거둘 수 없습니다.
- **로그와 감사 기록에는 주소 대신 회원 참조를 기록합니다**: `AuditEntry.builder(…).subjectRef(MemberFeature.subjectRef(회원 번호))`. `MemberContact`의 `toString()`은 주소를 가리지만 `email()`을 직접 로그에 기록하면 그대로 남습니다. API의 응답에도 `MemberContact`를 싣지 않습니다.
- `kasl.audit.value.mail.kind.<종류>`는 전송에 실패한 메일이 감사 로그에 남을 때 관리자에게 표시하는 종류의 이름입니다.
- 자기 글에 자기가 작성한 답변처럼 본인이 한 일은 알리지 않습니다. 짧은 시간에 여러 건이 생기는 알림이면 댓글 알림처럼 묶어 보냅니다(댓글 알림은 첫 건 뒤 1시간 동안 모으고, 받는 사람마다 하루 10통까지 보냅니다).

## 회원이 알림을 끄는 방법

알림을 만들 때 비활성화하는 방법도 함께 만듭니다. 댓글 알림과 같이 설정한 적이 없는 회원은 알림을 받고, 회원이 화면에서 비활성화합니다.

```sql
CREATE TABLE site.question_notice_setting (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    notice boolean NOT NULL
);
```

```java
/** 회원마다의 답변 알림 설정. 설정한 적이 없으면 받는다. */
@Repository
public class QuestionNoticeSettings {

    private final JdbcClient jdbcClient;

    QuestionNoticeSettings(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public boolean wanted(long memberId) {
        return jdbcClient.sql("SELECT notice FROM site.question_notice_setting WHERE member_id = :member")
                .param("member", memberId)
                .query(Boolean.class)
                .optional()
                .orElse(true);
    }

    public void update(long memberId, boolean notice) {
        jdbcClient.sql("""
                INSERT INTO site.question_notice_setting (member_id, notice) VALUES (:member, :notice)
                ON CONFLICT (member_id) DO UPDATE SET notice = EXCLUDED.notice
                """)
                .param("member", memberId)
                .param("notice", notice)
                .update();
    }
}
```

- 테이블의 보관 성격을 선언합니다: `RetentionTables.notHeld("회원의 답변 알림 설정: 설정 값이다", "site.question_notice_setting")`. 누락하면 앱이 시작하지 않습니다([modules.md](modules.md) "테이블의 보관 성격").
- 설정을 읽고 변경하는 API는 `/api/member/<기능>/…`에 두고 `@CurrentMember(whileTermsUnagreed = true) MemberPrincipal`로 받습니다. 변경된 이용약관에 아직 동의하지 않은 회원도 알림을 비활성화할 수 있어야 합니다.
- 설정하는 자리는 회원의 내 정보(`/member/me`)에 구역으로 추가합니다([modules.md](modules.md) "내 정보에 구역 더하기"). 회원이 메일을 받지 않았을 때도 찾을 수 있는 자리입니다. 메일의 링크는 그 구역이 있는 탭(`?tab=records`)을 가리킵니다.

```ts
// src/features/question/index.ts
export default defineFeature({
  id: 'question',
  routes: questionRoutes,
  memberSections: [
    {
      id: 'question-notice',
      tab: 'records',
      title: i18n.text('site.question.notice.title'), // "답변 알림"
      component: lazyPage<MemberSectionProps>(
        async () => (await import('./QuestionNotice.tsx')).QuestionNotice,
      ),
    },
  ],
});
```

화면까지 갖춘 샘플은 데모의 동호회 게시판입니다. 회원이 신청해야 보내는 새 글 알림이고, 백엔드는 `memberpost/MemberPostNotices`, 화면은 `features/member-post/MemberPostNotice.tsx`입니다.

## 이메일 주소로 초대하기

동호회 운영자가 이메일 주소를 입력해 다른 사람을 초대하는 기능처럼, 회원 번호를 모르는 사람에게 보내는 초대입니다. 초대는 **이메일 주소에 대해** 만들고, 그 주소의 회원이 로그인해 수락합니다.

이메일로 회원을 찾는 API는 없습니다. 있으면 아무 주소나 입력해 그 사람이 이 사이트의 회원인지 알아낼 수 있기 때문입니다. 이 방법은 회원인지 조회하지 않고, 아직 가입하지 않은 사람도 같은 메일로 초대할 수 있습니다.

```sql
CREATE TABLE site.club_invitation (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    club_id     bigint      NOT NULL REFERENCES site.club (id) ON DELETE CASCADE,
    email       text        NOT NULL,
    invited_at  timestamptz NOT NULL,
    expires_at  timestamptz NOT NULL,
    accepted_at timestamptz,
    UNIQUE (club_id, email)
);
```

```java
/** 로그인한 회원의 이메일로 받은 초대를 수락한다. 다른 사람의 초대, 기한이 지난 초대, 이미 수락한 초대는 모두 같은 404다. */
@Transactional
public void accept(long invitationId, long memberId) {
    String email = members.contact(memberId)
            .map(contact -> contact.email()
                    .toLowerCase(Locale.ROOT))
            .orElseThrow(NotFoundException::new);
    long clubId = jdbcClient.sql("""
            UPDATE site.club_invitation SET accepted_at = :now
             WHERE id = :id AND email = :email AND accepted_at IS NULL AND expires_at > :now
            RETURNING club_id
            """)
            .param("now", Timestamp.from(clock.instant()))
            .param("id", invitationId)
            .param("email", email)
            .query(Long.class)
            .optional()
            .orElseThrow(NotFoundException::new);
    clubMembers.join(clubId, memberId);
}
```

1. **저장**: 입력한 주소는 `EmailAddresses.normalize`로 검사하고 소문자로 변경해 저장합니다. 회원 모듈도 주소를 소문자로 저장하므로 그대로 비교할 수 있습니다.
2. **메일**: 저장한 주소로 `MailOutbox.enqueue`를 호출합니다. 링크는 초대 목록 화면(예: `/clubs/invitations`)의 주소이고 토큰을 포함하지 않습니다. 회원의 이메일은 가입하거나 변경할 때 인증 코드로 확인한 주소이므로, 로그인한 회원의 이메일과 초대의 이메일이 같으면 받는 사람이 맞습니다. 메일을 전달받은 다른 사람은 수락할 수 없습니다.
3. **화면**: 초대 목록은 회원만 열람하는 화면입니다. 로그인하지 않았으면 로그인한 뒤 돌아오고, 회원이 아니면 초대받은 주소로 가입한 뒤 엽니다. 초대받은 주소로 가입하거나 로그인해야 한다는 것을 메일과 빈 목록에 안내합니다.
4. **응답**: 초대한 사람에게는 주소가 회원이든 아니든 **같은 응답과 같은 문구**("초대 메일을 보냈습니다")를 보입니다. 초대 목록에도 "회원 아님" 같은 표시를 두지 않습니다. 수락한 뒤에만 회원의 닉네임을 보입니다.
5. **횟수**: 다른 사람의 주소로 메일을 보내는 기능이므로 `RateLimiter`로 초대하는 회원마다, 받는 주소마다 횟수를 제한합니다. 메일에는 누가 어느 모임에 초대했는지만 작성하고 초대한 사람이 입력한 글은 넣지 않습니다(광고나 사칭에 이용됩니다).
6. **보관**: 회원이 아닌 사람의 이메일도 저장하므로 수락했거나 기한이 지난 초대는 예약 작업으로 삭제하고([법적 보류와 사이트의 자동 삭제 작업](modules.md#법적-보류와-사이트의-자동-삭제-작업)), 처리 내용과 보관 기간을 `PersonalDataProcessing`으로 선언하고, 열람·삭제 요구에서 찾을 수 있게 `DataSubjectKind`로 등록합니다([README.md](README.md) "개인정보를 다루는 메뉴").

테스트로 확인할 것: 다른 회원이 수락하면 404, 기한이 지난 초대와 두 번째 수락도 404, 회원의 주소와 회원이 아닌 주소로 초대했을 때 응답이 같은지.

가입 자체를 초대로만 받는 것은 다른 기능입니다. 설정 `kasl.member.signup-mode: invite`를 사용합니다([modules.md](modules.md) "회원").

## 처리방침에 적기

알림도 개인정보를 처리하는 목적입니다. 기능의 `PersonalDataProcessing` 선언에 `withEmails()`를 붙이고, 문구의 목적(`.purpose`)에 알림 메일 발송을, 항목(`.items`)에 알림 설정을 작성합니다. 예: `질문의 접수와 답변, 답변 알림 메일 발송`. 선언하는 방법은 [README.md](README.md) "처리방침에 처리 내용 선언하기"에 있습니다. 이메일을 보내는데 `withEmails()`를 붙이지 않은 것은 KASL이 알 수 없습니다.

## 가입 직후의 글쓰기 제한

가입하자마자 광고 글을 여러 개 올리는 일을 줄이려면 가입 시각으로 횟수를 제한합니다. 컨트롤러가 트랜잭션을 열기 전에 호출합니다(횟수는 따로 커밋됩니다).

```java
/** 가입한 지 이틀이 지나지 않은 회원은 하루에 질문을 세 개까지 쓴다. */
@Component
public class NewMemberLimit {

    private static final Duration NEW_MEMBER = Duration.ofDays(2);

    private static final RateLimitPolicy QUESTIONS = new RateLimitPolicy("site.question.new-member", 3,
            Duration.ofDays(1));

    private final MemberLookup members;

    private final RateLimiter rateLimiter;

    private final Clock clock;

    NewMemberLimit(MemberLookup members, RateLimiter rateLimiter, Clock clock) {
        this.members = members;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /** 한도를 넘었으면 429로 거부한다. */
    public void check(MemberPrincipal member) {
        Instant oldEnough = clock.instant()
                .minus(NEW_MEMBER);
        boolean established = members.joinedAt(member.id())
                .filter(joinedAt -> !joinedAt.isAfter(oldEnough))
                .isPresent();
        if (established) {
            return;
        }
        RateLimitResult result = rateLimiter.hit(QUESTIONS, "member:" + member.id());
        if (!result.allowed()) {
            throw new RateLimitExceededException(result);
        }
    }
}
```

- 예제처럼 **빈 값이면 제한을 적용합니다.** 빈 값을 오래된 회원으로 여기면 그 사이에 정지된 회원이 제한 없이 글을 작성합니다.
- 관리자의 승인을 받아 가입하는 사이트(`kasl.member.signup-mode: approval`)의 가입 시각은 승인한 시각이 아니라 **가입을 신청한 시각**입니다. 승인에 며칠이 걸리면 승인 직후에 이미 제한이 끝나 있을 수 있습니다.
- 제한하는 기간과 횟수를 글쓰기 화면에 미리 안내합니다.

## 테스트

`MemberLookup`은 인터페이스라 단위 테스트에서는 원하는 값을 돌려주는 구현으로 대체할 수 있습니다. 통합 테스트에서는 `CapturedMails`로 메일을 확인합니다: `outbox.deliverPending()`을 호출한 뒤 `mails.lastTo(주소)`. 답변 저장이 취소되면 메일이 없는지, 알림을 비활성화한 회원과 정지된 회원에게 가지 않는지 확인합니다.
