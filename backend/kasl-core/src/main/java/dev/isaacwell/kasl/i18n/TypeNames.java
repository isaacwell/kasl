package dev.isaacwell.kasl.i18n;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 종류 키({@code example-post}, {@code member-post}, {@code reports})를 관리자 화면에 보일 이름("예시 글", "회원 글", "신고 처리")으로 바꾸는 공용
 * 도우미. 관리자 화면에는 종류 키 대신 이 이름을 보인다.
 *
 * <p>
 * 찾는 순서: 기능·모듈이 등록한 이름({@link TypeNameSource}: 콘텐츠 종류, 신고 대상, 자동 삭제 보류의 종류, 관리자 메뉴) → 문구 사전의 {@code kasl.type.<종류>}(감사
 * 기록의 대상처럼 이름을 따로 등록하지 않는 종류) → 종류 키 그대로. 이름은 관리자 화면의 언어(한국어)로 풀고, 이용자에게 보내는 메일은 받는 사람의 언어를 준다.
 */
@ModuleApi
public final class TypeNames {

    /** 등록하지 않은 종류의 이름을 찾는 메시지 키의 앞부분. */
    public static final String MESSAGE_PREFIX = "kasl.type.";

    private final MessageSource messages;

    private final Supplier<List<TypeNameSource>> sources;

    private volatile @Nullable Map<String, String> keys;

    /**
     * @param messages
     *            문구 사전
     * @param sources
     *            이름을 아는 곳들. 처음 쓸 때 한 번 꺼낸다
     */
    public TypeNames(MessageSource messages, Supplier<List<TypeNameSource>> sources) {
        this.messages = messages;
        this.sources = sources;
    }

    /**
     * 종류의 표시 이름. 모르면 종류 키 그대로다.
     */
    public String name(String type) {
        String found = find(type);
        return found == null ? type : found;
    }

    /**
     * 받는 사람의 언어로 푼 종류의 표시 이름(메일). 모르면 종류 키 그대로다.
     */
    public String name(String type, Locale locale) {
        String found = find(type, locale);
        return found == null ? type : found;
    }

    /**
     * 종류의 표시 이름. 모르면 {@code null}이다.
     */
    public @Nullable String find(String type) {
        return find(type, KaslLocales.ADMIN_LOCALE);
    }

    private @Nullable String find(String type, Locale locale) {
        String key = keys().get(type);
        if (key != null) {
            String label = messages.getMessage(key, null, null, locale);
            if (label != null && !label.isBlank()) {
                return label;
            }
        }
        return messages.getMessage(MESSAGE_PREFIX + type, null, null, locale);
    }

    /**
     * 등록된 종류 전부와 그 이름(등록한 순서). 관리자 화면이 종류 키를 이름으로 바꾸는 데 쓴다.
     */
    public Map<String, String> registered() {
        Map<String, String> result = new LinkedHashMap<>();
        for (String type : keys().keySet()) {
            result.put(type, name(type));
        }
        return Collections.unmodifiableMap(result);
    }

    private Map<String, String> keys() {
        Map<String, String> known = keys;
        if (known != null) {
            return known;
        }
        Map<String, String> collected = new LinkedHashMap<>();
        for (TypeNameSource source : sources.get()) {
            source.typeNameKeys()
                    .forEach(collected::putIfAbsent);
        }
        known = Collections.unmodifiableMap(collected);
        keys = known;
        return known;
    }
}
