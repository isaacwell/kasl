package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.FormFieldType;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 제출 접수와 관리자 화면의 응답 타입 모음.
 */
public final class FormSubmissionViews {

    private FormSubmissionViews() {
    }

    /**
     * 제출을 받았다는 응답.
     *
     * @param receivedAt
     *            받은 시각
     */
    public record FormReceipt(Instant receivedAt) {
    }

    /**
     * 관리자 화면의 폼 하나.
     *
     * @param key
     *            폼 이름
     * @param label
     *            폼의 이름
     * @param menu
     *            이 폼의 관리자 메뉴 키
     * @param personalData
     *            개인정보를 받는 폼인지
     * @param preContract
     *            "계약 체결 과정"의 폼인지
     * @param retention
     *            보유 기간(사람이 읽는 글)
     * @param received
     *            접수 상태의 제출 수
     * @param inProgress
     *            처리 중인 제출 수
     * @param answered
     *            답변 완료한 제출 수
     * @param closed
     *            종료한 제출 수
     * @param replyable
     *            관리자가 답변하는 폼인지
     * @param listColumns
     *            접수 목록에 값을 보이는 항목들(정의한 순서). 지정하지 않은 폼이면 빈 목록이고 목록에는 번호만 보인다
     */
    public record FormSummary(String key, String label, String menu, boolean personalData, boolean preContract,
            String retention, long received, long inProgress, long answered, long closed, boolean replyable,
            List<FormListColumn> listColumns) {
    }

    /**
     * 접수 목록에 값을 보이는 항목 하나.
     *
     * @param name
     *            항목 이름
     * @param label
     *            레이블(열의 머리)
     * @param type
     *            종류: 한 줄 글, 선택, 예/아니요 가운데 하나
     */
    public record FormListColumn(String name, String label, FormFieldType type) {
    }

    /**
     * 접수 목록의 한 행에 보이는 항목 값 하나.
     *
     * @param name
     *            항목 이름
     * @param value
     *            보이는 값: 한 줄 글은 낸 글, 선택 항목은 선택지의 글, 예/아니요 항목은 {@code true}/{@code false}. 비었거나 가렸으면 {@code null}
     * @param hidden
     *            가렸으면 그 까닭. 가리지 않았으면 {@code null}
     */
    public record FormListValue(String name, @Nullable String value, @Nullable FormListHidden hidden) {
    }

