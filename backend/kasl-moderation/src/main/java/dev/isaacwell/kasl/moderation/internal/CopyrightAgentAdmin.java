package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 저작권 수령인 폼 (저작권법 제103조 ④, 시행령 제44조): 사이트 설정 "저작권" 탭의 수령인 칸을 한 번에 읽고 바꾼다.
 *
 * <ul>
 * <li>한 트랜잭션에서 바꾸고(하나라도 거부되면 아무것도 바뀌지 않는다) 바뀐 키마다 설정 저장소가 감사 기록({@code setting.change})을 남긴다. 처리방침에 적는 정보와 같은 방식이다.
 * <li>팩스는 "팩스번호 있음 / 팩스 없음"을 고른다({@link CopyrightFaxStatus}). 번호가 있으면 번호가, 없으면 그 이유가 필요하다. 고르지 않은 쪽의 칸은 지운다(빈칸에 뜻을 싣지
 * 않는다).
 * <li>소속 부서가 없으면 "부서 없음(대표가 직접 받음)"을 고른다({@link CopyrightSettings#AGENT_NO_DEPARTMENT}). 고르면 소속 부서 칸을 "대표"({@code
 * kasl.copyright.agent.no-department.value}, 문서의 언어)로 채운다.
 * <li>다른 칸은 비운 채로도 저장할 수 있다: 다 적을 때까지 공개 페이지는 "준비 중"이고 점검 알림 {@code copyright-agent-unset}이 뜬다.
 * </ul>
 */
public class CopyrightAgentAdmin {

    /** 공개 페이지 "저작권 보호 안내"의 주소. 화면이 링크한다. */
    public static final String PUBLIC_PATH = CopyrightPublicPages.PATH;

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private static final Pattern CONTROL = Pattern.compile("\\p{Cntrl}");

    /** 화면의 칸 순서와 같은 키 순서. */
    private static final List<SettingKey<?>> KEYS = List.of(CopyrightSettings.AGENT_NAME,
            CopyrightSettings.AGENT_DEPARTMENT, CopyrightSettings.AGENT_NO_DEPARTMENT, CopyrightSettings.AGENT_PHONE,
            CopyrightSettings.AGENT_FAX_STATUS,
            CopyrightSettings.AGENT_FAX, CopyrightSettings.AGENT_FAX_NONE_REASON, CopyrightSettings.AGENT_EMAIL,
            CopyrightSettings.AGENT_ADDRESS);

    /** 부서 없음을 골랐을 때 소속 부서 칸에 적는 말. */
    static final String NO_DEPARTMENT_VALUE = "kasl.copyright.agent.no-department.value";

    private final Supplier<@Nullable Settings> settings;

    private final MessageSource messages;

    /**
     * @param settings
     *            설정 저장소(없으면 이 폼을 쓸 수 없다)
     * @param messages
     *            부서 없음을 골랐을 때 소속 부서 칸에 적는 말을 찾는다(문서의 언어 {@link KaslLocales#ADMIN_LOCALE})
     */
    public CopyrightAgentAdmin(Supplier<@Nullable Settings> settings, MessageSource messages) {
        this.settings = settings;
        this.messages = messages;
    }

    /**
     * 수령인을 다 적지 않았는지: 성명·소속 부서·전화·이메일·주소가 비었거나, 팩스를 고르지 않았거나, 고른 쪽의 칸(번호 또는 없는 이유)이 비었을 때.
     */
    public static boolean unset(Settings stored) {
        return blank(stored.get(CopyrightSettings.AGENT_NAME)) || blank(stored.get(CopyrightSettings.AGENT_DEPARTMENT))
                || blank(stored.get(CopyrightSettings.AGENT_PHONE)) || blank(stored.get(CopyrightSettings.AGENT_EMAIL))
                || blank(stored.get(CopyrightSettings.AGENT_ADDRESS)) || !faxComplete(stored.get(
                        CopyrightSettings.AGENT_FAX_STATUS), stored.get(CopyrightSettings.AGENT_FAX),
                        stored.get(
                                CopyrightSettings.AGENT_FAX_NONE_REASON));
    }

    private static boolean faxComplete(CopyrightFaxStatus status, String fax, String reason) {
        return switch (status) {
            case UNSET -> false;
            case NUMBER -> !blank(fax);
            case NONE -> !blank(reason);
        };
    }

