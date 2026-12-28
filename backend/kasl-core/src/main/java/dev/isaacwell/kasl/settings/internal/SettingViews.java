package dev.isaacwell.kasl.settings.internal;

import dev.isaacwell.kasl.settings.SettingForm;
import dev.isaacwell.kasl.settings.SettingGroup;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 사이트 설정 API({@code /api/admin/settings})의 응답.
 */
public final class SettingViews {

    private SettingViews() {
    }

    /**
     * 설정 키 하나와 지금 값.
     *
     * @param key
     *            키 이름
     * @param label
     *            표시 이름(메시지 키 {@code kasl.settings.key.<키>.label}). 문구가 없으면 키 이름 그대로
     * @param help
     *            설정 옆에 늘 보일 안내(메시지 키 {@code kasl.settings.key.<키>.help}). 없으면 {@code null}
     * @param moreHelp
     *            (?)를 눌러야 펼쳐지는 보조 안내(메시지 키 {@code kasl.settings.key.<키>.help.more}). 없으면 {@code null}
     * @param basis
     *            늘 보이는 안내의 법 근거(메시지 키 {@code kasl.settings.key.<키>.help.basis.law}·{@code .article}·
     *            {@code .summary}·{@code .href}). 넷 중 하나라도 없으면 {@code null}
     * @param group
     *            사이트 설정 화면에서 이 키가 들어가는 묶음(탭)
     * @param format
     *            값의 형식: {@code string}, {@code boolean}, {@code integer}, {@code duration}, {@code period},
     *            {@code enum}, {@code list}, {@code json}
     * @param options
     *            고를 수 있는 값({@code enum} 형식). 그 밖의 형식은 빈 목록
     * @param optionLabels
     *            고를 수 있는 값의 이름(값마다, 메시지 키 {@code kasl.settings.key.<키>.option.<값>}). 이름이 없는 값은 빠진다(화면은 값 그대로 보인다).
     *            {@code boolean} 형식은 {@code true}·{@code false}의 이름(없으면 화면이 사용·사용하지 않음)
     * @param localized
     *            언어별로 값을 따로 갖는지
     * @param superAdminOnly
     *            최고관리자만 바꿀 수 있는지
     * @param permission
     *            바꾸는 데 필요한 권한({@code 메뉴:동작}). 최고관리자 전용이면 {@code null}
     * @param requiresReauth
     *            바꾸기 전에 재인증이 필요한지
     * @param requiresReason
     *            바꿀 때 사유가 필요한지
     * @param readOnly
     *            이 API로는 볼 수만 있는지. 참이면 바꾸기·되돌리기가 409 {@code setting-read-only}이고, 전용 화면에서 바꾼다({@code screen}이 있으면 화면이 그
     *            링크를 보인다. 없으면 {@code help}가 그 화면을 알린다)
     * @param required
     *            꼭 채워야 하는 값인지. 값이 비어 있으면 화면이 경고로 보인다. 아니면 비어 있어도 중립 표시다
     * @param defaultValue
     *            저장된 값이 없을 때 실제로 쓰는 값(JSON 값). 기본값을 설정 파일에서 읽는 키는 그 값이다
     * @param values
     *            지금 값. 언어별 값을 갖는 키는 켠 언어마다 하나, 아니면 하나({@code locale}이 {@code null})
     * @param min
     *            받는 가장 작은 값({@code integer} 형식). 범위가 없으면 {@code null}
     * @param max
     *            받는 가장 큰 값. 범위가 없으면 {@code null}
     * @param unit
     *            값의 단위(메시지 키 {@code kasl.settings.key.<키>.unit}, 예: "회"). 없으면 {@code null}
     * @param screen
     *            이 키를 바꾸는 전용 화면의 관리자 주소(관리자 주소 아래, 예: {@code /ai/glossary}). 없으면 {@code null}
     * @param form
     *            여러 키를 한 번에 저장하는 묶음 폼. 없으면 {@code null}. 있으면 {@code readOnly}가 참이고
     *            {@code PUT /api/admin/settings/forms/<id>}로 바꾼다
     */
    public record SettingItem(String key, String label, @Nullable String help, @Nullable String moreHelp,
            @Nullable SettingBasisItem basis, SettingGroupItem group, String format,
            List<String> options, Map<String, String> optionLabels,
            boolean localized, boolean superAdminOnly, @Nullable String permission, boolean requiresReauth,
            boolean requiresReason, boolean readOnly, boolean required, Object defaultValue, List<SettingCell> values,
            @Nullable Long min, @Nullable Long max, @Nullable String unit, @Nullable String screen,
            @Nullable SettingFormItem form) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public SettingItem {
            options = List.copyOf(options);
            optionLabels = Collections.unmodifiableMap(new LinkedHashMap<>(optionLabels));
            values = List.copyOf(values);
        }
    }

    /**
     * 설정 안내의 법 근거. 화면은 안내 끝의 "근거" 버튼으로 펼친다.
     *
     * @param law
     *            법령 이름(예: 저작권법 시행령)
     * @param article
     *            조항(예: 제44조 제2호)
     * @param summary
     *            조항이 정한 것의 한두 문장 요약
     * @param href
     *            법령 원문 주소(국가법령정보센터)
     */
    public record SettingBasisItem(String law, String article, String summary, String href) {
    }

    /**
     * 설정 묶음(사이트 설정 화면의 탭 하나).
     *
     * @param id
     *            묶음 이름. 화면 주소의 {@code ?tab=}에 쓴다
     * @param title
     *            탭 제목(메시지 키 {@link SettingGroup#titleKey()}를 푼 글). 문구가 없으면 id 그대로
     * @param order
     *            탭의 순서(작을수록 앞). 같으면 id 순서
     */
    public record SettingGroupItem(String id, String title, int order) {
    }

    /**
     * 묶음 폼({@link SettingForm}).
     *
     * @param id
     *            폼 이름. 저장 API {@code PUT /api/admin/settings/forms/<id>}의 주소에 쓴다
     * @param title
     *            폼 제목(문구를 푼 글)
     * @param help
     *            제목 아래 한두 줄 안내. 없으면 {@code null}
     * @param basis
     *            참고 근거(줄마다 하나). 화면은 접힌 목록으로 보인다. 없으면 빈 목록
     * @param inactive
     *            이 사이트에서 폼이 다루는 기능을 쓰지 않으면 폼 대신 보일 한 줄. 쓰는 중이면 {@code null}
     */
    public record SettingFormItem(String id, String title, @Nullable String help, List<String> basis,
            @Nullable String inactive) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public SettingFormItem {
            basis = List.copyOf(basis);
        }
    }

    /**
     * 묶음 폼을 저장하는 요청. 폼의 키 모두의 값을 함께 보낸다.
     *
     * @param values
     *            키 이름 → 새 값(JSON 값)
     * @param versions
     *            키 이름 → 화면이 읽었던 버전. 그 사이에 바뀌었으면 409다. 빠진 키는 확인하지 않는다
     * @param reason
     *            바꾸는 사유. 폼에 사유가 필요한 키가 있으면 꼭 있어야 한다. 키마다의 감사 기록에 같은 사유가 남는다
     */
    public record SettingFormRequest(@NotNull Map<String, Object> values, @NotNull Map<String, Long> versions,
            @Nullable @Size(max = SettingUpdateRequest.MAX_REASON_LENGTH) String reason) {
    }

    /**
     * 설정 한 칸(키와 언어)의 값.
     *
     * @param locale
     *            언어 코드. 언어별 값을 갖지 않는 키는 {@code null}
     * @param value
     *            이 칸의 값(JSON 값). 저장된 값이 없으면 키의 기본값이다(다른 언어의 값으로 넘어가지 않는다)
     * @param stored
     *            이 칸에 저장된 값이 있는지. 거짓이면 기본값을 쓰는 중이다
     * @param version
     *            버전. 저장된 값이 없으면 0. 바꿀 때 그대로 돌려보낸다
     * @param updatedAt
     *            마지막으로 바꾼 시각. 저장된 값이 없으면 {@code null}
     * @param summary
     *            값을 한 줄로 적은 글(예: "단어 쌍 3개, 번역하지 않을 말 2개"). 요약을 정하지 않은 키는 {@code null}이고 화면이 값을 그대로 보인다
     */
    public record SettingCell(@Nullable String locale, Object value, boolean stored, long version,
            @Nullable Instant updatedAt, @Nullable String summary) {
    }
}