    /**
     * 관리자 목록의 제출 한 줄. 목록에는 접수를 가려 고르는 데 필요한 항목(폼 정의가 {@link FormField#asListColumn()}으로 고른 것)만 싣는다(안전성 확보조치 기준 제12조 ①의
     * 출력 항목 최소화). 이름·연락처·본문은 상세에만 있다. 개인정보를 받는 폼이면 목록을 연 것도 그 페이지의 제출 참조와 함께 열람 기록으로 남는다.
     *
     * @param id
     *            제출의 id
     * @param status
     *            처리 상태
     * @param receivedAt
     *            받은 시각
     * @param handledAt
     *            마지막으로 상태를 바꾼 시각. 없으면 {@code null}
     * @param purgeAt
     *            파기 예정 시각
     * @param version
     *            버전
     * @param listValues
     *            목록에 보이는 항목 값들({@link FormSummary#listColumns()}의 순서)
     */
    public record FormSubmissionSummary(long id, FormSubmissionStatus status, Instant receivedAt,
            @Nullable Instant handledAt, Instant purgeAt, long version, List<FormListValue> listValues)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return FormSubmissionService.subjectRef(id);
        }
    }

    /**
     * 관리자 화면의 제출 상세.
     *
     * @param id
     *            제출의 id
     * @param formKey
     *            폼 이름
     * @param status
     *            처리 상태
     * @param locale
     *            제출한 화면의 언어
     * @param values
     *            항목별 값(폼 정의의 순서대로). 정의에서 빠진 옛 항목의 값은 뒤에 붙는다
     * @param consentedAt
     *            동의한 시각. 동의를 받지 않는 폼이면 {@code null}
     * @param consentText
     *            그때 보여 준 동의 문구. 동의를 받지 않는 폼이면 {@code null}
     * @param policyVersion
     *            그때 시행 중이던 처리방침의 버전 번호. 모르면 {@code null}
     * @param receivedAt
     *            받은 시각
     * @param handledBy
     *            마지막으로 상태를 바꾼 관리자의 id
     * @param handledByName
     *            그 관리자의 지금 표시 이름. 상태를 바꾼 적이 없으면 {@code null}
     * @param handledAt
     *            그 시각
     * @param purgeAt
     *            파기 예정 시각
     * @param version
     *            버전
     * @param replyable
     *            관리자가 답변하는 폼인지
     * @param memberSubmitted
     *            로그인한 회원이 낸 문의인지(답변 알림이 회원의 계정 주소로 가고 내 정보의 "내 문의"에서 보인다). 회원이 탈퇴했으면 거짓
     * @param reply
     *            답변. 아직 없거나 답변하지 않는 폼이면 {@code null}
     * @param purgeCheck
     *            지금 파기할 때 까닭을 받아야 하는지(근거가 "기타"인 자동 삭제 보류). 화면이 버튼을 누르기 전에 본다
     * @param hideableListColumns
     *            목록에서 관리자가 가릴 수 있는 항목(목록에 보이는 한 줄 글)의 레이블들. 없으면 빈 목록이고 화면에 가리기 버튼이 없다
     * @param listTitleHidden
     *            관리자가 이 접수의 제목을 목록에서 가렸는지
     * @param listAutoHidden
     *            제목에 개인정보로 보이는 내용이 있어 목록에서 저절로 가려지는지
     */
    public record FormSubmissionDetail(long id, String formKey, FormSubmissionStatus status, String locale,
            List<FormSubmissionValue> values, @Nullable Instant consentedAt, @Nullable String consentText,
            @Nullable String policyVersion, Instant receivedAt, @Nullable Long handledBy,
            @Nullable String handledByName, @Nullable Instant handledAt, Instant purgeAt, long version,
            boolean replyable, boolean memberSubmitted, @Nullable FormReply reply, AdminPurgeCheck purgeCheck,
            List<String> hideableListColumns, boolean listTitleHidden, boolean listAutoHidden)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return FormSubmissionService.subjectRef(id);
        }
    }

    /**
     * 제출의 항목 값 하나.
     *
     * @param name
     *            항목 이름
     * @param label
     *            레이블
     * @param value
     *            값(글자). 선택 항목은 선택지의 글(정의에서 빠진 옛 선택지면 저장값 그대로), 예/아니요 항목은 {@code true}/{@code false}이고 화면이 예·아니요로 읽는다(접수
     *            목록과 같다)
     * @param personalData
     *            개인정보 항목인지
     * @param type
     *            항목의 종류. 폼 정의에서 빠진 옛 항목이면 {@code null}이다(저장값이 예/아니요였으면 {@link FormFieldType#CHECKBOX})
     */
    public record FormSubmissionValue(String name, String label, String value, boolean personalData,
            @Nullable FormFieldType type) {
    }

    /**
     * 관리자 화면의 답변.
     *
     * @param body
     *            답변 본문(글자만)
     * @param repliedBy
     *            처음 답변한 관리자의 id
     * @param repliedByName
     *            그 관리자의 지금 표시 이름. 없어진 계정이면 {@code null}
     * @param repliedAt
     *            처음 답변한 시각
     * @param updatedBy
     *            마지막으로 고친 관리자의 id. 고친 적이 없으면 {@code null}
     * @param updatedByName
     *            그 관리자의 지금 표시 이름
     * @param updatedAt
     *            마지막으로 고친 시각
     */
    public record FormReply(String body, long repliedBy, @Nullable String repliedByName, Instant repliedAt,
            @Nullable Long updatedBy, @Nullable String updatedByName, @Nullable Instant updatedAt) {
    }
}
