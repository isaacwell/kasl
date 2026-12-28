package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailResultHandler;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;

/**
 * 댓글 모듈의 메일. 댓글 본문과 상대의 정보는 넣지 않는다. 어느 글인지 알아보게 글의 제목은 넣는다(받는 사람이 지금 볼 수 있는 글일 때만). 모두 거래·서비스 안내라 수신 동의가 필요 없다.
 *
 * <ul>
 * <li>비회원의 삭제 확인 링크: 링크가 든 메일이라 본문과 주소를 발송 대기에 저장하지 않고 커밋 뒤 바로 보낸다. 보내지 못하면 토큰을 버린다.
 * <li>비회원이 댓글에 남길 이메일의 인증 코드: 코드가 든 메일이라 삭제 확인 링크처럼 저장하지 않고 바로 보낸다. 누구나 남의 주소로 일으킬 수 있으므로 쓴 글과 닉네임, 요청한 IP를 넣지 않는다.
 * <li>등록 안내: 인증한 주소를 댓글에 저장하면 보낸다. 동의를 쉽게 거두게 "이 주소 삭제" 링크를, 답글 알림을 켰으면 끄기 링크도 단다.
 * <li>답글 알림(회원, 동의한 비회원)과 회원 글의 댓글 알림: "알림 끄기" 링크를 단다.
 * <li>관리자가 숨기거나 지운 댓글의 알림: 글의 제목, 쓴 날, 사유.
 * </ul>
 *
 * <p>
 * 삭제 확인 링크와 인증 코드를 뺀 나머지는 발송 대기에 넣는다(다시 보내기가 없어 재시도가 필요하다).
 */
public class CommentMails {

    /** 삭제 확인 링크가 가리키는 공개 화면. 토큰은 {@code #} 뒤에 둔다. */
    public static final String DELETE_PAGE = "/comment-delete";

    /** 댓글 하나의 답글 알림 끄기 링크가 가리키는 공개 화면. */
    public static final String NOTICE_OFF_PAGE = "/comment-notice-off";

    /** 글 하나의 댓글 알림 끄기 링크가 가리키는 공개 화면. */
    public static final String POST_NOTICE_OFF_PAGE = "/comment-post-notice-off";

    /** 비회원의 이메일 지우기 링크가 가리키는 공개 화면. */
    public static final String EMAIL_REMOVE_PAGE = "/comment-email-remove";

    /** 이용약관의 공개 화면. */
    private static final String TERMS_PAGE = "/terms";

    private static final String KEY = "kasl.comment.mail.";

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final KaslLocales locales;

    private final String baseUrl;

    private final BooleanSupplier termsInForce;

    /**
     * @param composer
     *            메일을 만드는 곳
     * @param outbox
     *            메일을 내보내는 곳
     * @param locales
     *            켠 언어
     * @param baseUrl
     *            사이트의 주소(끝의 빗금 없음)
     * @param termsInForce
     *            이용약관이 시행 중인지. 시행 중이면 숨김·삭제 알림이 이용약관의 문의처를 가리킨다
     */
    public CommentMails(MailComposer composer, MailOutbox outbox, KaslLocales locales, String baseUrl,
            BooleanSupplier termsInForce) {
        this.composer = composer;
        this.outbox = outbox;
        this.locales = locales;
        this.baseUrl = baseUrl;
        this.termsInForce = termsInForce;
    }

    /** 받는 사람의 언어. 켜지 않은 언어면 기본 언어다. */
    public Locale locale(String tag) {
        return locales.find(tag)
                .orElse(locales.defaultLocale());
    }

    /** 공개 화면의 주소(언어 접두어 포함). */
    public String pageUrl(String path, Locale locale) {
        return baseUrl + locales.pathPrefix(locale) + path;
    }

    /**
     * 메일을 일으킬 수도 있는 일을 요청 처리 밖에서 한다({@link MailOutbox#runOutsideRequest}). 주소가 맞을 때만 하는 일을 옮겨 응답 시간으로 맞았는지 드러나지 않게 한다.
     */
    public void outsideRequest(String kind, Runnable task) {
        outbox.runOutsideRequest(kind, task);
    }