    /** 지금 값. */
    @Transactional(readOnly = true)
    public CopyrightAgentAdminView view() {
        Settings stored = require();
        return new CopyrightAgentAdminView(stored.get(CopyrightSettings.AGENT_NAME), stored.get(
                CopyrightSettings.AGENT_DEPARTMENT), stored.get(CopyrightSettings.AGENT_PHONE),
                stored.get(
                        CopyrightSettings.AGENT_FAX_STATUS),
                stored.get(CopyrightSettings.AGENT_FAX), stored.get(
                        CopyrightSettings.AGENT_FAX_NONE_REASON),
                stored.get(CopyrightSettings.AGENT_EMAIL),
                stored.get(CopyrightSettings.AGENT_ADDRESS), stored.get(CopyrightSettings.AGENT_NO_DEPARTMENT),
                !unset(stored), PUBLIC_PATH, version(stored));
    }

    /**
     * 값을 바꾼다. 빈 칸은 저장한 값을 지운다.
     *
     * @throws InvalidInputException
     *             길거나 제어 문자가 있을 때, 이메일 모양이 아닐 때, 팩스번호 있음인데 번호가 없거나 팩스 없음인데 이유가 없을 때
     * @throws ConflictException
     *             화면이 읽은 뒤 다른 사람이 먼저 바꿨을 때
     */
    @Transactional
    public CopyrightAgentAdminView update(CopyrightAgentUpdateRequest request) {
        Settings stored = require();
        CopyrightFaxStatus requested = request.faxStatus();
        CopyrightFaxStatus status = requested == null ? CopyrightFaxStatus.UNSET : requested;
        Map<SettingKey<String>, String> texts = new LinkedHashMap<>();
        texts.put(CopyrightSettings.AGENT_NAME, strip(request.name()));
        boolean noDepartment = Boolean.TRUE.equals(request.noDepartment());
        // 부서 없음이면 화면이 보낸 값 대신 "대표"로 채운다(빈칸에 뜻을 싣지 않는다)
        texts.put(CopyrightSettings.AGENT_DEPARTMENT, noDepartment
                ? messages.getMessage(NO_DEPARTMENT_VALUE, null, KaslLocales.ADMIN_LOCALE)
                : strip(request.department()));
        texts.put(CopyrightSettings.AGENT_PHONE, strip(request.phone()));
        // 고르지 않은 쪽의 칸은 지운다: 번호가 있으면 없는 이유를, 없으면 번호를 남기지 않는다
        texts.put(CopyrightSettings.AGENT_FAX, status == CopyrightFaxStatus.NUMBER ? strip(request.fax()) : "");
        texts.put(CopyrightSettings.AGENT_FAX_NONE_REASON, status == CopyrightFaxStatus.NONE
                ? strip(request.faxNoneReason())
                : "");
        texts.put(CopyrightSettings.AGENT_EMAIL, strip(request.email()));
        texts.put(CopyrightSettings.AGENT_ADDRESS, strip(request.address()));
        List<FieldMessage> errors = new ArrayList<>();
        for (Map.Entry<SettingKey<String>, String> entry : texts.entrySet()) {
            String field = field(entry.getKey());
            String value = entry.getValue();
            String message = entry.getKey()
                    .validate(value);
            if (message != null) {
                errors.add(FieldMessage.of(field, message, CopyrightSettings.MAX_LENGTH));
            } else if (CONTROL.matcher(value)
                    .find()) {
                errors.add(FieldMessage.of(field, "kasl.copyright.settings.error.characters"));
            }
        }
        String email = Objects.requireNonNull(texts.get(CopyrightSettings.AGENT_EMAIL));
        if (!email.isEmpty() && !EMAIL.matcher(email)
                .matches()) {
            errors.add(FieldMessage.of("email", "kasl.copyright.settings.error.email"));
        }
        if (status == CopyrightFaxStatus.NUMBER && blank(texts.get(CopyrightSettings.AGENT_FAX))) {
            errors.add(FieldMessage.of("fax", "kasl.copyright.settings.error.fax-required"));
        }
        if (status == CopyrightFaxStatus.NONE && blank(texts.get(CopyrightSettings.AGENT_FAX_NONE_REASON))) {
            errors.add(FieldMessage.of("faxNoneReason", "kasl.copyright.settings.error.fax-none-reason-required"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        if (!version(stored).equals(request.version())) {
            throw new ConflictException();
        }
        for (Map.Entry<SettingKey<String>, String> entry : texts.entrySet()) {
            put(stored, entry.getKey(), entry.getValue(), "");
        }
        put(stored, CopyrightSettings.AGENT_FAX_STATUS, status, CopyrightFaxStatus.UNSET);
        put(stored, CopyrightSettings.AGENT_NO_DEPARTMENT, noDepartment, false);
        return view();
    }

    /** 값을 쓴다. 빈 값(기본값)이면 저장한 값을 지운다. 그대로면 쓰지 않는다(감사 기록도 없다). */
    private static <T> void put(Settings stored, SettingKey<T> key, T value, T empty) {
        SettingValue<T> before = stored.find(key, null);
        SettingChange change = SettingChange.withoutReason()
                .expectingVersion(before.version());
        if (value.equals(empty)) {
            if (before.stored() && !before.value()
                    .equals(empty)) {
                stored.reset(key, null, change);
            }
        } else {
            stored.set(key, null, value, change);
        }
    }

    private Settings require() {
        Settings stored = settings.get();
        if (stored == null) {
            throw new NotFoundException();
        }
        return stored;
    }

    /** 화면이 읽은 값의 표시: 키마다 저장 버전을 이은 글. */
    private static String version(Settings stored) {
        StringBuilder version = new StringBuilder();
        for (SettingKey<?> key : KEYS) {
            if (!version.isEmpty()) {
                version.append('.');
            }
            version.append(stored.find(key, null)
                    .version());
        }
        return version.toString();
    }

    private static String field(SettingKey<String> key) {
        if (key == CopyrightSettings.AGENT_NAME) {
            return "name";
        }
        if (key == CopyrightSettings.AGENT_DEPARTMENT) {
            return "department";
        }
        if (key == CopyrightSettings.AGENT_PHONE) {
            return "phone";
        }
        if (key == CopyrightSettings.AGENT_FAX) {
            return "fax";
        }
        if (key == CopyrightSettings.AGENT_FAX_NONE_REASON) {
            return "faxNoneReason";
        }
        if (key == CopyrightSettings.AGENT_EMAIL) {
            return "email";
        }
        return "address";
    }

    private static boolean blank(@Nullable String value) {
        return value == null || value.isBlank();
    }

    private static String strip(@Nullable String value) {
        return value == null ? "" : value.strip();
    }

    /**
     * 수령인 폼의 지금 값. 빈 칸은 빈 글자다.
     *
     * @param name
     *            성명
     * @param department
     *            소속 부서명
     * @param phone
     *            전화번호
     * @param faxStatus
     *            팩스번호가 있는지, 없는지, 아직 고르지 않았는지
     * @param fax
     *            팩스번호(번호 있음일 때)
     * @param faxNoneReason
     *            팩스가 없는 사유(팩스 없음일 때)
     * @param email
     *            이메일
     * @param address
     *            우편물을 받을 주소
     * @param noDepartment
     *            소속 부서가 없어 대표가 직접 받는다고 골랐는지. 참이면 소속 부서는 "대표"다
     * @param complete
     *            다 적었는지(공개 페이지에 수령인이 보이는지)
     * @param publicPath
     *            공개 페이지 "저작권 보호 안내"의 주소
     * @param version
     *            읽은 값의 표시. 바꿀 때 그대로 돌려준다(다른 사람이 먼저 바꿨으면 409)
     */
    public record CopyrightAgentAdminView(String name, String department, String phone, CopyrightFaxStatus faxStatus,
            String fax, String faxNoneReason, String email, String address, boolean noDepartment, boolean complete,
            String publicPath,
            String version) {
    }

    /**
     * 수령인 폼을 바꾸는 요청. 빈 칸은 저장한 값을 지운다.
     *
     * @param name
     *            성명
     * @param department
     *            소속 부서명
     * @param phone
     *            전화번호
     * @param faxStatus
     *            팩스번호 있음({@code NUMBER}) / 팩스 없음({@code NONE}). 없으면 고르지 않음
     * @param fax
     *            팩스번호. 번호 있음이면 필수
     * @param faxNoneReason
     *            팩스가 없는 사유. 팩스 없음이면 필수
     * @param email
     *            이메일
     * @param address
     *            우편물을 받을 주소
     * @param version
     *            화면이 읽은 값의 표시({@link CopyrightAgentAdminView#version()})
     * @param noDepartment
     *            소속 부서가 없어 대표가 직접 받는지. 참이면 소속 부서 칸의 값은 보지 않고 "대표"로 채운다. 없으면 거짓
     */
    public record CopyrightAgentUpdateRequest(@Nullable String name, @Nullable String department,
            @Nullable String phone, @Nullable CopyrightFaxStatus faxStatus, @Nullable String fax,
            @Nullable String faxNoneReason, @Nullable String email, @Nullable String address,
            @NotNull String version, @Nullable Boolean noDepartment) {
    }
}
