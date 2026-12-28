package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTermsRecord;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailResultHandler;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 회원 모듈의 메일. 발송 수단은 코어의 {@link MailOutbox}다.
 *
 * <ul>
 * <li><b>링크나 코드가 든 메일</b>(가입·이메일 변경의 인증 코드, 재설정, 초대)은 저장하지 않고 커밋 뒤 바로 보낸다. 보내지 못하면 결과 처리기가 토큰·코드를 버린다.
 * <li><b>이미 가입된 주소의 안내</b>(가입, 이메일 변경)도 코드 메일과 같은 방식으로 바로 보낸다: 응답 시간으로 주소가 가입돼 있는지 드러나지 않게.
 * <li><b>알림 메일</b>(승인 결과, 장기 미이용 안내, 보안 알림)은 발송 대기에 넣는다. 로그인 링크를 넣지 않는다.
 * </ul>
 *
 * <p>
 * 모두 거래·서비스 안내라 수신 동의가 필요 없다. 광고성 메일은 이 모듈이 보내지 않는다. 메일의 언어는 회원이 고른 언어다.
 */
public class MemberMails {

    private static final String KEY = "kasl.member.mail.";

    /** 서버가 다른 사람의 사용을 의심해 스스로 조치한 알림. 회원이 한 일이 아니므로 "본인이 한 일이 아니면"이라고 묻지 않는다 */
    private static final Set<String> SUSPECTED = Set.of("passkey-anomaly", "keep-login-reused");

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final KaslLocales locales;

    private final MessageSource messages;

    private final String baseUrl;

    private final boolean socialLogin;

    /**
     * @param composer
     *            메일을 만드는 곳
     * @param outbox
     *            메일을 내보내는 곳
     * @param locales
     *            켠 언어
     * @param messages
     *            문구 사전(글의 종류 이름)
     * @param baseUrl
     *            사이트의 주소(끝의 빗금 없음). 링크는 항상 이 주소로만 간다
     */
    public MemberMails(MailComposer composer, MailOutbox outbox, KaslLocales locales, MessageSource messages,
            String baseUrl, boolean socialLogin) {
        this.composer = composer;
        this.outbox = outbox;
        this.locales = locales;
        this.messages = messages;
        this.baseUrl = baseUrl;
        this.socialLogin = socialLogin;
    }

    /**
     * 회원이 고른 언어. 켜지 않은 언어면 기본 언어다.
     */
    public Locale locale(String tag) {
        return locales.find(tag)
                .orElse(locales.defaultLocale());
    }

    /**
     * 공개 화면의 주소(토큰 없음). 로그인해서 보는 화면을 가리킬 때 쓴다.
     */
    public String page(String page, Locale locale) {
        return baseUrl + locales.pathPrefix(locale) + page;
    }

    /**
     * 공개 화면의 링크를 만든다. 토큰은 {@code #} 뒤에 두어 서버 로그와 Referer에 남지 않게 한다.
     */
    public String link(String page, Locale locale, String token) {
        return baseUrl + locales.pathPrefix(locale) + page + "#" + token;
    }

    /**
     * 메일을 일으킬 수도 있는 일을 요청 처리 밖에서 한다({@link MailOutbox#runOutsideRequest}). 계정이 있을 때만 하는 일을 옮겨 응답 시간으로 계정이 있는지 드러나지 않게
     * 한다.
     */
    public void outsideRequest(String kind, Runnable task) {
        outbox.runOutsideRequest(kind, task);
    }

    // ---- 링크가 든 메일 ----

