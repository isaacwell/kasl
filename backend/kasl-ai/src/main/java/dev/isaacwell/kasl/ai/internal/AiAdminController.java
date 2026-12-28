package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiEditTarget;
import dev.isaacwell.kasl.ai.AiGateway;
import dev.isaacwell.kasl.ai.AiGlossary;
import dev.isaacwell.kasl.ai.AiProperties;
import dev.isaacwell.kasl.ai.AiRequest;
import dev.isaacwell.kasl.ai.AiResult;
import dev.isaacwell.kasl.ai.AiSettings;
import dev.isaacwell.kasl.ai.AiTask;
import dev.isaacwell.kasl.html.PersonalDataKind;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiAdminLimitView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiAltTextRequest;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiAltTextView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiGlossaryTermView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiGlossaryUpdateRequest;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiGlossaryView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiTargetRequest;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiStatusView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiTaskOutput;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiTaskRunRequest;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiTranslationRequest;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiTaskRunView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiTaskView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiUsageView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import jakarta.validation.Valid;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 관리자 API. 결과는 모두 제안이다: 이 API는 글이나 파일의 설명을 저장하지 않는다.
 *
 * <p>
 * 로그인한 관리자면 부를 수 있고, 작업마다 정한 권한은 게이트웨이가 확인한다(권한 밖의 작업은 403, 목록에도 나오지 않는다).
 */
@RestController
public class AiAdminController {

    /** AI API의 주소. */
    public static final String BASE = "/api/admin/ai";

    private final AiGateway gateway;

    private final AltTexts altTexts;

    private final AiUsageReports reports;

    private final AiUsageRepository usage;

    private final AiProperties properties;

    private final Settings settings;

    private final AiTranslations translations;

    private final AiSettings aiSettings;

    private final KaslLocales locales;

    private final Set<String> internalTasks;

    private final BooleanSupplier visitorBlockedByPrivacy;

    /**
     * 만든다.
     *
     * @param internalTasks
     *            범용 실행 API로 부를 수 없는 작업(전용 API가 있는 것: 대체 텍스트, 번역 초안)
     * @param visitorBlockedByPrivacy
     *            방문자 AI를 켰는데 그것을 다루는 처리방침이 시행 중이 아니라 질문을 받지 않고 있는지
     */
    public AiAdminController(AiGateway gateway, AltTexts altTexts, AiUsageReports reports, AiUsageRepository usage,
            AiProperties properties, Settings settings, AiSettings aiSettings, AiTranslations translations,
            KaslLocales locales, Set<String> internalTasks, BooleanSupplier visitorBlockedByPrivacy) {
        this.visitorBlockedByPrivacy = visitorBlockedByPrivacy;
        this.internalTasks = Set.copyOf(internalTasks);
        this.translations = translations;
        this.aiSettings = aiSettings;
        this.locales = locales;
        this.gateway = gateway;
        this.altTexts = altTexts;
        this.reports = reports;
        this.usage = usage;
        this.properties = properties;
        this.settings = settings;
    }

    /**
     * AI의 상태와 이 관리자가 쓸 수 있는 작업. 화면은 {@code available}이 거짓이면 AI 버튼을 그리지 않는다.
     */
    @GetMapping(BASE + "/status")
    @AuthenticatedOnly
    AiStatusView status(@CurrentAdmin AdminPrincipal admin) {
        List<AiTaskView> tasks = new ArrayList<>();
        for (AiTask task : gateway.tasksFor(admin)) {
            AiTaskOutput output = task.outputSchema() != null
                    ? AiTaskOutput.JSON
                    : task.htmlOutput() ? AiTaskOutput.HTML : AiTaskOutput.TEXT;
            tasks.add(new AiTaskView(task.key(), reports.label(task.key()), task.inputs(), output, task.htmlFields()
                    .stream()
                    .sorted()
                    .toList(), task.maxInputChars(), task.adminApi(),
                    task.permission()
                            .editTarget()));
        }
        boolean enabled = properties.enabled();
        return new AiStatusView(enabled, enabled && settings.get(AiSettings.PAUSED), gateway.available(), enabled
                ? properties.provider()
                : null, tasks,
                new AiAdminLimitView(Math.toIntExact(settings.get(aiSettings.adminDailyRequests())), enabled
                        ? usage.requestsToday(admin.id())
                        : 0),
                visitorBlockedByPrivacy.getAsBoolean());
    }

