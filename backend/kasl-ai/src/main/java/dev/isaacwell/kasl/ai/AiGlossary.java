package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.settings.SettingType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 번역 초안의 용어집: 낱말 쌍(원문 → 언어별 번역)과 번역하지 않을 말. 설정 저장소({@link AiSettings#GLOSSARY_NAME})에 두고 관리자 화면에서 고친다.
 * {@code kasl.ai.translation.glossary}·{@code keep}(yaml)은 처음 값이다.
 *
 * @param terms
 *            낱말 쌍. 번역할 글에 나오는 말만 공급자로 보낸다
 * @param keep
 *            번역하지 않고 그대로 둘 말(회사·단체 이름 등). 가명 기호로 바꿔 보내고 되돌린다
 */
public record AiGlossary(List<Term> terms, List<String> keep) {

    /** 낱말 쌍의 최대 수. */
    public static final int MAX_TERMS = 300;

    /** 번역하지 않을 말의 최대 수. */
    public static final int MAX_KEEP = 100;

    /** 말 하나의 최대 길이. */
    public static final int MAX_TEXT = 100;

    private static final Pattern LOCALE = Pattern.compile("[a-z]{2,3}(-[A-Za-z0-9]{2,8})*");

    public AiGlossary {
        terms = List.copyOf(terms);
        keep = List.copyOf(keep);
    }

    /**
     * 낱말 쌍 하나.
     *
     * @param term
     *            원문의 말
     * @param translations
     *            언어(BCP 47)별 번역
     */
    public record Term(String term, Map<String, String> translations) {

        public Term {
            translations = Map.copyOf(translations);
        }
    }

    /** 설정 파일의 처음 값. */
    public static AiGlossary of(AiProperties.Translation translation) {
        List<Term> terms = new ArrayList<>();
        for (AiProperties.GlossaryTerm term : translation.glossaryOrEmpty()) {
            terms.add(new Term(term.term(), term.translations()));
        }
        return new AiGlossary(terms, translation.keepOrEmpty());
    }

    /**
     * 값을 검사한다.
     *
     * @return 받아들일 수 없으면 이유의 메시지 키, 괜찮으면 {@code null}
     */
    public @Nullable String problem() {
        if (terms.size() > MAX_TERMS || keep.size() > MAX_KEEP) {
            return "kasl.ai.error.glossary.too-many";
        }
        for (Term term : terms) {
            if (term.term()
                    .isBlank()
                    || term.term()
                            .length() > MAX_TEXT) {
                return "kasl.ai.error.glossary.term";
            }
            for (Map.Entry<String, String> entry : term.translations()
                    .entrySet()) {
                if (!LOCALE.matcher(entry.getKey())
                        .matches() || entry.getValue()
                                .isBlank()
                        || entry.getValue()
                                .length() > MAX_TEXT) {
                    return "kasl.ai.error.glossary.translation";
                }
            }
        }
        for (String word : keep) {
            if (word.isBlank() || word.length() > MAX_TEXT) {
                return "kasl.ai.error.glossary.keep";
            }
        }
        return null;
    }

    /** 설정 저장소의 형식(JSON 객체 {@code {terms: [{term, translations}], keep: []}}). */
    public static final SettingType<AiGlossary> TYPE = new SettingType<>() {

        @Override
        public Object toJson(AiGlossary value) {
            List<Object> terms = new ArrayList<>();
            for (Term term : value.terms()) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("term", term.term());
                entry.put("translations", new LinkedHashMap<>(term.translations()));
                terms.add(entry);
            }
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("terms", terms);
            json.put("keep", new ArrayList<>(value.keep()));
            return json;
        }

        @Override
        public AiGlossary fromJson(Object json) {
            if (!(json instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("용어집은 JSON 객체여야 합니다");
            }
            List<Term> terms = new ArrayList<>();
            if (map.get("terms") instanceof List<?> list) {
                for (Object item : list) {
                    if (!(item instanceof Map<?, ?> entry) || !(entry.get("term") instanceof String term)
                            || !(entry.get("translations") instanceof Map<?, ?> translations)) {
                        throw new IllegalArgumentException("용어집의 낱말 쌍은 {term, translations} 형식이어야 합니다");
                    }
                    Map<String, String> byLocale = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> translation : translations.entrySet()) {
                        if (!(translation.getKey() instanceof String locale) || !(translation
                                .getValue() instanceof String text)) {
                            throw new IllegalArgumentException("translations는 언어를 키로, 번역한 말을 값으로 적은 객체여야 합니다");
                        }
                        byLocale.put(locale, text);
                    }
                    terms.add(new Term(term, byLocale));
                }
            } else if (map.get("terms") != null) {
                throw new IllegalArgumentException("terms는 배열이어야 합니다");
            }
            List<String> keep = new ArrayList<>();
            if (map.get("keep") instanceof List<?> list) {
                for (Object item : list) {
                    if (!(item instanceof String word)) {
                        throw new IllegalArgumentException("keep은 문자열의 배열이어야 합니다");
                    }
                    keep.add(word);
                }
            } else if (map.get("keep") != null) {
                throw new IllegalArgumentException("keep은 배열이어야 합니다");
            }
            return new AiGlossary(terms, keep);
        }
    };
}
