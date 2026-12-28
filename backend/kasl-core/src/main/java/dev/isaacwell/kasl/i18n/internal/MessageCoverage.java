package dev.isaacwell.kasl.i18n.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

/**
 * 켠 언어마다 백엔드 문구 사전이 갖춰졌는지 앱 시작 때 본다. 빠진 사전이 있으면 그 언어의 서버 문구(오류 응답, 이메일, 공개 API의 글)가 말없이 한국어로 나가므로 WARN 로그로 어느 사전이 빠졌는지
 * 알린다. 시작은 막지 않는다.
 *
 * <ul>
 * <li><b>사이트 사전</b>(사이트 전체 {@code messages/site}, 사이트 기능 {@code messages/site/<기능>}): 기본 언어가 아닌 켠 언어마다 그 언어의 파일
 * ({@code <기능>_<언어>.properties})이 있어야 한다. 방문자에게 보일 문구가 없는 기능도 그 뜻의 주석만 둔 파일을 둔다(빠뜨린 것과 구별한다).
 * <li><b>KASL 사전</b>(코어, 선택 모듈): KASL이 영어로 옮긴 키(그 사전의 {@code _en} 파일의 키)가 번역할 키다. {@code _en}이 없는 사전은 관리자 화면에만 쓰는 사전이라
 * 볼 것이 없다. 영어가 아닌 언어(일본어 등)는 KASL이 사전을 주지 않으므로 사이트가 그 키를 어느 사전이든 그 언어의 파일(보통 {@code site_<언어>.properties})에 둬야 한다.
 * </ul>
 */
public final class MessageCoverage {

    private static final Logger log = LoggerFactory.getLogger(MessageCoverage.class);

    private static final String PROPERTIES = ".properties";

    private static final ResourceBundle.Control CONTROL = ResourceBundle.Control.getControl(
            ResourceBundle.Control.FORMAT_PROPERTIES);

    /** 로그 한 줄에 적을 빠진 키의 수. 나머지는 개수만 적는다. */
    private static final int SHOWN_KEYS = 5;

    private MessageCoverage() {
    }

    /**
     * 빠진 사전을 찾는다.
     *
     * @param siteBasenames
     *            사이트 사전의 기본 이름(기본 파일이 있는 것만)
     * @param kaslBasenames
     *            코어·선택 모듈 사전의 기본 이름
     * @param locales
     *            켠 언어
     * @param defaultLocale
     *            기본 언어. 기본 파일이 이 언어다
     * @return 빠진 것의 설명. 없으면 빈 목록
     */
    public static List<String> problems(List<String> siteBasenames, List<String> kaslBasenames, List<Locale> locales,
            Locale defaultLocale, ResourceLoader resourceLoader) {
        List<String> problems = new ArrayList<>();
        List<String> all = new ArrayList<>(siteBasenames);
        all.addAll(kaslBasenames);
        for (Locale locale : locales) {
            if (locale.equals(defaultLocale)) {
                continue;
            }
            String tag = locale.toLanguageTag();
            for (String basename : siteBasenames) {
                if (variant(basename, locale, resourceLoader) == null) {
                    problems.add(tag + ": 사이트 사전 " + basename + "_" + suffix(locale) + PROPERTIES + " 파일이 없습니다");
                }
            }
            Set<String> translated = new HashSet<>();
            for (String basename : all) {
                Properties variant = variant(basename, locale, resourceLoader);
                if (variant != null) {
                    translated.addAll(variant.stringPropertyNames());
                }
            }
            for (String basename : kaslBasenames) {
                Properties english = load(basename + "_en" + PROPERTIES, resourceLoader);
                if (english == null) {
                    continue;
                }
                TreeSet<String> missing = new TreeSet<>(english.stringPropertyNames());
                missing.removeAll(translated);
                if (!missing.isEmpty()) {
                    problems.add(tag + ": " + basename + "의 키 " + missing.size() + "개를 옮긴 사전이 없습니다(예: " + String.join(
                            ", ", missing.stream()
                                    .limit(SHOWN_KEYS)
                                    .toList())
                            + "). 사이트의 site_" + suffix(locale) + PROPERTIES + "에 그 언어의 글을 두세요");
                }
            }
        }
        return problems;
    }

    /**
     * 빠진 사전을 WARN 로그로 알린다.
     */
    public static void warn(List<String> problems) {
        for (String problem : problems) {
            log.warn("켠 언어의 서버 문구 사전이 빠져 그 언어의 서버 문구가 한국어로 나갑니다: {}", problem);
        }
    }

    /** 그 언어(와 그 언어의 상위 언어, 예: zh-Hans → zh)의 파일. 없으면 {@code null}. */
    private static @Nullable Properties variant(String basename, Locale locale, ResourceLoader resourceLoader) {
        Properties merged = null;
        for (Locale candidate : CONTROL.getCandidateLocales(basename, locale)) {
            if (candidate.equals(Locale.ROOT)) {
                continue;
            }
            Properties found = load(CONTROL.toBundleName(basename, candidate) + PROPERTIES, resourceLoader);
            if (found != null) {
                if (merged == null) {
                    merged = new Properties();
                }
                merged.putAll(found);
            }
        }
        return merged;
    }

    private static String suffix(Locale locale) {
        String name = CONTROL.toBundleName("", locale);
        return name.startsWith("_") ? name.substring(1) : name;
    }

    private static @Nullable Properties load(String path, ResourceLoader resourceLoader) {
        Resource resource = resourceLoader.getResource("classpath:" + path);
        if (!resource.exists()) {
            return null;
        }
        Properties properties = new Properties();
        try (InputStream input = resource.getInputStream();
                Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("문구 사전을 읽지 못했습니다: " + path, e);
        }
        return properties;
    }
}