    /**
     * 작업 하나를 실행한다.
     *
     * @throws NotFoundException
     *             없는 작업이거나 이 API로 부를 수 없는 작업일 때
     */
    @PostMapping(BASE + "/tasks/{key}/run")
    @AuthenticatedOnly
    AiTaskRunView run(@CurrentAdmin AdminPrincipal admin, @PathVariable String key,
            @Valid @RequestBody AiTaskRunRequest body) {
        if (internalTasks.contains(key)) {
            throw new NotFoundException();
        }
        AiResult result = gateway.run(AiRequest.builder(key, admin)
                .inputs(body.input())
                .target(target(body.target()))
                .personalDataConfirmed(Boolean.TRUE.equals(body.personalDataConfirmed()))
                .build());
        return new AiTaskRunView(result.task(), result.promptVersion(), result.text(), result.data(), true, result
                .provider(), result.model(), names(result.maskedPersonalData()),
                names(result
                        .confirmedPersonalData()));
    }

    /**
     * 이미지의 대체 텍스트 후보. 저장하지 않는다: 관리자가 확인하고 고쳐서 글의 저장 요청에 넣는다. 사이트 설정으로 켰을 때만 쓰고, 누를 때마다 이미지 전송을 확인받는다.
     */
    @PostMapping(BASE + "/alt-text")
    @AuthenticatedOnly
    AiAltTextView altText(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody AiAltTextRequest body) {
        return altTexts.suggest(admin, body.fileId(), body.context(), Boolean.TRUE.equals(body
                .personalDataConfirmed()), target(body.target()), Boolean.TRUE.equals(body.imageSendConfirmed()));
    }

    /**
     * 번역 용어집. 화면은 낱말 쌍(원문 → 언어별 번역)과 번역하지 않을 말을 보여 준다.
     */
    @GetMapping(BASE + "/glossary")
    @RequiresPermission(menu = AiSettings.GLOSSARY_MENU, action = PermissionAction.VIEW)
    AiGlossaryView glossary(@CurrentAdmin AdminPrincipal admin) {
        return glossaryView(admin);
    }

    /**
     * 번역 용어집을 고친다. 바꾼 기록은 설정 저장소의 감사 기록에 남는다. 처음 값은 설정 파일({@code kasl.ai.translation})이다.
     */
    @PutMapping(BASE + "/glossary")
    @RequiresPermission(menu = AiSettings.GLOSSARY_MENU, action = PermissionAction.UPDATE)
    AiGlossaryView updateGlossary(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody AiGlossaryUpdateRequest body) {
        List<FieldMessage> errors = glossaryErrors(body);
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        List<AiGlossary.Term> terms = new ArrayList<>();
        for (AiGlossaryTermView term : body.terms()) {
            Map<String, String> translated = new LinkedHashMap<>();
            term.translations()
                    .forEach((locale, text) -> {
                        if (!text.isBlank()) {
                            translated.put(locale, text.strip());
                        }
                    });
            terms.add(new AiGlossary.Term(term.term()
                    .strip(), translated));
        }
        List<String> keep = body.keep()
                .stream()
                .map(String::strip)
                .filter(word -> !word.isEmpty())
                .toList();
        SettingChange change = body.version() == null
                ? SettingChange.withoutReason()
                : SettingChange.withoutReason()
                        .expectingVersion(body.version());
        settings.set(aiSettings.glossary(), new AiGlossary(terms, keep), change);
        return glossaryView(admin);
    }