    /**
     * 가입의 인증 코드. 코드는 이 메일에만 있고 10분 동안 쓸 수 있다.
     *
     * <p>
     * <b>신청자가 넣은 값을 넣지 않는다</b>: 이 메일의 받는 사람은 아직 그 주소의 주인인지 확인되지 않았다. 가입 화면은 이 단계에서 이메일만 받으므로 실을 글도 없다. 같은 이유로 확인 전의 주소로
     * 가는 다른 메일(초대, 이메일 변경 코드)에도 요청한 사람이 쓴 글을 넣지 않는다.
     */
    public void sendSignupCode(String address, String localeTag, MemberEmailCodes.Issued issued, @Nullable String ip,
            Instant at, MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "signup-code.subject")
                .paragraph(KEY + "signup-code.body", composer.siteLabel(locale))
                .fact(KEY + "code.label", issued.code())
                .paragraph(KEY + "code.expires", KstTime.format(issued.expiresAt(), locale))
                .fact(KEY + "common.requested-at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "code.warning")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.sendLink("member.signup-code", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 비밀번호 재설정 링크.
     */
    public void sendReset(String address, String localeTag, MemberTokens.Issued issued, @Nullable String ip,
            Instant at, MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "reset.subject")
                .paragraph(KEY + "reset.body", composer.siteLabel(locale))
                .link(KEY + "reset.link", link(MemberFeature.RESET_PASSWORD_PAGE, locale, issued.token()))
                .paragraph(KEY + "common.expires", KstTime.format(issued.expiresAt(), locale))
                .fact(KEY + "common.requested-at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "common.link-warning")
                .build();
        outbox.sendLink("member.reset", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 복원 뒤 다시 적용이 비밀번호를 지운 회원에게 보내는 재설정 링크. 링크는 보통의 재설정 링크와 같다. 요청한 사람이 없으므로 요청 시각과 IP는 적지 않는다.
     */
    public void sendReplayReset(String address, String localeTag, MemberTokens.Issued issued,
            MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "replay-reset.subject")
                .paragraph(KEY + "replay-reset.body", composer.siteLabel(locale))
                .link(KEY + "reset.link", link(MemberFeature.RESET_PASSWORD_PAGE, locale, issued.token()))
                .paragraph(KEY + "common.expires", KstTime.format(issued.expiresAt(), locale))
                .paragraph(bySocial(KEY + "replay-reset.later"))
                .build();
        outbox.sendLink("member.replay-reset", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 초대 링크.
     */
    public void sendInvite(String address, String localeTag, MemberTokens.Issued issued,
            MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "invite.subject")
                .paragraph(KEY + "invite.body", composer.siteLabel(locale))
                .link(KEY + "invite.link", link(MemberFeature.INVITE_PAGE, locale, issued.token()))
                .paragraph(KEY + "common.expires", KstTime.format(issued.expiresAt(), locale))
                .paragraph(KEY + "invite.not-expected")
                .build();
        outbox.sendLink("member.invite", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 이메일 변경의 인증 코드. 새 주소로 보낸다.
     */
    public void sendEmailChangeCode(String newAddress, String localeTag, MemberEmailCodes.Issued issued,
            @Nullable String ip, Instant at, MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "email-change-code.subject")
                .paragraph(KEY + "email-change-code.body", composer.siteLabel(locale))
                .fact(KEY + "code.label", issued.code())
                .paragraph(KEY + "code.expires", KstTime.format(issued.expiresAt(), locale))
                .fact(KEY + "common.requested-at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "code.warning")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.sendLink("member.email-change-code", composer.compose(newAddress, locale, template), resultHandler);
    }

    /**
     * 로그인의 두 번째 확인에 넣을 인증 코드. 회원의 지금 주소로 보낸다. 비밀번호가 이미 맞았다는 사실도 알린다: 본인이 로그인하는 중이 아니면 비밀번호가 새어 나간 것이다.
     */
    public void sendLoginCode(String address, String localeTag, MemberEmailCodes.Issued issued, @Nullable String ip,
            Instant at, MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "login-code.subject")
                .paragraph(bySocial(KEY + "login-code.body"), composer.siteLabel(locale))
                .fact(KEY + "code.label", issued.code())
                .paragraph(KEY + "code.expires", KstTime.format(issued.expiresAt(), locale))
                .fact(KEY + "common.requested-at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(bySocial(KEY + "login-code.not-you"))
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.sendLink("member.login-code", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 로그인한 회원이 로그인 수단을 바꾸기 전에 지금 주소로 받는 인증 코드. 무엇을 하는 코드인지 제목과 본문에 적는다: 다른 말로 속여 코드를 묻는 사람에게 알려 주지 않게 한다.
     *
     * @param action
     *            무엇을 하려는지
     */
    public void sendSettingCode(String address, String localeTag, MemberSecondChecks.Action action,
            MemberEmailCodes.Issued issued, @Nullable String ip, Instant at, MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        String key = KEY + "setting-code." + action.key();
        MailTemplate template = MailTemplate.builder(key + ".subject")
                .paragraph(key + ".body", composer.siteLabel(locale))
                .fact(KEY + "code.label", issued.code())
                .paragraph(KEY + "code.expires", KstTime.format(issued.expiresAt(), locale))
                .fact(KEY + "common.requested-at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "setting-code.not-you")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.sendLink("member.setting-code", composer.compose(address, locale, template), resultHandler);
    }

    // ---- 알림 메일 ----

    /**
     * "만 14세 미만 확인됨"으로 표시되어 계정이 멈췄다는 안내. 기한과 방법을 알린다. 이 사이트가 보호자 동의를 받을 수 없으면(본인인증 연동이 없거나 만 14세 미만 가입을 받지 않는다) 기한에
     * 삭제된다고 알린다.
     *
     * @param deadline
     *            보호자 동의의 기한. 지나면 계정과 정보를 파기한다
     * @param guardianConsentAvailable
     *            이 사이트가 그 자리 보호자 동의를 받을 수 있는지
     */
    public void guardianRequired(String address, String localeTag, Instant deadline,
            boolean guardianConsentAvailable) {
        Locale locale = locale(localeTag);
        String when = KstTime.format(deadline, locale);
        MailTemplate template = MailTemplate.builder(KEY + "guardian-required.subject")
                .paragraph(KEY + "guardian-required.body", composer.siteLabel(locale))
                .paragraph(KEY + (guardianConsentAvailable
                        ? "guardian-required.how"
                        : "guardian-required.unavailable"), when)
                .paragraph(KEY + "guardian-required.mistake")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.guardian-required", composer.compose(address, locale, template));
    }

    /**
     * 백업에서 복구한 자료에 보호자의 동의 기록이 없어 계정이 멈췄다는 안내. 백업 뒤에 동의했더라도 새 기한까지 다시 동의해야 한다고 알린다.
     *
     * @param deadline
     *            새로 잡은 기한. 지나면 계정과 정보를 파기한다
     * @param guardianConsentAvailable
     *            이 사이트가 그 자리 보호자 동의를 받을 수 있는지
     */
    public void guardianRequiredAgain(String address, String localeTag, Instant deadline,
            boolean guardianConsentAvailable) {
        Locale locale = locale(localeTag);
        String when = KstTime.format(deadline, locale);
        MailTemplate.Builder template = MailTemplate.builder(KEY + "guardian-required-again.subject")
                .paragraph(KEY + "guardian-required-again.body", composer.siteLabel(locale));
        if (guardianConsentAvailable) {
            template.paragraph(KEY + "guardian-required-again.repeat")
                    .paragraph(KEY + "guardian-required.how", when);
        } else {
            template.paragraph(KEY + "guardian-required.unavailable", when);
        }
        template.paragraph(KEY + "guardian-required.mistake")
                .paragraph(KEY + "common.no-link");
        outbox.enqueue("member.guardian-required-again", composer.compose(address, locale, template.build()));
    }

    /**
     * "만 14세 미만 확인됨" 표시를 관리자가 되돌렸다는 안내.
     */
    public void guardianRequiredCleared(String address, String localeTag) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "guardian-required-cleared.subject")
                .paragraph(KEY + "guardian-required-cleared.body", composer.siteLabel(locale))
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.guardian-required-cleared", composer.compose(address, locale, template));
    }

    /**
     * 이미 가입된 주소로 이메일을 바꾸려는 요청이 있었다는 안내. 요청한 화면에는 알리지 않고 이 메일로만 알린다(계정 존재 숨김). 못 보내면 {@code resultHandler}가 가짜 코드를 버린다.
     */
    public void emailChangeTaken(String address, String localeTag, @Nullable String ip, Instant at,
            MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "email-change-taken.subject")
                .paragraph(KEY + "email-change-taken.body", composer.siteLabel(locale))
                .fact(KEY + "common.requested-at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "common.no-link")
                .build();
        // 코드 메일과 같은 방식(요청 처리 밖에서 바로)으로 보낸다: 응답 시간으로 주소가 가입돼 있는지 드러나지 않게
        outbox.sendLink("member.email-change-taken", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 이메일이 바뀌었다는 보안 알림. 바꾸기 전의 주소로 보낸다. 새 주소는 적지 않는다.
     */
    public void emailChanged(String oldAddress, String localeTag, @Nullable String ip, Instant at) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "email-changed.subject")
                .paragraph(KEY + "email-changed.body", composer.siteLabel(locale))
                .fact(KEY + "common.at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "email-changed.not-you")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.email-changed", composer.compose(oldAddress, locale, template));
    }

    /**
     * 처음 보는 IP에서 로그인했다는 보안 알림.
     */
    public void newLogin(String address, String localeTag, @Nullable String ip, Instant at) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "new-login.subject")
                .paragraph(KEY + "new-login.body", composer.siteLabel(locale))
                .fact(KEY + "common.at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(bySocial(KEY + "common.not-you"))
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.new-login", composer.compose(address, locale, template));
    }

    /**
     * 이미 가입된 주소로 가입 신청이 들어왔다는 안내. 가입 화면은 이 사실을 알리지 않고 이 메일로만 알린다(계정 존재 숨김).
     *
     * @param resultHandler
     *            보냈는지 받는 쪽. 못 보냈으면 가입 코드처럼 가짜 코드 행을 버린다
     */
    public void alreadyRegistered(String address, String localeTag, @Nullable String ip, Instant at,
            MailResultHandler resultHandler) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "already-registered.subject")
                .paragraph(KEY + "already-registered.body", composer.siteLabel(locale))
                .fact(KEY + "common.requested-at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "already-registered.hint")
                .paragraph(KEY + "common.no-link")
                .build();
        // 코드 메일과 같은 방식(요청 처리 밖에서 바로)으로 보낸다: 응답 시간으로 주소가 가입돼 있는지 드러나지 않게
        outbox.sendLink("member.already-registered", composer.compose(address, locale, template), resultHandler);
    }

    /**
     * 가입 승인 결과.
     */
    public void approvalResult(String address, String localeTag, boolean approved) {
        Locale locale = locale(localeTag);
        String name = approved ? "approved" : "rejected";
        MailTemplate template = MailTemplate.builder(KEY + name + ".subject")
                .paragraph(KEY + name + ".body", composer.siteLabel(locale))
                .build();
        outbox.enqueue("member." + name, composer.compose(address, locale, template));
    }

    /**
     * 관리자가 정지했다는 안내: 사유와 이의를 내는 방법, 정지된 동안에도 할 수 있는 일(자기 글 삭제와 탈퇴), 이용약관의 주소.
     *
     * @param notice
     *            관리자가 회원에게 알리려고 적은 사유
     */
    public void suspended(String address, String localeTag, String notice) {
        terminationNotice("suspended", address, localeTag, notice, List.of(KEY + "suspended.selfService"), null);
    }

    /**
     * 정지가 풀렸다는 안내: 다시 로그인할 수 있다는 것과 문의처(이용약관의 주소). 관리자가 풀었을 때와 기간이 정해진 정지가 끝났을 때 모두 보낸다.
     */
    public void resumed(String address, String localeTag) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "resumed.subject")
                .paragraph(KEY + "resumed.body", composer.siteLabel(locale))
                .paragraph(KEY + "resumed.contact")
                .link(KEY + "resumed.terms", page(MemberFeature.TERMS_PAGE, locale))
                .build();
        outbox.enqueue("member.resumed", composer.compose(address, locale, template));
    }

    /**
     * 바뀐 이용약관에 한 동의를 취소하고 전에 동의한 버전으로 되돌렸다는 안내: 어느 버전에서 어느 버전으로 되돌렸는지, 다시 동의할 때까지 할 수 있는 일, 문의처. 요청한 사람과 확인한 방법은 싣지 않는다
     * (감사 로그에만 있다).
     *
     * @param cancelledVersions
     *            취소한 동의의 약관 버전(앞의 버전부터)
     * @param restored
     *            되돌린 약관 버전과 그 버전에 동의한 시각
     * @param agreementRequired
     *            다시 동의할 때까지 회원 기능을 쓸 수 없다고 알릴지. 정지처럼 다른 까닭으로 로그인할 수 없는 회원에게는 알리지 않는다
     */
    public void termsAgreementCancelled(String address, String localeTag, List<Integer> cancelledVersions,
            MemberTermsRecord restored, boolean agreementRequired) {
        Locale locale = locale(localeTag);
        MailTemplate.Builder template = MailTemplate.builder(KEY + "terms-cancelled.subject")
                .paragraph(KEY + "terms-cancelled.body", composer.siteLabel(locale), cancelledVersions
                        .stream()
                        .map(String::valueOf)
                        .collect(Collectors.joining(", ")))
                .paragraph(KEY + "terms-cancelled.restored", Integer.toString(restored.version()), KstTime.formatDate(
                        KstTime.toDate(restored.agreedAt()), locale));
        if (agreementRequired) {
            template.paragraph(KEY + "terms-cancelled.restricted")
                    .paragraph(KEY + "terms-cancelled.again");
        }
        outbox.enqueue("member.terms-cancelled", composer.compose(address, locale, template.paragraph(KEY
                + "terms-cancelled.contact")
                .link(KEY + "terms-cancelled.terms", page(MemberFeature.TERMS_PAGE, locale))
                .build()));
    }

    /**
     * 이용계약을 해지하고 계정을 삭제했다는 안내. 회원 행을 지우기 전에 대기열에 넣는다.
     *
     * @param notice
     *            관리자가 회원에게 알리려고 적은 사유
     * @param choice
     *            쓴 글과 댓글을 남겼는지 지웠는지. 남겼으면 삭제를 요구하는 화면의 주소를 함께 싣는다
     */
    public void forceWithdrawn(String address, String localeTag, String notice, MemberContentChoice choice) {
        boolean kept = choice == MemberContentChoice.KEEP;
        terminationNotice("force-withdrawn", address, localeTag, notice, List.of(KEY + "force-withdrawn.content."
                + choice.name()), kept ? KEY + "force-withdrawn.content.link" : null);
    }

    /**
     * 관리자가 노출 점검 화면에서 회원의 글을 지웠다는 안내. 어느 글인지는 종류와 쓴 시각으로 알린다. 제목과 내용, 관리자가 적은 사유는 싣지 않는다: 다른 사람의 개인정보가 들어 있을 수 있다.
     *
     * @param kindNameKey
     *            글의 종류 이름의 메시지 키
     * @param writtenAt
     *            글을 쓴 때
     */
    public void exposureDeleted(String address, String localeTag, String kindNameKey, Instant writtenAt) {
        Locale locale = locale(localeTag);
        String kind = messages.getMessage(kindNameKey, null, locale);
        MailTemplate template = MailTemplate.builder(KEY + "exposure-deleted.subject", kind)
                .paragraph(KEY + "exposure-deleted.body", KstTime.format(writtenAt, locale), kind)
                .paragraph(KEY + "exposure-deleted.reason", kind)
                .paragraph(KEY + "exposure-deleted.appeal", kind)
                .link(KEY + "exposure-deleted.terms", page(MemberFeature.TERMS_PAGE, locale))
                .build();
        outbox.enqueue("member.exposure-deleted", composer.compose(address, locale, template));
    }

    /**
     * @param paragraphs
     *            이의를 내는 방법 뒤에 더할 문단의 메시지 키
     * @param privacyRequestLink
     *            개인정보 열람·삭제 요구 화면으로 가는 링크 글의 메시지 키. 없으면 링크를 싣지 않는다
     */
    private void terminationNotice(String name, String address, String localeTag, String notice,
            List<String> paragraphs, @Nullable String privacyRequestLink) {
        Locale locale = locale(localeTag);
        MailTemplate.Builder template = MailTemplate.builder(KEY + name + ".subject")
                .paragraph(KEY + name + ".body")
                .fact(KEY + name + ".reason", notice)
                .paragraph(KEY + name + ".appeal");
        paragraphs.forEach(template::paragraph);
        if (privacyRequestLink != null) {
            template.link(privacyRequestLink, page(PrivacyFeature.REQUEST_PAGE, locale));
        }
        outbox.enqueue("member." + name, composer.compose(address, locale, template.link(KEY + name + ".terms", page(
                MemberFeature.TERMS_PAGE, locale))
                .build()));
    }

    /**
     * 처리되지 않은 승인 신청을 자동으로 파기했다는 안내.
     */
    public void approvalExpired(String address, String localeTag) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "approval-expired.subject")
                .paragraph(KEY + "approval-expired.body", composer.siteLabel(locale))
                .build();
        outbox.enqueue("member.approval-expired", composer.compose(address, locale, template));
    }

