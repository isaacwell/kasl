package dev.isaacwell.kasl.settings.internal;

import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.internal.ReauthRequiredException;
import dev.isaacwell.kasl.settings.InvalidSettingValueException;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingForm;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingProblem;
import dev.isaacwell.kasl.settings.SettingSummary;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.settings.internal.SettingViews.SettingBasisItem;
import dev.isaacwell.kasl.settings.internal.SettingViews.SettingCell;
import dev.isaacwell.kasl.settings.internal.SettingViews.SettingFormItem;
import dev.isaacwell.kasl.settings.internal.SettingViews.SettingFormRequest;
import dev.isaacwell.kasl.settings.internal.SettingViews.SettingGroupItem;
import dev.isaacwell.kasl.settings.internal.SettingViews.SettingItem;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 사이트 설정의 관리자 API: 설정 저장소에 등록된 키의 목록, 값 바꾸기, 기본값으로 되돌리기.
 *
 * <p>
 * 권한 선언이 {@code @AuthenticatedOnly}인 이유: 누가 바꿀 수 있는지는 키마다 다르고({@link SettingKey#access()}), 애너테이션에는 고정된 권한만 적을 수 있다.
 * 그래서 여기서 키 정의를 읽어 직접 검사한다: 권한이 없으면 403, 재인증이 필요한 키인데 재인증이 유효하지 않으면 403 {@code reauth-required}다. 목록에는 이 관리자가 바꿀 수 있는
 * 키만 나온다. 사유 필수, 값 검증, 법정 하한, 감사 기록은 {@link Settings}가 한다.
 *
 * <p>
 * 코드만 쓰는 내부 키({@link SettingKey#internal()})는 없는 키처럼 다룬다(404).
 */
@RestController
public class SettingController {

    /** 사이트 설정의 주소. */
    public static final String BASE = "/api/admin/settings";

    private static final String LABEL_PREFIX = "kasl.settings.key.";

    private final Settings settings;

    private final AdminPermissionEvaluator evaluator;

    private final KaslLocales locales;

    private final MessageSource messages;

    private final Set<String> retentionKeys;

    /**
     * @param settings
     *            설정 저장소
     * @param evaluator
     *            권한 판정(재인증이 유효한지)
     * @param locales
     *            켠 언어
     * @param messages
     *            문구 사전(키의 표시 이름)
     * @param retentionKeys
     *            개인정보의 보관 기간을 정하는 설정의 이름. 안내에 처리방침의 새 버전을 시행하라는 문장을 덧붙인다
     */
    public SettingController(Settings settings, AdminPermissionEvaluator evaluator, KaslLocales locales,
            MessageSource messages, Set<String> retentionKeys) {
        this.settings = settings;
        this.retentionKeys = Set.copyOf(retentionKeys);
        this.evaluator = evaluator;
        this.locales = locales;
        this.messages = messages;
    }

    /**
     * 이 관리자가 바꿀 수 있는 설정 키와 지금 값(등록한 순서). 키마다 들어가는 묶음(탭)이 함께 나온다. 바꿀 수 있는 키가 없으면 빈 목록이다.
     */
    @GetMapping(BASE)
    @AuthenticatedOnly
    List<SettingItem> list(@CurrentAdmin AdminPrincipal admin) {
        List<SettingItem> items = new ArrayList<>();
        for (SettingKey<?> key : settings.keys()) {
            if (!key.internal() && allowed(admin, key)) {
                items.add(toItem(key));
            }
        }
        return items;
    }

    /**
     * 값을 바꾼다. 변경 전후 값과 사유가 감사 로그에 남는다. 값이 그대로면 아무것도 바뀌지 않는다.
     *
     * @throws NotFoundException
     *             등록하지 않은 키일 때
     * @throws ForbiddenException
     *             이 키를 바꿀 권한이 없을 때
     * @throws SettingReadOnlyException
     *             전용 API로만 바꾸는 키일 때(409 {@code setting-read-only})
     * @throws ReauthRequiredException
     *             재인증이 필요한 키인데 재인증이 유효하지 않을 때
     * @throws InvalidInputException
     *             값의 형식이 다르거나 검증을 통과하지 못했을 때({@code value}), 사유가 없을 때({@code reason}), 언어 지정이 맞지 않을 때({@code locale})
     */
    @PutMapping(BASE + "/{key}")
    @AuthenticatedOnly
    SettingItem update(@CurrentAdmin AdminPrincipal admin, @PathVariable String key,
            @Valid @RequestBody SettingUpdateRequest body, HttpServletRequest request) {
        SettingKey<?> definition = requireChangeable(admin, key, request);
        Object value = body.value();
        if (value == null) {
            throw InvalidInputException.of("value", "kasl.settings.error.value-required");
        }
        String locale = resolveLocale(definition, body.locale());
        SettingChange change = new SettingChange(blankToNull(body.reason()), body.version());
        try {
            store(definition, locale, value, change);
        } catch (InvalidSettingValueException e) {
            throw toInvalidInput(e);
        }
        return toItem(definition);
    }

    /**
     * 저장된 값을 지워 기본값으로 되돌린다. 감사 로그에 남는다. 저장된 값이 없으면 아무것도 바뀌지 않는다.
     */
    @DeleteMapping(BASE + "/{key}")
    @AuthenticatedOnly
    SettingItem reset(@CurrentAdmin AdminPrincipal admin, @PathVariable String key,
            @Valid @RequestBody(required = false) @Nullable SettingResetRequest body, HttpServletRequest request) {
        SettingKey<?> definition = requireChangeable(admin, key, request);
        String locale = resolveLocale(definition, body == null ? null : body.locale());
        SettingChange change = new SettingChange(body == null ? null : blankToNull(body.reason()),
                body == null ? null : body.version());
        try {
            settings.reset(definition, locale, change);
        } catch (InvalidSettingValueException e) {
            throw toInvalidInput(e);
        }
        return toItem(definition);
    }

    /**
     * 묶음 폼의 키를 한 번에 바꾼다. 한 트랜잭션이라 하나라도 거부되면 아무것도 바뀌지 않는다. 감사 기록은 키마다 남고 사유는 모두 같다. 값이 그대로인 키는 쓰지 않는다.
     *
     * @return 폼의 키 모두의 지금 값(등록한 순서)
     * @throws NotFoundException
     *             그런 폼이 없을 때
     * @throws ForbiddenException
     *             폼의 키 하나라도 바꿀 권한이 없을 때
     * @throws ReauthRequiredException
     *             재인증이 필요한 키가 있는데 재인증이 유효하지 않을 때
     * @throws InvalidInputException
     *             값이 빠졌거나 폼에 없는 키가 있을 때({@code values}), 값의 형식이 다르거나 검증·법정 기준을 지키지 못했을 때(필드 이름은 그 키의 이름), 사유가 없을
     *             때({@code reason})
     */
    @PutMapping(BASE + "/forms/{form}")
    @AuthenticatedOnly
    List<SettingItem> updateForm(@CurrentAdmin AdminPrincipal admin, @PathVariable String form,
            @Valid @RequestBody SettingFormRequest body, HttpServletRequest request) {
        List<SettingKey<?>> keys = new ArrayList<>();
        for (SettingKey<?> key : settings.keys()) {
            SettingForm keyForm = key.form();
            if (!key.internal() && keyForm != null && keyForm.id()
                    .equals(form)) {
                keys.add(key);
            }
        }
        if (keys.isEmpty()) {
            throw new NotFoundException();
        }
        boolean reauth = false;
        boolean reasonRequired = false;
        for (SettingKey<?> key : keys) {
            if (!allowed(admin, key)) {
                throw new ForbiddenException();
            }
            reauth = reauth || key.requiresReauthentication();
            reasonRequired = reasonRequired || key.requiresReason();
        }
        if (reauth) {
            requireReauthentication(request);
        }
        Map<String, SettingKey<?>> byName = new LinkedHashMap<>();
        for (SettingKey<?> key : keys) {
            byName.put(key.name(), key);
        }
        for (String name : body.values()
                .keySet()) {
            if (!byName.containsKey(name)) {
                throw InvalidInputException.of("values", "kasl.settings.error.unknown-form-key");
            }
        }
        String reason = blankToNull(body.reason());
        List<FieldMessage> errors = new ArrayList<>();
        List<Settings.Assignment<?>> assignments = new ArrayList<>();
        for (SettingKey<?> key : keys) {
            Settings.Assignment<?> assignment = assignment(key, body, errors);
            if (assignment != null) {
                assignments.add(assignment);
            }
        }
        if (reasonRequired && reason == null) {
            errors.add(FieldMessage.of("reason", InvalidSettingValueException.REASON_REQUIRED));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        try {
            settings.setAll(assignments, reason);
        } catch (InvalidSettingValueException e) {
            String field = InvalidSettingValueException.REASON_REQUIRED.equals(e.messageKey())
                    ? "reason"
                    : e
                            .keyName();
            throw InvalidInputException.of(field, e.messageKey(), e.arguments()
                    .toArray());
        }
        List<SettingItem> items = new ArrayList<>();
        for (SettingKey<?> key : keys) {
            items.add(toItem(key));
        }
        return items;
    }

    /** 폼의 한 칸을 읽고 검사한다. 거부하면 {@code errors}에 더하고 {@code null}. */
    private <T> Settings.@Nullable Assignment<T> assignment(SettingKey<T> key, SettingFormRequest body,
            List<FieldMessage> errors) {
        Object json = body.values()
                .get(key.name());
        if (json == null) {
            errors.add(FieldMessage.of(key.name(), "kasl.settings.error.value-required"));
            return null;
        }
        T value;
        try {
            value = key.type()
                    .fromJson(json);
        } catch (IllegalArgumentException e) {
            errors.add(FieldMessage.of(key.name(), "kasl.settings.error.invalid-value"));
            return null;
        }
        SettingProblem invalid = key.problem(value);
        if (invalid != null) {
            errors.add(new FieldMessage(key.name(), invalid.messageKey(), invalid.arguments()));
            return null;
        }
        if (!ComplianceValidator.violations(key.complianceChecks(value))
                .isEmpty()) {
            errors.add(FieldMessage.of(key.name(), InvalidSettingValueException.COMPLIANCE));
            return null;
        }
        return new Settings.Assignment<>(key, value, body.versions()
                .get(key.name()));
    }

    private void requireReauthentication(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext()
                .getAuthentication();
        if (authentication == null || !evaluator.isRecentlyReauthenticated(authentication, request)) {
            throw new ReauthRequiredException();
        }
    }

    private SettingKey<?> requireChangeable(AdminPrincipal admin, String name, HttpServletRequest request) {
        SettingKey<?> key = settings.findKey(name)
                .filter(found -> !found.internal())
                .orElseThrow(NotFoundException::new);
        if (!allowed(admin, key)) {
            throw new ForbiddenException();
        }
        if (key.readOnly()) {
            // 전용 API가 자기 검사(지금 접속한 IP가 막히지 않는지 등)를 거쳐 바꾸는 키다. 이 길로는 그 검사를 건너뛰게 된다.
            throw new SettingReadOnlyException();
        }
        if (key.requiresReauthentication()) {
            requireReauthentication(request);
        }
        return key;
    }

    private static boolean allowed(AdminPrincipal admin, SettingKey<?> key) {
        SettingAccess access = key.access();
        if (admin.superAdmin()) {
            return true;
        }
        String permission = access.permission();
        if (access.superAdminOnly() || permission == null) {
            return false;
        }
        AdminPermission required = AdminPermission.parse(permission);
        return admin.has(required.menu(), required.action());
    }

    /** 언어별 값을 갖는 키는 켠 언어만 받는다(없으면 기본 언어). 그렇지 않은 키에 언어를 주면 {@link Settings}가 거부한다. */
    private @Nullable String resolveLocale(SettingKey<?> key, @Nullable String requested) {
        String tag = blankToNull(requested);
        if (!key.localized()) {
            return tag;
        }
        if (tag == null) {
            return locales.defaultLocale()
                    .toLanguageTag();
        }
        Locale locale = locales.find(tag)
                .orElseThrow(() -> InvalidInputException.of("locale", InvalidSettingValueException.LOCALE));
        return locale.toLanguageTag();
    }

    private <T> void store(SettingKey<T> key, @Nullable String locale, Object json, SettingChange change) {
        T value;
        try {
            value = key.type()
                    .fromJson(json);
        } catch (IllegalArgumentException e) {
            throw InvalidInputException.of("value", "kasl.settings.error.invalid-value");
        }
        settings.set(key, locale, value, change);
    }

    private <T> SettingItem toItem(SettingKey<T> key) {
        List<SettingCell> cells = new ArrayList<>();
        if (key.localized()) {
            for (String tag : locales.tags()) {
                cells.add(toCell(key, tag));
            }
        } else {
            cells.add(toCell(key, null));
        }
        SettingAccess access = key.access();
        String label = messages.getMessage(LABEL_PREFIX + key.name() + ".label", null, key.name(),
                KaslLocales.ADMIN_LOCALE);
        String help = messages.getMessage(LABEL_PREFIX + key.name() + ".help", null, null, KaslLocales.ADMIN_LOCALE);
        if (retentionKeys.contains(key.name())) {
            String notice = optionalMessage("kasl.settings.retention-in-policy");
            help = help == null || help.isBlank() || notice == null ? notice : help + " " + notice;
        }
        String moreHelp = optionalMessage(LABEL_PREFIX + key.name() + ".help.more");
        SettingBasisItem basis = toBasis(LABEL_PREFIX + key.name() + ".help.basis.");
        SettingGroup group = key.group();
        String title = messages.getMessage(group.titleKey(), null, group.id(), KaslLocales.ADMIN_LOCALE);
        SettingGroupItem groupItem = new SettingGroupItem(group.id(), title == null ? group.id() : title,
                group.order());
        Map<String, String> optionLabels = new LinkedHashMap<>();
        // 참·거짓 값도 이름을 붙일 수 있다(예: 이미지 보내기의 보냄·보내지 않음). 없으면 화면이 사용·사용하지 않음으로 보인다
        List<String> options = "boolean".equals(key.type()
                .format())
                        ? List.of("true", "false")
                        : key.type()
                                .options();
        for (String option : options) {
            String optionLabel = messages.getMessage(LABEL_PREFIX + key.name() + ".option." + option, null, null,
                    KaslLocales.ADMIN_LOCALE);
            if (optionLabel != null) {
                optionLabels.put(option, optionLabel);
            }
        }
        String unit = messages.getMessage(LABEL_PREFIX + key.name() + ".unit", null, null, KaslLocales.ADMIN_LOCALE);
        SettingForm form = key.form();
        SettingFormItem formItem = form == null ? null : toFormItem(form);
        return new SettingItem(key.name(), label == null ? key.name() : label, help, moreHelp, basis, groupItem, key
                .type()
                .format(),
                key.type()
                        .options(),
                optionLabels,
                key.localized(), access.superAdminOnly(), access.permission(), key.requiresReauthentication(),
                key.requiresReason(), key.readOnly(), key.required(), key.type()
                        .toJson(settings.defaultValue(key)),
                cells, key.min(), key.max(), unit, key.screen(), formItem);
    }

    private SettingFormItem toFormItem(SettingForm form) {
        String title = messages.getMessage(form.titleKey(), null, form.id(), KaslLocales.ADMIN_LOCALE);
        String help = optionalMessage(form.helpKey());
        String basis = optionalMessage(form.basisKey());
        String inactive = optionalMessage(form.inactiveKey());
        List<String> basisLines = basis == null
                ? List.of()
                : basis.lines()
                        .map(String::strip)
                        .filter(line -> !line.isEmpty())
                        .toList();
        return new SettingFormItem(form.id(), title == null ? form.id() : title, help, basisLines, inactive);
    }

    /** 안내의 법 근거: 법령 이름·조항·요약·원문 주소가 모두 있을 때만 */
    private @Nullable SettingBasisItem toBasis(String prefix) {
        String law = optionalMessage(prefix + "law");
        String article = optionalMessage(prefix + "article");
        String summary = optionalMessage(prefix + "summary");
        String href = optionalMessage(prefix + "href");
        if (law == null || article == null || summary == null || href == null) {
            return null;
        }
        return new SettingBasisItem(law, article, summary, href);
    }

    private @Nullable String optionalMessage(@Nullable String key) {
        return key == null ? null : messages.getMessage(key, null, null, KaslLocales.ADMIN_LOCALE);
    }

    private <T> SettingCell toCell(SettingKey<T> key, @Nullable String locale) {
        SettingValue<T> value = settings.find(key, locale);
        SettingSummary summary = key.summarize(value.value());
        String summaryText = summary == null
                ? null
                : messages.getMessage(summary.messageKey(), summary.arguments()
                        .toArray(), summary.messageKey(), KaslLocales.ADMIN_LOCALE);
        return new SettingCell(locale, key.type()
                .toJson(value.value()), value.stored(), value.version(), value.updatedAt(), summaryText);
    }

    private static InvalidInputException toInvalidInput(InvalidSettingValueException e) {
        String field = switch (e.messageKey()) {
            case InvalidSettingValueException.REASON_REQUIRED -> "reason";
            case InvalidSettingValueException.LOCALE -> "locale";
            default -> "value";
        };
        return InvalidInputException.of(field, e.messageKey(), e.arguments()
                .toArray());
    }

    private static @Nullable String blankToNull(@Nullable String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