    /**
     * 용어집의 칸마다 오류를 찾는다. 화면이 오류를 그 칸에 잇도록 field에 행 번호를 싣는다: {@code terms[2].term}, {@code terms[2].translations[en]},
     * {@code keep[0]}, 수가 넘치면 {@code terms}. 요청 검사(@Valid)가 내는 칸 이름과 같은 모양이다. 같은 원문의 말이 두 번 나오면 뒤의 것이 오류다.
     */
    private static List<FieldMessage> glossaryErrors(AiGlossaryUpdateRequest body) {
        List<FieldMessage> errors = new ArrayList<>();
        if (body.terms()
                .size() > AiGlossary.MAX_TERMS
                || body.keep()
                        .size() > AiGlossary.MAX_KEEP) {
            errors.add(FieldMessage.of("terms", "kasl.ai.error.glossary.too-many"));
            return errors;
        }
        Set<String> seen = new HashSet<>();
        for (int index = 0; index < body.terms()
                .size(); index++) {
            AiGlossaryTermView term = body.terms()
                    .get(index);
            String text = term.term()
                    .strip();
            if (text.isEmpty() || text.length() > AiGlossary.MAX_TEXT) {
                errors.add(FieldMessage.of("terms[" + index + "].term", "kasl.ai.error.glossary.term"));
            } else if (!seen.add(text.toLowerCase(Locale.ROOT))) {
                errors.add(FieldMessage.of("terms[" + index + "].term", "kasl.ai.error.glossary.duplicate"));
            }
            for (Map.Entry<String, String> entry : term.translations()
                    .entrySet()) {
                if (entry.getValue()
                        .strip()
                        .length() > AiGlossary.MAX_TEXT) {
                    errors.add(FieldMessage.of("terms[" + index + "].translations[" + entry.getKey() + "]",
                            "kasl.ai.error.glossary.translation"));
                }
            }
        }
        for (int index = 0; index < body.keep()
                .size(); index++) {
            if (body.keep()
                    .get(index)
                    .strip()
                    .length() > AiGlossary.MAX_TEXT) {
                errors.add(FieldMessage.of("keep[" + index + "]", "kasl.ai.error.glossary.keep"));
            }
        }
        return errors;
    }

    private AiGlossaryView glossaryView(AdminPrincipal admin) {
        SettingValue<AiGlossary> value = settings.find(aiSettings.glossary(), null);
        List<AiGlossaryTermView> terms = new ArrayList<>();
        for (AiGlossary.Term term : value.value()
                .terms()) {
            terms.add(new AiGlossaryTermView(term.term(), new TreeMap<>(term.translations())));
        }
        List<String> targetLocales = new ArrayList<>();
        for (String tag : locales.tags()) {
            if (!tag.equals(locales.defaultLocale()
                    .toLanguageTag())) {
                targetLocales.add(tag);
            }
        }
        return new AiGlossaryView(terms, value.value()
                .keep(), targetLocales, admin.has(AiSettings.GLOSSARY_MENU, PermissionAction.UPDATE),
                value.stored()
                        ? value.version()
                        : null);
    }

    private static @Nullable AiEditTarget target(@Nullable AiTargetRequest target) {
        if (target == null) {
            return null;
        }
        if (!AiEditTarget.validMenu(target.menu())) {
            throw InvalidInputException.of("target.menu", "kasl.error.validation");
        }
        return new AiEditTarget(target.menu(), target.id());
    }

    /**
     * 번역 초안: 원문 글을 대상 언어로 번역한 제목·본문·이미지 설명의 <b>제안</b>. 저장하지 않는다. 사람이 확인하고 고쳐서
     * {@code POST /api/admin/translations/{type}/{id}/drafts} ({@code aiTranslated: true})로 임시 글을 만든다.
     */
    @PostMapping(BASE + "/translations/{type}/{id}/draft")
    @AuthenticatedOnly
    AiTranslations.TranslationSuggestion translate(@CurrentAdmin AdminPrincipal admin, @PathVariable String type,
            @PathVariable long id, @Valid @RequestBody AiTranslationRequest body) {
        return translations.suggest(admin, type, id, body.locale(), Boolean.TRUE.equals(body
                .personalDataConfirmed()));
    }

    /**
     * 월 사용량: 요청 수와 토큰 수(금액은 공급자의 콘솔에서 본다).
     *
     * @param month
     *            달({@code YYYY-MM}). 없으면 이번 달
     */
    @GetMapping(BASE + "/usage")
    @SuperAdminOnly
    AiUsageView usage(@RequestParam(required = false) @Nullable String month) {
        if (month == null || month.isBlank()) {
            return reports.month(reports.currentMonth());
        }
        try {
            return reports.month(YearMonth.parse(month));
        } catch (DateTimeException e) {
            throw InvalidInputException.of("month", "kasl.ai.error.month");
        }
    }

    private static List<String> names(List<PersonalDataKind> kinds) {
        List<String> names = new ArrayList<>();
        for (PersonalDataKind kind : kinds) {
            names.add(kind.name());
        }
        return names;
    }
}
