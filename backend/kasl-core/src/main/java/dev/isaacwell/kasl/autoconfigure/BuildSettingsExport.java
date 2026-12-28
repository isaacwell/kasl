package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.autoconfigure.KaslProperties.I18n;
import dev.isaacwell.kasl.autoconfigure.KaslProperties.ImageSlotSettings;
import dev.isaacwell.kasl.autoconfigure.KaslProperties.Theme;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.autoconfigure.internal.OnSellingSiteCondition;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;

/**
 * 사이트의 기본 설정 파일({@code application.yaml})에서 프론트 빌드 설정 파일({@code src/generated/build-settings.ts})의 내용을 만든다.
 *
 * <p>
 * Gradle 플러그인({@code dev.isaacwell.kasl})이 빌드할 때 사이트의 실행 클래스패스로 이 클래스의 {@link #main(String[])}을 부른다. 값은 앱이 시작할 때와 <b>같은
 * 코드</b>로 읽는다. 설정 속성의 기본값과 이미지 슬롯·사본 폭의 계산도 같으므로 빌드와 실행의 값이 어긋나지 않는다. 앱은 시작할 때 빌드 산출물({@code kasl-manifest.json}의
 * {@code site})과 실행 설정을 비교해 다르면 시작하지 않는다.
 *
 * <p>
 * 읽는 키는 {@code kasl.i18n.default-locale}, {@code kasl.i18n.locales}, {@code kasl.theme.dark},
 * {@code kasl.image-slots.*}, {@code kasl.legal.sales.kinds}와 선택 모듈이 더한 절({@link BuildSettingsSection})의 키뿐이다. 이 키들은
 * 환경별 설정 파일이나 환경 변수로 바꾸지 않으므로 프로필이 붙은 문서({@code spring.config.activate.on-profile})는 읽지 않는다.
 */
public final class BuildSettingsExport {

    /** 한 줄에 둘 수 있는 글자 수. 프론트의 Prettier 설정과 같다. */
    private static final int LINE_WIDTH = 100;

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");

    private BuildSettingsExport() {
    }

    /**
     * 설정 파일을 읽어 사이트 설정 파일을 쓴다.
     *
     * @param args
     *            설정 파일({@code application.yaml})의 경로, 쓸 파일의 경로, (선택) 관리자 주소를 쓸 파일의 경로
     */
    public static void main(String[] args) {
        if (args.length != 2 && args.length != 3) {
            throw new IllegalArgumentException("사용법: BuildSettingsExport <application.yaml> <쓸 파일> [관리자 주소를 쓸 파일]");
        }
        write(Path.of(args[1]), render(Path.of(args[0])));
        if (args.length == 3) {
            write(Path.of(args[2]), adminPath(Path.of(args[0])));
        }
    }