    /**
     * 장기 미이용 파기를 미리 알린다.
     *
     * @param purgeOn
     *            로그인하지 않으면 파기하는 날
     */
    public void dormantNotice(String address, String localeTag, LocalDate purgeOn) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "dormant.subject")
                .paragraph(KEY + "dormant.body", composer.siteLabel(locale), KstTime.formatDate(purgeOn, locale))
                .paragraph(KEY + "dormant.how")
                .paragraph(KEY + "dormant.recent")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.dormant", composer.compose(address, locale, template));
    }

    /**
     * 비밀번호가 바뀌었다는 보안 알림.
     */
    public void passwordChanged(String address, String localeTag, @Nullable String ip, Instant at) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "password-changed.subject")
                .paragraph(KEY + "password-changed.body", composer.siteLabel(locale))
                .fact(KEY + "common.at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(bySocial(KEY + "common.not-you"))
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.password-changed", composer.compose(address, locale, template));
    }

    /**
     * 메일 링크로 비밀번호를 재설정했다는 보안 알림.
     *
     * @param loginMethodsRemoved
     *            연결돼 있던 소셜 계정이나 패스키를 해제했는지. 해제했으면 그 사실을 적는다
     * @param twoStep
     *            2단계 로그인을 사용 중인지. 사용 중이면 그대로 켜져 있다고 적는다
     */
    public void passwordReset(String address, String localeTag, @Nullable String ip, Instant at,
            boolean loginMethodsRemoved, boolean twoStep) {
        Locale locale = locale(localeTag);
        MailTemplate.Builder builder = MailTemplate.builder(KEY + "password-changed.subject")
                .paragraph(KEY + "password-changed.body", composer.siteLabel(locale))
                .fact(KEY + "common.at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip);
        if (loginMethodsRemoved) {
            builder.paragraph(bySocial(KEY + "password-changed.login-methods-removed"));
        }
        if (twoStep) {
            builder.paragraph(KEY + "password-changed.two-step-kept");
        }
        builder.paragraph(KEY + "password-changed.mailbox")
                .paragraph(bySocial(KEY + "common.not-you"))
                .paragraph(KEY + "common.no-link");
        outbox.enqueue("member.password-changed", composer.compose(address, locale, builder.build()));
    }

    /**
     * 로그인 수단이 바뀌었다는 보안 알림: 소셜 계정 연결·해제, 패스키 등록·삭제, 복제가 의심되어 지운 패스키, 훔친 로그인 유지 토큰, 본인 확인 한도로 끝낸 세션, 2단계 로그인을 끔(켠 알림은
     * {@link #twoStepEnabled}). 켜 둔 세션이나 비밀번호를 얻은 사람이 자기 수단을 붙였을 때 본인이 알아챌 수 있게 한다. 새 기기 로그인 알림과 같은 방식이다(발송 대기, 링크 없음).
     *
     * @param name
     *            문구의 이름({@code social-linked}, {@code social-unlinked}, {@code passkey-registered},
     *            {@code passkey-deleted}, {@code passkey-anomaly}, {@code keep-login-reused}, {@code self-check-limit},
     *            {@code two-step-disabled}). 관리자가 끈 것은 {@link #twoStepDisabledByAdmin}
     * @param subject
     *            무엇이 바뀌었는지(소셜 제공자의 이름). 없으면 {@code null}
     */
    public void loginMethodChanged(String address, String localeTag, String name, @Nullable String subject,
            @Nullable String ip, Instant at) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "security." + name + ".subject")
                .paragraph(KEY + "security." + name + ".body", composer.siteLabel(locale),
                        subject == null ? "" : subject)
                .fact(KEY + "common.at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(bySocial(KEY + "security." + (SUSPECTED.contains(name) ? "suspected" : "not-you")))
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.security." + name, composer.compose(address, locale, template));
    }

    /**
     * 관리자가 회원의 2단계 로그인을 껐다는 보안 알림. 관리자가 한 일이라 "본인이 한 일이 아니면"이라고 묻지 않는다: 관리자에게 요청했는지를 묻고, 요청한 적이 없으면 비밀번호를 변경하고 어디로 알릴지를
     * 적는다(다른 사람이 회원인 척 요청했을 수 있다). 관리자의 IP는 싣지 않는다.
     */
    public void twoStepDisabledByAdmin(String address, String localeTag, Instant at) {
        Locale locale = locale(localeTag);
        String key = KEY + "security.two-step-disabled-by-admin.";
        MailTemplate template = MailTemplate.builder(key + "subject")
                .paragraph(key + "body", composer.siteLabel(locale))
                .fact(KEY + "common.at", KstTime.format(at, locale))
                .paragraph(bySocial(key + "not-requested"))
                .paragraph(key + "contact")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.security.two-step-disabled-by-admin", composer.compose(address, locale, template));
    }

    /**
     * 2단계 로그인을 켰다는 보안 알림. 그때 등록되어 있던 패스키의 수와 등록일을 적는다: 패스키 로그인은 한 번 더 확인하지 않으므로, 본인이 등록하지 않은 패스키가 있으면 삭제해야 한다. 패스키의 이름은
     * 등록한 사람이 지은 글이라 적지 않고 내 정보 화면에서 보게 한다.
     *
     * @param passkeys
     *            등록되어 있는 패스키마다의 등록 시각
     */
    public void twoStepEnabled(String address, String localeTag, List<Instant> passkeys, @Nullable String ip,
            Instant at) {
        Locale locale = locale(localeTag);
        String key = KEY + "security.two-step-enabled.";
        MailTemplate.Builder builder = MailTemplate.builder(key + "subject")
                .paragraph(bySocial(key + "body"), composer.siteLabel(locale));
        if (!passkeys.isEmpty()) {
            builder.paragraph(key + "passkeys", passkeys.size(), passkeys.stream()
                    .map(registered -> KstTime.formatDate(registered.atZone(KstTime.ZONE)
                            .toLocalDate(), locale))
                    .collect(Collectors.joining(", ")));
        }
        MailTemplate template = builder.fact(KEY + "common.at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(bySocial(KEY + "security.not-you"))
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.security.two-step-enabled", composer.compose(address, locale, template));
    }

    /**
     * 비밀번호를 맞힌 뒤 두 번째 확인의 인증 코드를 한도만큼 틀려 비밀번호 로그인을 잠갔다는 보안 알림. 본인이 아니면 비밀번호가 새어 나간 것이므로 변경하라고 알린다.
     */
    public void twoStepLocked(String address, String localeTag, Instant until, @Nullable String ip, Instant at) {
        Locale locale = locale(localeTag);
        String key = KEY + "security.two-step-locked.";
        MailTemplate template = MailTemplate.builder(bySocial(key + "subject"))
                .paragraph(bySocial(key + "body"), composer.siteLabel(locale), KstTime.format(until, locale))
                .fact(KEY + "common.at", KstTime.format(at, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(bySocial(KEY + "security.not-you"))
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.security.two-step-locked", composer.compose(address, locale, template));
    }

    /**
     * 로그인 실패가 쌓여 계정이 잠겼다는 보안 알림.
     */
    public void locked(String address, String localeTag, Instant until, @Nullable String ip) {
        Locale locale = locale(localeTag);
        MailTemplate template = MailTemplate.builder(KEY + "locked.subject")
                .paragraph(bySocial(KEY + "locked.body"), composer.siteLabel(locale), KstTime.format(until, locale))
                .fact(KEY + "common.ip", ip)
                .paragraph(KEY + "locked.not-you")
                .paragraph(KEY + "common.no-link")
                .build();
        outbox.enqueue("member.locked", composer.compose(address, locale, template));
    }

    /**
     * 소셜 계정을 말하는 문구의 키. 소셜 로그인이 없는 사이트에서는 소셜 계정을 뺀 문구로 바꾼다.
     */
    private String bySocial(String key) {
        return socialLogin ? key : key + ".no-social";
    }
}
