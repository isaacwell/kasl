package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 공개 폼의 응답 가운데 방문자와 문의한 사람이 보는 것. 관리자 화면의 응답은 코어 안에 있다.
 */
public final class FormViews {

    private FormViews() {
    }

    /**
     * 방문자 화면이 폼을 그리는 데 쓰는 정의. 문구는 요청의 언어로 푼 글이다.
     *
     * @param key
     *            폼 이름
     * @param label
     *            폼의 제목
     * @param fields
     *            항목들(그리는 순서)
     * @param purpose
     *            수집·이용 목적
     * @param retention
     *            보유 기간(사람이 읽는 글, 예: "1년")
     * @param personalItems
     *            수집하는 개인정보 항목의 이름들
     * @param collectionConsentRequired
     *            개인정보 수집·이용 동의 체크박스를 받아야 하는지
     * @param transfer
     *            이 폼으로 받은 정보의 국외 이전. 시행 중인 처리방침에 이 폼에 닿는 이전이 없으면 {@code null}이고, 화면은 국외 이전을 안내하지도 동의를 받지도 않는다
     * @param alternativeContact
     *            동의하지 않는 방문자에게 안내할 다른 연락 방법. 동의를 받지 않는 폼이면 {@code null}
     * @param policyUrl
     *            처리방침의 주소
     * @param policyVersion
     *            이 안내가 나온 처리방침의 버전 번호. 동의와 함께 되돌려 보낸다. 개인정보를 받지 않거나 시행 중인 처리방침이 없으면 {@code null}
     * @param replyable
     *            관리자가 답변하는 폼(1:1 문의)인지. 화면이 제출 뒤 "답변이 등록되면 메일로 알려 드립니다"를 안내한다
     * @param privacyPolicyPending
     *            개인정보를 받는 폼인데 시행 중인 처리방침이 없어 지금은 받지 않는지. 참이면 화면은 양식 대신 "준비 중" 안내를 그린다
     */
    public record PublicFormView(String key, String label, List<PublicFormField> fields, String purpose,
            String retention, List<String> personalItems, boolean collectionConsentRequired,
            @Nullable PublicFormTransfer transfer, @Nullable String alternativeContact, String policyUrl,
            @Nullable String policyVersion, boolean replyable, boolean privacyPolicyPending) {
    }

    /**
     * 폼으로 받은 정보의 국외 이전 안내(개인정보 보호법 제28조의8 ②).
     *
     * @param consentRequired
     *            국외 이전 동의 체크박스를 받아야 하는지. 거짓이면 안내만 보인다(근거가 계약인 폼)
     * @param items
     *            이전들. 받는 곳이나 용도마다 하나
     * @param refusal
     *            이전을 거부하는 방법과 거부의 효과
     */
    public record PublicFormTransfer(boolean consentRequired, List<PublicFormTransferItem> items, String refusal) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PublicFormTransfer {
            items = List.copyOf(items);
        }
    }

    /**
     * 국외 이전 하나. 요청한 언어의 글이다.
     *
     * @param recipient
     *            받는 곳의 이름
     * @param contact
     *            받는 곳의 연락처
     * @param country
     *            받는 나라
     * @param sentItems
     *            이 폼에서 보내는 정보
     * @param whenHow
     *            보내는 시기와 방법
     * @param purpose
     *            받는 곳의 이용 목적
     * @param retention
     *            받는 곳의 보유·이용 기간
     */
    public record PublicFormTransferItem(String recipient, String contact, String country, String sentItems,
            String whenHow, String purpose, String retention) {
    }

    /**
     * 폼의 항목 하나.
     *
     * @param name
     *            제출 값의 키
     * @param type
     *            종류
     * @param label
     *            레이블
     * @param required
     *            필수인지
     * @param maxLength
     *            글자 수 상한
     * @param options
     *            선택 항목의 선택지. 다른 종류면 빈 목록
     * @param help
     *            레이블 아래, 입력란 위에 보일 도움말({@link FormField#withHelp(String)}). 없으면 {@code null}
     * @param min
     *            날짜·수 항목이 받는 가장 이른 날짜나 작은 수. 없으면 {@code null}
     * @param max
     *            날짜·수 항목이 받는 가장 늦은 날짜나 큰 수. 없으면 {@code null}
     */
    public record PublicFormField(String name, FormFieldType type, String label, boolean required, int maxLength,
            List<PublicFormOption> options, @Nullable String help, @Nullable String min, @Nullable String max) {

        /**
         * 범위가 없는 항목을 만든다.
         */
        public PublicFormField(String name, FormFieldType type, String label, boolean required, int maxLength,
                List<PublicFormOption> options, @Nullable String help) {
            this(name, type, label, required, maxLength, options, help, null, null);
        }
    }

    /**
     * 선택지 하나.
     *
     * @param value
     *            보내는 값
     * @param label
     *            보이는 글
     */
    public record PublicFormOption(String value, String label) {
    }

    /**
     * 문의한 사람이 보는 자기 문의 한 줄(회원의 "내 문의" 목록).
     *
     * @param id
     *            제출의 id
     * @param form
     *            폼의 이름(그 언어로 푼 글)
     * @param receivedAt
     *            받은 시각
     * @param answered
     *            답변이 있는지
     * @param repliedAt
     *            답변한 시각(고쳤으면 고친 시각). 없으면 {@code null}
     */
    @ModuleApi
    public record InquirySummary(long id, String form, Instant receivedAt, boolean answered,
            @Nullable Instant repliedAt) {
    }

    /**
     * 문의한 사람이 보는 자기 문의: 질문과 답변. 회원의 "내 문의"와 비회원의 링크 화면이 같은 모양을 쓴다.
     *
     * @param id
     *            제출의 id
     * @param form
     *            폼의 이름(그 언어로 푼 글)
     * @param receivedAt
     *            받은 시각
     * @param values
     *            낸 값(폼 정의의 순서). 예/아니요 항목은 그 언어의 "예"/"아니요"
     * @param answered
     *            답변이 있는지
     * @param reply
     *            답변 본문. 없으면 {@code null}
     * @param repliedAt
     *            답변한 시각(고쳤으면 고친 시각). 없으면 {@code null}
     * @param purgeAt
     *            질문과 답변이 파기될 시각
     * @param linkExpiresAt
     *            비회원의 링크로 열었으면 그 링크를 쓸 수 있는 기한. 회원의 "내 문의"면 {@code null}
     * @param formPage
     *            그 폼이 있는 공개 화면의 경로(언어 접두어 없이, {@link PublicForm#page()}). 화면이 "다시 문의하기" 링크를 그린다. 사이트가 알려 주지 않았으면
     *            {@code null}
     */
    @ModuleApi
    public record InquiryView(long id, String form, Instant receivedAt, List<InquiryValue> values, boolean answered,
            @Nullable String reply, @Nullable Instant repliedAt, Instant purgeAt, @Nullable Instant linkExpiresAt,
            @Nullable String formPage) {
    }

    /**
     * 문의에 낸 값 하나.
     *
     * @param label
     *            항목의 레이블
     * @param value
     *            값
     */
    @ModuleApi
    public record InquiryValue(String label, String value) {
    }
}
