package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.forms.FormViews.PublicFormTransferItem;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 시행 중인 처리방침에 적힌 국외 이전 하나. 공개 폼은 이 값으로 방문자에게 국외 이전을 안내하고 동의를 받는다(개인정보 보호법 제28조의8 ②).
 *
 * <p>
 * 비워 둔 칸({@code null})은 용도마다 정해 둔 문장이다. 처리방침과 폼이 같은 문구 키로 만들어 두 곳의 말이 같다.
 *
 * @param purpose
 *            용도
 * @param scope
 *            보내는 정보의 범위. 용도가 {@link Purpose#OTHER}일 때만 있다
 * @param recipient
 *            이전받는 자의 이름
 * @param contact
 *            이전받는 자의 연락처
 * @param country
 *            이전되는 국가의 이름({@link #COUNTRIES} 가운데 하나). 목록에 없어 글로 적었으면 {@link #COUNTRY_OTHER}
 * @param countryText
 *            글로 적은 국가. 목록에서 골랐으면 {@code null}
 * @param retention
 *            이전받는 자의 보유·이용 기간
 * @param items
 *            처리방침의 표에 적는 항목. 폼은 이 값을 쓰지 않고 그 폼의 항목을 적는다
 * @param purposeText
 *            이전받는 자의 이용 목적
 * @param whenHow
 *            이전하는 시기와 방법
 * @param refusal
 *            이전을 거부하는 방법, 절차와 거부의 효과
 * @param english
 *            영어 화면에 보일 글. 영어를 쓰지 않는 사이트면 {@code null}
 */
@ModuleApi
public record OverseasTransfer(Purpose purpose, @Nullable Scope scope, String recipient, String contact,
        String country, @Nullable String countryText, String retention, @Nullable String items,
        @Nullable String purposeText, @Nullable String whenHow, @Nullable String refusal, @Nullable English english) {

    /** 목록에서 고르는 국가(ISO 3166-1의 두 글자, {@code eu}는 유럽연합 회원국). 이름은 문구 사전에 있다. */
    public static final List<String> COUNTRIES = List.of("us", "jp", "sg", "hk", "tw", "in", "id", "au", "gb", "ie",
            "de", "fr", "nl", "se", "ca", "br", "eu");

    /** 목록에 없어 글로 적은 국가. */
    public static final String COUNTRY_OTHER = "other";

    private static final String PREFIX = "kasl.forms.overseas.";

    /** 국외 이전의 용도. */
    public enum Purpose {

        /** 백업의 보관. 저장하는 모든 개인정보가 간다. */
        BACKUP,

        /** 관리자 활동 기록과 서버 접속기록의 보관. */
        RECORDS,

        /** 서버와 데이터베이스. 저장하는 모든 개인정보가 간다. */
        HOSTING,

        /** 접속 중계(전송망, 웹 방화벽). 입력해 보내는 모든 내용이 지나간다. */
        RELAY,

        /** 이메일 발송. */
        MAIL,

        /** 그 밖의 이전. */
        OTHER;

        /** 문구 키와 저장하는 값에 쓰는 이름. */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 그 밖의 이전이 보내는 정보의 범위. */
    public enum Scope {

        /** 사이트가 저장하는 모든 개인정보. */
        ALL,

        /** 회원 정보. */
        MEMBERS,

        /** 양식으로 받은 정보. */
        FORMS,

        /** 방문자의 접속 기록. */
        VISITORS,

        /** 글로 적은 항목. */
        OTHER;

        /** 저장하는 값에 쓰는 이름. */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * 영어 화면에 보일 글. 한국어로 고친 칸에만 있다.
     *
     * @param countryText
     *            글로 적은 국가
     * @param retention
     *            보유·이용 기간
     * @param purposeText
     *            이용 목적
     * @param whenHow
     *            시기와 방법
     * @param refusal
     *            거부하는 방법, 절차와 거부의 효과
     */
    public record English(@Nullable String countryText, @Nullable String retention, @Nullable String purposeText,
            @Nullable String whenHow, @Nullable String refusal) {

        private static final English NONE = new English(null, null, null, null, null);
    }

    /**
     * 이 이전이 그 폼으로 받은 정보에 닿는지. 이메일은 답변을 알리는 폼에만 닿는다: 접수 알림은 직원에게 가고 제출 내용을 싣지 않는다. 접속기록에는 폼으로 받은 정보가 없다.
     */
    public boolean appliesTo(PublicForm form) {
        return form.collectsPersonalData() && appliesTo(form.replyable());
    }

    /**
     * 이 이전이 개인정보를 받는 폼으로 받은 정보에 닿는지.
     *
     * @param replyable
     *            관리자가 답변하는 폼인지
     */
    public boolean appliesTo(boolean replyable) {
        return switch (purpose) {
            case BACKUP, HOSTING, RELAY -> true;
            case MAIL -> replyable;
            case RECORDS -> false;
            case OTHER -> scope == Scope.ALL || scope == Scope.FORMS;
        };
    }

    /**
     * 이 이전이 게시물·댓글을 신고한 사람이 적은 정보에 닿는지. 이메일은 처리 결과를 알리는 주소에 닿는다. 그 밖의 이전은 사이트가 저장하는 모든 개인정보를 보낼 때만 닿는다: 신고는 공개 폼으로 받지
     * 않는다.
     */
    public boolean appliesToReports() {
        return switch (purpose) {
            case BACKUP, HOSTING, RELAY, MAIL -> true;
            case RECORDS -> false;
            case OTHER -> scope == Scope.ALL;
        };
    }

    /**
     * 방문자에게 보일 이 이전의 안내(개인정보 보호법 제28조의8 ② 1~4호). 공개 폼과 신고 화면이 같은 모양으로 안내한다.
     *
     * @param sentItems
     *            그 화면에서 보내는 정보. 처리방침의 표에 적은 항목이 아니라 그 화면의 항목이다
     */
    public PublicFormTransferItem describe(String sentItems, MessageSource messages, Locale locale) {
        return new PublicFormTransferItem(recipient, contact, country(messages, locale), sentItems, whenHow(messages,
                locale), purpose(messages, locale), retention(locale));
    }

    /** 이전되는 국가. */
    public String country(MessageSource messages, Locale locale) {
        String text = countryText;
        return text == null
                ? messages.getMessage(PREFIX + "country." + country, null, locale)
                : localized(text, translations().countryText(), locale);
    }

    /** 이전받는 자의 보유·이용 기간. */
    public String retention(Locale locale) {
        return localized(retention, translations().retention(), locale);
    }

    /** 이전받는 자의 이용 목적. */
    public String purpose(MessageSource messages, Locale locale) {
        String text = purposeText;
        return text == null
                ? messages.getMessage(PREFIX + "purpose." + purpose.id(), null, locale)
                : localized(text, translations().purposeText(), locale);
    }

    /** 이전하는 시기와 방법. */
    public String whenHow(MessageSource messages, Locale locale) {
        String text = whenHow;
        return text == null
                ? messages.getMessage(PREFIX + "when-how." + purpose.id(), null, locale)
                : localized(text, translations().whenHow(), locale);
    }

    /** 처리방침에 직접 적은 거부 방법. 적지 않았으면 {@code null}. */
    public @Nullable String refusal(Locale locale) {
        String text = refusal;
        return text == null ? null : localized(text, translations().refusal(), locale);
    }

    private English translations() {
        English own = english;
        return own == null ? English.NONE : own;
    }

    /** 한국어가 아닌 화면은 영어 글을 보인다. 영어 글이 없으면(영어를 나중에 켠 사이트) 다음 시행까지 한국어 글이다. */
    private static String localized(String korean, @Nullable String translated, Locale locale) {
        return translated == null || Locale.KOREAN.getLanguage()
                .equals(locale.getLanguage()) ? korean : translated;
    }
}
