package org.example.demo.memberpost;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.member.MemberContact;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberLookup;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 동호회 게시판의 새 글을 메일로 알려 달라고 한 회원에게 알린다. 회원은 내 정보의 "동호회 게시판 알림" 구역에서 설정한다(프론트 {@code features/member-post}의
 * {@code memberSections}).
 *
 * <p>
 * 메일에는 글의 제목과 내용, 작성자를 넣지 않는다: 보낸 뒤에 글을 숨기거나 삭제해도 메일의 내용은 거둘 수 없다.
 */
@Service
public class MemberPostNotices {

    /** 회원마다의 설정을 담은 테이블. */
    static final String TABLE = "site.member_post_notice";

    /** 메일의 종류. */
    static final String MAIL_KIND = "member-post.new";

    private static final String KEY = "site.member-post.mail.new.";

    /** 한 회원에게 다시 알리기까지의 간격. */
    private static final Duration INTERVAL = Duration.ofHours(1);

    private final JdbcClient jdbcClient;

    private final MemberLookup members;

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final KaslLocales locales;

    private final Clock clock;

    private final String baseUrl;

    MemberPostNotices(JdbcClient jdbcClient, MemberLookup members, MailComposer composer, MailOutbox outbox,
            KaslLocales locales, Clock clock, @Value("${kasl.site.base-url:http://localhost:8080}") String baseUrl) {
        this.jdbcClient = jdbcClient;
        this.members = members;
        this.composer = composer;
        this.outbox = outbox;
        this.locales = locales;
        this.clock = clock;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** 새 글을 알려 달라고 한 회원인지. 설정한 적이 없으면 거짓이다. */
    @Transactional(readOnly = true)
    public boolean wanted(long memberId) {
        return jdbcClient.sql("SELECT notice FROM site.member_post_notice WHERE member_id = :member")
                .param("member", memberId)
                .query(Boolean.class)
                .optional()
                .orElse(false);
    }

    /** 설정을 저장한다. */
    @Transactional
    public void update(long memberId, boolean notice) {
        jdbcClient.sql("""
                INSERT INTO site.member_post_notice (member_id, notice) VALUES (:member, :notice)
                ON CONFLICT (member_id) DO UPDATE SET notice = EXCLUDED.notice
                """)
                .param("member", memberId)
                .param("notice", notice)
                .update();
    }

    /** 글을 저장하는 트랜잭션 안에서 부른다: 저장이 취소되면 메일도 나가지 않는다. 작성자 본인에게는 알리지 않는다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void posted(long authorId) {
        Instant now = clock.instant();
        List<Long> receivers = jdbcClient.sql("""
                UPDATE site.member_post_notice SET notified_at = :now
                 WHERE notice AND member_id <> :author AND (notified_at IS NULL OR notified_at <= :before)
                RETURNING member_id
                """)
                .param("now", Timestamp.from(now))
                .param("author", authorId)
                .param("before", Timestamp.from(now.minus(INTERVAL)))
                .query((result, rowNumber) -> result.getLong("member_id"))
                .list();
        // 정지된 회원 등 지금 이용할 수 없는 계정은 주소를 답하지 않는다: 보내지 않는다
        List<MemberContact> contacts = receivers.stream()
                .map(members::contact)
                .flatMap(Optional::stream)
                .toList();
        if (contacts.isEmpty()) {
            return;
        }
        // 받는 사람이 여럿이면 묶음으로 넣는다: 로그인 인증 코드처럼 한 사람에게 가는 메일이 뒤로 밀리지 않는다
        long batch = outbox.openBatch(contacts.size());
        contacts.forEach(contact -> outbox.enqueueInBatch(batch, MAIL_KIND, compose(contact)));
    }

    private MailMessage compose(MemberContact contact) {
        Locale locale = contact.locale();
        String site = baseUrl + locales.pathPrefix(locale);
        MailTemplate template = MailTemplate.builder(KEY + "subject")
                .paragraph(KEY + "body", composer.siteLabel(locale))
                .link(KEY + "action", site + MemberPostFeature.PAGE)
                .paragraph(KEY + "off-help")
                .link(KEY + "off", site + MemberFeature.ME_PAGE + "?tab=records")
                .build();
        return composer.compose(contact.email(), locale, template);
    }
}
