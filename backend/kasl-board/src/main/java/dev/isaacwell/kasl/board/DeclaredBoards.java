package dev.isaacwell.kasl.board;

import dev.isaacwell.kasl.board.BoardProperties.BoardSetting;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 사이트 설정({@code kasl.board.boards})에 적은 게시판의 목록. 게시판의 주소·이름·순서는 이 목록에만 있다. 이 목록에 없는 게시판의 글은 방문자에게 보이지 않는다.
 */
@ModuleApi
public final class DeclaredBoards {

    private static final Pattern SLUG = Pattern.compile(BoardFeature.SLUG_PATTERN);

    private static final int MAX_NAME = 100;

    private final Map<String, DeclaredBoard> boards;

    private final String defaultLocale;

    private DeclaredBoards(Map<String, DeclaredBoard> boards, String defaultLocale) {
        this.defaultLocale = defaultLocale;
        this.boards = Collections.unmodifiableMap(boards);
    }

    /**
     * 설정을 검사해 목록을 만든다.
     *
     * @throws IllegalStateException
     *             주소의 모양이 틀렸거나 겹칠 때, 켠 언어의 이름이 빠졌거나 켜지 않은 언어의 이름이 있을 때. 빌드도 앱의 시작도 멈춘다
     */
    public static DeclaredBoards of(BoardProperties properties, KaslLocales locales) {
        Map<String, DeclaredBoard> boards = new LinkedHashMap<>();
        Set<String> slugs = new HashSet<>();
        for (BoardSetting setting : properties.boards()) {
            String slug = requireSlug(setting.slug(), slugs);
            List<String> formerSlugs = new ArrayList<>();
            for (String former : setting.formerSlugs()) {
                formerSlugs.add(requireSlug(former, slugs));
            }
            boards.put(slug, new DeclaredBoard(slug, namesOf(slug, setting.name(), locales), List.copyOf(formerSlugs)));
        }
        return new DeclaredBoards(boards, locales.defaultLocale()
                .toLanguageTag());
    }

    /** 게시판 전부(적은 순서대로). */
    public List<DeclaredBoard> all() {
        return List.copyOf(boards.values());
    }

    /** 주소 이름들(적은 순서대로). */
    public List<String> slugs() {
        return List.copyOf(boards.keySet());
    }

    /** 그 주소 이름의 게시판. */
    public Optional<DeclaredBoard> find(String slug) {
        return Optional.ofNullable(boards.get(slug));
    }

    /** 설정에 있는 게시판인지. */
    public boolean contains(String slug) {
        return boards.containsKey(slug);
    }

    /**
     * 게시판의 이름. 그 언어의 이름이 없으면(사이트에서 끈 언어) 기본 언어의 이름이고, 설정에 없는 게시판이면 주소 이름이다.
     *
     * @param locale
     *            언어(BCP 47)
     */
    public BoardName nameOf(String slug, String locale) {
        DeclaredBoard board = boards.get(slug);
        if (board == null) {
            return new BoardName(slug, defaultLocale);
        }
        String name = board.names()
                .get(locale);
        return name == null
                ? new BoardName(board.names()
                        .getOrDefault(defaultLocale, slug), defaultLocale)
                : new BoardName(name, locale);
    }

    /** 기본 언어의 이름(관리자 화면과 감사 기록이 쓴다). */
    public String defaultNameOf(String slug) {
        return nameOf(slug, defaultLocale).text();
    }

    private static String requireSlug(@Nullable String slug, Set<String> used) {
        if (slug == null || !SLUG.matcher(slug)
                .matches()) {
            throw new IllegalStateException(
                    "kasl.board.boards의 주소 이름(slug, former-slugs)은 영문 소문자로 시작하고 소문자, 숫자, 붙임표로 50자까지 "
                            + "지정하세요: " + slug);
        }
        if (!used.add(slug)) {
            throw new IllegalStateException(
                    "kasl.board.boards에 같은 주소 이름이 두 번 있습니다(slug와 former-slugs를 함께 봅니다): " + slug);
        }
        return slug;
    }

    private static Map<String, String> namesOf(String slug, Map<String, String> configured, KaslLocales locales) {
        Map<String, String> found = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : configured.entrySet()) {
            Locale locale = locales.find(entry.getKey())
                    .orElseThrow(
                            () -> new IllegalStateException(
                                    "kasl.board.boards의 게시판 " + slug + "에 사용하지 않는 언어의 이름이 있습니다: "
                                            + entry.getKey() + ". 사이트의 언어는 " + String.join(", ", locales.tags())
                                            + "입니다(kasl.i18n.locales)"));
            found.put(locale.toLanguageTag(), entry.getValue()
                    .strip());
        }
        Map<String, String> names = new LinkedHashMap<>();
        for (String tag : locales.tags()) {
            String name = found.getOrDefault(tag, "");
            if (name.isEmpty() || name.length() > MAX_NAME) {
                throw new IllegalStateException("kasl.board.boards의 게시판 " + slug + "에 " + tag + " 이름을 " + MAX_NAME
                        + "자까지 지정하세요(name." + tag + "). 사이트가 사용하는 언어마다 이름이 있어야 합니다");
            }
            names.put(tag, name);
        }
        return Collections.unmodifiableMap(names);
    }

    /**
     * 게시판의 이름과 그 글자의 언어.
     *
     * @param text
     *            이름
     * @param locale
     *            {@code text}의 언어(BCP 47)
     */
    public record BoardName(String text, String locale) {
    }

    /**
     * 설정에 적은 게시판 하나.
     *
     * @param slug
     *            주소 이름
     * @param names
     *            켠 언어마다의 이름(언어 표기 → 이름). 순서는 사이트의 언어 순서다
     * @param formerSlugs
     *            옛 주소 이름들
     */
    public record DeclaredBoard(String slug, Map<String, String> names, List<String> formerSlugs) {
    }
}