    /**
     * 비회원 댓글의 삭제 확인 링크. 받는 주소는 댓글을 쓸 때 남긴 통지용 이메일이다.
     *
     * @param token
     *            일회용 값(원문). 메일에만 있다
     * @param resultHandler
     *            보내지 못하면 토큰을 버린다
     */
    public void deleteLink(String address, String localeTag, String token, MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "delete-link.subject")
                .paragraph(KEY + "delete-link.body", composer.siteLabel(locale))
                .link(KEY + "delete-link.action", pageUrl(DELETE_PAGE, locale) + "#" + token)
                .paragraph(KEY + "delete-link.expiry")
                .paragraph(KEY + "delete-link.not-you")
                .build();
        outbox.sendLink("comment.delete-link", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 비회원이 댓글에 남길 이메일의 인증 코드. 댓글을 쓰는 화면의 언어로 보낸다.
     *
     * @param issued
     *            코드와 기한
     * @param resultHandler
     *            보내지 못하면 코드를 버린다
     */
    public void emailCode(String address, String localeTag, CommentEmailCodes.Issued issued,
            MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "email-code.subject")
                .paragraph(KEY + "email-code.body", composer.siteLabel(locale))
                .fact(KEY + "email-code.label", issued.code())
                .paragraph(KEY + "email-code.expires", KstTime.format(issued.expiresAt(), locale))
                .paragraph(KEY + "email-code.not-you")
                .paragraph(KEY + "email-code.no-link")
                .build();
        outbox.sendLink("comment.email-code", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 인증한 주소를 댓글에 저장했다는 안내. 이 주소로 무엇을 보내는지와, 동의를 거두는 링크를 싣는다.
     *
     * @param removeUrl
     *            이 주소 지우기 링크
     * @param noticeOffUrl
     *            답글 알림 끄기 링크. 답글 알림을 켜지 않았으면 {@code null}
     */
    public void emailSaved(String address, String localeTag, String removeUrl, @Nullable String noticeOffUrl) {
        Locale locale = locale(localeTag);
        MailTemplate.Builder template = MailTemplate.builder(KEY + "email-saved.subject")
                .paragraph(KEY + "email-saved.body", composer.siteLabel(locale));
        if (noticeOffUrl != null) {
            template.paragraph(KEY + "email-saved.reply-notice")
                    .link(KEY + "email-saved.notice-off", noticeOffUrl);
        }
        template.paragraph(KEY + "email-saved.remove-help")
                .link(KEY + "email-saved.remove", removeUrl);
        outbox.enqueue("comment.email-saved", composer.compose(address, locale, template.build()));
    }

    /**
     * 답글 알림. 한 시간 안의 답글을 묶어 한 통으로 보낸다.
     *
     * @param member
     *            받는 사람이 회원인지. 회원에게만 내 정보의 전체 설정을 안내한다
     * @param count
     *            묶은 답글의 수
     * @param title
     *            댓글이 달린 글의 제목. 없으면 {@code null}
     * @param commentUrl
     *            답글이 달린 댓글을 보는 주소
     * @param offUrl
     *            그 댓글의 알림 끄기 링크
     */
    public void replyNotice(String address, String localeTag, boolean member, int count,
            @Nullable String title, String commentUrl, String offUrl) {
        Locale locale = locale(localeTag);
        MailTemplate.Builder template = MailTemplate.builder(KEY + "reply-notice.subject");
        if (title == null) {
            template.paragraph(KEY + "reply-notice.body-untitled", composer.siteLabel(locale), count);
        } else {
            template.paragraph(KEY + "reply-notice.body", composer.siteLabel(locale), count, title);
        }
        template
                .link(KEY + "reply-notice.action", commentUrl)
                .paragraph(KEY + "reply-notice.off-help." + (member ? "member" : "guest"))
                .link(KEY + "reply-notice.off", offUrl);
        outbox.enqueue("comment.reply-notice", composer.compose(address, locale, template.build()));
    }

    /**
     * 회원이 쓴 글의 새 댓글 알림. 한 시간 안의 댓글을 묶어 한 통으로 보낸다.
     *
     * @param count
     *            묶은 댓글의 수
     * @param title
     *            글의 제목. 없으면 {@code null}
     * @param postUrl
     *            글의 주소
     * @param offUrl
     *            그 글의 알림 끄기 링크
     */
    public void postNotice(String address, String localeTag, int count, @Nullable String title, String postUrl,
            String offUrl) {
        Locale locale = locale(localeTag);
        MailTemplate.Builder template = MailTemplate.builder(KEY + "post-notice.subject");
        if (title == null) {
            template.paragraph(KEY + "post-notice.body-untitled", composer.siteLabel(locale), count);
        } else {
            template.paragraph(KEY + "post-notice.body", composer.siteLabel(locale), count, title);
        }
        template
                .link(KEY + "post-notice.action", postUrl)
                .paragraph(KEY + "post-notice.off-help")
                .link(KEY + "post-notice.off", offUrl);
        outbox.enqueue("comment.post-notice", composer.compose(address, locale, template.build()));
    }

    /**
     * 관리자가 댓글을 숨기거나 지웠다는 알림과 숨긴 댓글을 공개했다는 알림. 한 번에 처리한 같은 글쓴이의 댓글은 한 통으로 보낸다. 댓글의 내용은 넣지 않는다. 숨긴 댓글은 다시 보이게 할 수 있어 이의를
     * 받고, 지운 댓글은 복구할 수 없어 이유를 문의할 곳만 알린다.
     *
     * @param moderation
     *            한 일
     * @param reason
     *            사유의 이름({@code CommentAdmin.Reason}). 숨김을 풀었으면 {@code null}
     * @param comments
     *            처리한 댓글(하나 이상)
     */
    public void moderated(String address, String localeTag, Moderation moderation, @Nullable String reason,
            List<ModeratedComment> comments) {
        Locale locale = locale(localeTag);
        String key = KEY + moderation.name()
                .toLowerCase(Locale.ROOT) + ".";
        MailTemplate.Builder template = MailTemplate.builder(key + "subject");
        if (comments.size() == 1) {
            ModeratedComment comment = comments.getFirst();
            String title = comment.title();
            String date = KstTime.formatDate(comment.writtenOn(), locale);
            if (title == null) {
                template.paragraph(key + "body-untitled", composer.siteLabel(locale), date);
            } else {
                template.paragraph(key + "body", title, date);
            }
        } else {
            template.paragraph(key + "body-many", composer.siteLabel(locale), comments.size());
            for (ModeratedComment comment : comments) {
                String title = comment.title();
                String date = KstTime.formatDate(comment.writtenOn(), locale);
                if (title == null) {
                    template.paragraph(KEY + "moderated.item-untitled", date);
                } else {
                    template.paragraph(KEY + "moderated.item", title, date);
                }
            }
        }
        if (reason != null) {
            template.paragraph(KEY + "moderated.reason." + reason);
        }
        if (moderation == Moderation.SHOWN) {
            // 되돌린 조치라 이의를 받을 것이 없다
            outbox.enqueue("comment.moderated", composer.compose(address, locale, template.build()));
            return;
        }
        if (termsInForce.getAsBoolean()) {
            template.paragraph(key + "next-terms")
                    .link(KEY + "moderated.terms", pageUrl(TERMS_PAGE, locale));
        } else {
            template.paragraph(key + "next");
        }
        outbox.enqueue("comment.moderated", composer.compose(address, locale, template.build()));
    }

    /** 관리자가 댓글에 한 일. 이름의 소문자가 문구 키다. */
    public enum Moderation {
        /** 숨겼다. */
        HIDDEN,
        /** 지웠다. */
        DELETED,
        /** 숨긴 댓글을 공개했다. */
        SHOWN
    }

    /**
     * 관리자가 숨기거나 지우거나 숨김을 푼 댓글 하나.
     *
     * @param title
     *            댓글이 달린 글의 제목. 받는 사람이 지금 볼 수 없는 글이면 {@code null}
     * @param writtenOn
     *            댓글을 쓴 날(한국 날짜)
     */
    public record ModeratedComment(@Nullable String title, LocalDate writtenOn) {
    }
}