    private static void write(Path output, String content) {
        try {
            Path parent = output.toAbsolutePath()
                    .getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(output, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("파일을 쓰지 못했습니다: " + output, e);
        }
    }

    /**
     * 설정 파일의 관리자 주소({@code kasl.admin.path}). 없으면 빈 글이다.
     *
     * <p>
     * 프론트에 넘기는 사이트 설정 파일({@code build-settings.ts})에는 넣지 않는다: 관리자 주소는 빌드 파일에 들어가면 안 된다. Gradle 플러그인이 이 값을 프론트 빌드의 환경
     * 변수로만 넘겨 "어떤 빌드 파일에도 이 글자가 없다"를 검사하게 한다.
     */
    public static String adminPath(Path applicationYaml) {
        return new Binder(ConfigurationPropertySources.from(load(applicationYaml)))
                .bind("kasl.admin.path", Bindable.of(String.class))
                .orElse("")
                .strip();
    }

    /**
     * 설정 파일에서 {@code build-settings.ts}의 내용을 만든다. 파일이 없으면 모든 값이 기본값이다.
     *
     * @throws IllegalArgumentException
     *             언어 설정이 틀렸을 때
     * @throws IllegalStateException
     *             이미지 슬롯이나 선택 모듈의 설정이 규칙을 어길 때
     */
    public static String render(Path applicationYaml) {
        return render(applicationYaml, BuildSettingsSection.discover());
    }

    static String render(Path applicationYaml, List<BuildSettingsSection> sections) {
        Binder binder = new Binder(ConfigurationPropertySources.from(load(applicationYaml)));
        I18n i18n = binder.bindOrCreate("kasl.i18n", Bindable.of(I18n.class));
        Theme theme = binder.bindOrCreate("kasl.theme", Bindable.of(Theme.class));
        Map<String, ImageSlotSettings> slotSettings = binder
                .bind("kasl.image-slots", Bindable.mapOf(String.class, ImageSlotSettings.class))
                .orElseGet(Map::of);
        boolean sells = OnSellingSiteCondition.sells(binder);
        KaslLocales locales = new KaslLocales(i18n.defaultLocale(), i18n.locales());
        return render(locales.defaultLocale()
                .toLanguageTag(), locales.tags(),
                theme.dark()
                        .configValue(),
                sells, ImageSlots.resolve(slotSettings)
                        .siteConfigSummary(),
                sections, binder, locales);
    }

    /**
     * 값으로 {@code build-settings.ts}의 내용을 만든다. 모양은 프론트의 {@code SiteConfig}(@isaacwell/kasl/site)와 Prettier 설정을 따른다.
     */
    private static String render(String defaultLocale, List<String> locales, String themeDark, boolean sells,
            Map<String, Map<String, @Nullable Object>> imageSlots, List<BuildSettingsSection> sections, Binder binder,
            KaslLocales siteLocales) {
        Map<String, Object> values = new LinkedHashMap<>();
        StringBuilder settingNames = new StringBuilder("kasl.i18n, kasl.theme.dark, kasl.image-slots");
        if (sells) {
            settingNames.append(", kasl.legal.sales.kinds");
        }
        for (BuildSettingsSection section : sections) {
            values.put(section.name(), section.value(binder, siteLocales));
            settingNames.append(", ")
                    .append(section.settingName());
        }
        StringBuilder text = new StringBuilder();
        text.append("// application.yaml의 %s에서 만든 파일이다. 손으로 고치지 않는다.\n".formatted(settingNames));
        text.append("import type { SiteConfig } from '@isaacwell/kasl/site';\n\n");
        text.append("export const siteConfig: SiteConfig = {\n");
        String localeList = locales.stream()
                .map(BuildSettingsExport::quote)
                .collect(Collectors.joining(", ", "[", "]"));
        String i18n = "  i18n: { defaultLocale: " + quote(defaultLocale) + ", locales: " + localeList + " },\n";
        if (i18n.length() - 1 > LINE_WIDTH) {
            i18n = "  i18n: {\n    defaultLocale: " + quote(defaultLocale) + ",\n    locales: " + localeList
                    + ",\n  },\n";
        }
        text.append(i18n);
        text.append("  theme: { dark: ")
                .append(quote(themeDark))
                .append(" },\n");
        if (sells) {
            // 팔지 않는 사이트의 파일에는 적지 않는다
            text.append("  sells: true,\n");
        }
        text.append("  imageSlots: {\n");
        for (Map.Entry<String, Map<String, @Nullable Object>> slot : imageSlots.entrySet()) {
            Map<String, @Nullable Object> slotValues = slot.getValue();
            Object aspect = slotValues.get("aspect");
            text.append("    ")
                    .append(key(slot.getKey()))
                    .append(": { displayWidth: ")
                    .append(slotValues.get("displayWidth"))
                    .append(", variants: ")
                    .append(slotValues.get("variants"))
                    .append(", aspect: ")
                    .append(aspect == null ? "null" : quote(String.valueOf(aspect)))
                    .append(" },\n");
        }
        text.append("  },\n");
        for (Map.Entry<String, Object> value : values.entrySet()) {
            text.append("  ")
                    .append(key(value.getKey()))
                    .append(": ");
            appendValue(text, value.getValue(), "  ");
            text.append(",\n");
        }
        text.append("};\n");
        return text.toString();
    }

    /** 목록과 지도는 늘 여러 줄로 적는다: Prettier가 줄 길이와 상관없이 그대로 두는 모양이다. */
    private static void appendValue(StringBuilder text, Object value, String indent) {
        String inner = indent + "  ";
        if (value instanceof List<?> list) {
            if (list.isEmpty()) {
                text.append("[]");
                return;
            }
            text.append("[\n");
            for (Object item : list) {
                text.append(inner);
                appendValue(text, item, inner);
                text.append(",\n");
            }
            text.append(indent)
                    .append(']');
        } else if (value instanceof Map<?, ?> map) {
            text.append("{\n");
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                text.append(inner)
                        .append(key(String.valueOf(entry.getKey())))
                        .append(": ");
                appendValue(text, entry.getValue(), inner);
                text.append(",\n");
            }
            text.append(indent)
                    .append('}');
        } else {
            text.append(quote(String.valueOf(value)));
        }
    }

    /** 프로필이 붙지 않은 문서만, 뒤 문서가 앞 문서를 덮게 읽는다. */
    private static List<PropertySource<?>> load(Path applicationYaml) {
        if (!Files.isRegularFile(applicationYaml)) {
            return List.of();
        }
        List<PropertySource<?>> documents;
        try {
            documents = new YamlPropertySourceLoader().load("application", new FileSystemResource(applicationYaml));
        } catch (IOException e) {
            throw new UncheckedIOException("설정 파일을 읽지 못했습니다: " + applicationYaml, e);
        }
        List<PropertySource<?>> sources = new ArrayList<>();
        for (PropertySource<?> document : documents) {
            if (document.getProperty("spring.config.activate.on-profile") == null) {
                sources.add(0, document);
            }
        }
        return sources;
    }

    private static String key(String name) {
        return IDENTIFIER.matcher(name)
                .matches() ? name : quote(name);
    }

    private static String quote(String value) {
        String escaped = value.replace("\\", "\\\\");
        // Prettier는 작은따옴표가 큰따옴표보다 많은 글을 큰따옴표로 감싼다
        if (count(value, '\'') > count(value, '"')) {
            return "\"" + escaped.replace("\"", "\\\"") + "\"";
        }
        return "'" + escaped.replace("'", "\\'") + "'";
    }

    private static long count(String value, char wanted) {
        return value.chars()
                .filter(character -> character == wanted)
                .count();
    }
}
