package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiGateway;
import dev.isaacwell.kasl.ai.AiGlossary;
import dev.isaacwell.kasl.ai.AiRequest;
import dev.isaacwell.kasl.ai.AiResult;
import dev.isaacwell.kasl.ai.AiSettings;
import dev.isaacwell.kasl.ai.internal.AiExceptions.AiInvalidOutputException;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.html.PersonalDataKind;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.Translations.Original;
import dev.isaacwell.kasl.publishing.Translations;
import dev.isaacwell.kasl.settings.Settings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 번역 초안 ("번역 만들기"의 AI 번역).
 *
 * <p>
 * 원문 글을 읽어(코어의 {@link Translations#original}: 그 종류의 "보기"와 "만들기" 권한이 함께 있어야 한다) 대상 언어로 번역한 제목, 본문, 이미지 설명을 <b>제안으로만</b>
 * 돌려준다. 저장하지 않는다: 사람이 확인하고 고친 뒤 {@code POST /api/admin/translations/{type}/{id}/drafts}({@code aiTranslated: true})로 임시
 * 글을 만들고, 공개도 따로 사람이 한다.
 * <ul>
 * <li><b>용어집</b>(설정 저장소 {@code kasl.ai.translation.glossary}, 관리자 화면에서 고친다): 원문에 나오는 말만 "원문 => 번역"으로 보낸다.
 * <li><b>가명 처리</b>(용어집의 번역하지 않을 말): 번역하지 않을 말은 임시 기호로 바꿔 보내고 돌려받아 되돌린다.
 * <li><b>개인정보</b>: 원문은 작업의 규칙(확인 뒤 전송)을 따른다.
 * <li>이미지 설명(alt)도 언어마다 다르게 써야 하므로 함께 번역한다. 본문의 이미지 연결이 빠지면 쓸 수 없는 응답으로 본다.
 * </ul>
 */
public class AiTranslations {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private final AiGateway gateway;

    private final Translations translations;

    private final Settings settings;

    private final AiSettings aiSettings;

    private final KaslLocales locales;

    public AiTranslations(AiGateway gateway, Translations translations, Settings settings, AiSettings aiSettings,
            KaslLocales locales) {
        this.gateway = gateway;
        this.translations = translations;
        this.settings = settings;
        this.aiSettings = aiSettings;
        this.locales = locales;
    }

    /**
     * 번역 초안.
     *
     * @param title
     *            번역한 제목
     * @param bodyHtml
     *            번역한 본문(정화를 거친 HTML)
     * @param images
     *            본문 이미지마다의 설명(번역했거나 원문 그대로)
     * @param glossaryApplied
     *            적용한 용어집의 원문 말
     * @param keptTerms
     *            번역하지 않고 둔 말
     */
    public record TranslationSuggestion(String type, long id, String sourceLocale, String targetLocale, String title,
            String bodyHtml, List<ImageSuggestion> images, List<String> glossaryApplied, List<String> keptTerms,
            boolean aiGenerated, String provider, String model, List<String> maskedPersonalData,
            List<String> confirmedPersonalData) {
    }

    /**
     * 이미지 하나의 설명 제안. 그대로 글 만들기 요청의 {@code body.images}에 넣는다(고쳐서).
     *
     * @param translated
     *            번역한 것이다. 거짓이면 원문의 설명을 그대로 둔 것이라 사람이 직접 써야 한다
     */
    public record ImageSuggestion(String fileId, AltState altState, String alt, String longDescription,
            boolean translated) {
    }

    /**
     * 번역 초안을 만든다.
     *
     * @throws InvalidInputException
     *             {@code locale}: 켜지 않은 언어, 원문과 같은 언어
     */
    public TranslationSuggestion suggest(AdminPrincipal admin, String type, long id, String localeTag,
            boolean personalDataConfirmed) {
        Original original = translations.original(admin, type, id);
        Locale target = locales.find(localeTag)
                .orElseThrow(() -> InvalidInputException.of("locale", "kasl.error.unknown-locale"));
        String targetTag = target.toLanguageTag();
        if (original.locale()
                .equals(targetTag)) {
            throw InvalidInputException.of("locale", "kasl.ai.error.translate.target");
        }
        List<ImageDescriptionView> described = original.images()
                .stream()
                .filter(image -> image.altState() == AltState.DESCRIBED)
                .toList();
        String searchable = original.title() + "\n" + original.bodyHtml() + "\n" + described.stream()
                .map(image -> image.alt() + "\n" + image.longDescription())
                .reduce("", (left, right) -> left + "\n" + right);

        List<String> glossaryApplied = new ArrayList<>();
        StringBuilder glossary = new StringBuilder();
        AiGlossary saved = settings.get(aiSettings.glossary());
        for (AiGlossary.Term term : saved.terms()) {
            String translated = lookup(term.translations(), target);
            if (translated != null && searchable.contains(term.term())) {
                glossary.append(term.term())
                        .append(" => ")
                        .append(translated)
                        .append('\n');
                glossaryApplied.add(term.term());
            }
        }
        List<String> kept = new ArrayList<>();
        for (String keep : saved.keep()) {
            if (!keep.isBlank() && searchable.contains(keep)) {
                kept.add(keep);
            }
        }

        ArrayNode imageList = JSON.createArrayNode();
        for (ImageDescriptionView image : described) {
            ObjectNode entry = imageList.addObject();
            entry.put("fileId", image.fileId());
            entry.put("alt", image.alt());
            entry.put("longDescription", image.longDescription());
        }
        AiRequest.Builder request = AiRequest.builder(AiFeature.TASK_TRANSLATE, admin)
                .input("title", original.title())
                .input("body", original.bodyHtml())
                .input("images", JSON.writeValueAsString(imageList))
                .input("glossary", glossary.toString())
                .input("language", targetTag + " (" + target.getDisplayName(Locale.ENGLISH) + ")")
                .personalDataConfirmed(personalDataConfirmed);
        for (String keep : kept) {
            request.pseudonym(keep);
        }
        AiResult result = gateway.run(request.build());
        Map<String, Object> data = result.data();
        if (data == null || !(data.get("title") instanceof String title)
                || !(data.get("body") instanceof String body)) {
            throw new AiInvalidOutputException();
        }
        // 본문의 이미지 연결(파일 id)이 하나라도 빠진 번역은 쓸 수 없다.
        for (ImageDescriptionView image : original.images()) {
            if (original.bodyHtml()
                    .contains(image.fileId()) && !body.contains(image.fileId())) {
                throw new AiInvalidOutputException();
            }
        }
        Map<String, Map<String, String>> returned = new LinkedHashMap<>();
        if (data.get("images") instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map && map.get("fileId") instanceof String fileId
                        && map.get("alt") instanceof String alt
                        && map.get("longDescription") instanceof String longText) {
                    returned.put(fileId, Map.of("alt", alt, "longDescription", longText));
                }
            }
        }
        List<ImageSuggestion> images = new ArrayList<>();
        for (ImageDescriptionView image : original.images()) {
            Map<String, String> translated = image.altState() == AltState.DESCRIBED
                    ? returned.get(image.fileId())
                    : null;
            if (translated == null) {
                images.add(new ImageSuggestion(image.fileId(), image.altState(), image.alt(), image
                        .longDescription(), false));
            } else {
                images.add(new ImageSuggestion(image.fileId(), AltState.DESCRIBED, clamp(translated.get("alt"),
                        ImageDescriptionRequest.MAX_ALT),
                        clamp(translated.get("longDescription"),
                                ImageDescriptionRequest.MAX_LONG_DESCRIPTION),
                        true));
            }
        }
        Set<String> kinds = new LinkedHashSet<>();
        List<String> masked = new ArrayList<>();
        for (PersonalDataKind kind : result.maskedPersonalData()) {
            masked.add(kind.name());
        }
        for (PersonalDataKind kind : result.confirmedPersonalData()) {
            kinds.add(kind.name());
        }
        return new TranslationSuggestion(type, id, original.locale(), targetTag, title.strip(), body, images,
                glossaryApplied, kept, true, result.provider(), result.model(), masked, List.copyOf(kinds));
    }

    private static @Nullable String lookup(Map<String, String> translations, Locale target) {
        String exact = translations.get(target.toLanguageTag());
        if (exact != null && !exact.isBlank()) {
            return exact;
        }
        String language = translations.get(target.getLanguage());
        return language == null || language.isBlank() ? null : language;
    }

    private static String clamp(@Nullable String text, int max) {
        if (text == null) {
            return "";
        }
        String stripped = text.strip();
        return stripped.length() <= max ? stripped : stripped.substring(0, max);
    }
}
