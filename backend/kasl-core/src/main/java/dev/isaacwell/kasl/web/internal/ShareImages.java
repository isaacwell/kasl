package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.files.OgImage;
import dev.isaacwell.kasl.files.internal.ImageHeader;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;

/**
 * 사이트의 기본 공유 그림({@code kasl.seo.share-image}). 자기 이미지가 없는 화면의 {@code og:image}로 나간다.
 *
 * <p>
 * 공유 미리 보기는 사이트 밖에서만 보여 잘못 적어도 드러나지 않는다. 그래서 시작할 때 파일과 대체 텍스트를 확인하고 틀리면 시작하지 않는다. 크기는 파일에서 읽어 함께 낸다: 크기를 알면 메신저가 첫 공유부터
 * 그림을 보인다.
 */
public final class ShareImages {

    private static final String KEY = "kasl.seo.share-image";

    private final Map<Locale, OgImage> images;

    private ShareImages(Map<Locale, OgImage> images) {
        this.images = images;
    }

    /** 기본 공유 그림이 없는 사이트. */
    public static ShareImages none() {
        return new ShareImages(Map.of());
    }

    /**
     * 설정을 확인하고 언어마다의 그림을 만든다.
     *
     * @param setting
     *            설정. 적지 않았으면 {@code null}
     * @param bundle
     *            프론트 빌드 산출물. 산출물이 없는 개발 환경에서는 파일을 확인하지 않고, 공유 그림도 내지 않는다
     * @throws IllegalStateException
     *             파일이 없거나 PNG·JPEG가 아닐 때, 켠 언어의 대체 텍스트가 빠졌거나 켜지 않은 언어의 대체 텍스트가 있을 때
     */
    public static ShareImages of(KaslProperties.@Nullable ShareImage setting, KaslLocales locales,
            FrontendBundle bundle) {
        if (setting == null) {
            return none();
        }
        Map<Locale, String> texts = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : setting.alt()
                .entrySet()) {
            Locale locale = locales.find(entry.getKey())
                    .orElseThrow(() -> new IllegalStateException(KEY + ".alt에 사용하지 않는 언어가 있습니다: " + entry.getKey()));
            texts.put(locale, entry.getValue()
                    .strip());
        }
        for (Locale locale : locales.locales()) {
            if (texts.getOrDefault(locale, "")
                    .isEmpty()) {
                throw new IllegalStateException(KEY + ".alt." + locale.toLanguageTag()
                        + "가 없습니다. 공유한 그림을 보지 못하는 사람에게 읽어 줄 글을 사용하는 언어마다 작성하세요");
            }
        }
        String path = setting.path();
        if (!path.startsWith("/")) {
            throw new IllegalStateException(
                    KEY + ".path는 /로 시작하는 사이트 안의 주소여야 합니다(프론트의 public/share.png는 /share.png): " + path);
        }
        if (!bundle.built()) {
            return none();
        }
        Resource file = bundle.staticFile(path)
                .orElseThrow(() -> new IllegalStateException(
                        KEY + ".path의 파일이 프론트 빌드 산출물에 없습니다: " + path + " (프론트의 public/ 폴더에 두세요)"));
        ImageHeader image = ImageHeader.parse(read(file))
                .orElseThrow(() -> new IllegalStateException(KEY + ".path의 파일은 PNG나 JPEG여야 합니다: " + path));
        Map<Locale, OgImage> images = new LinkedHashMap<>();
        texts.forEach((locale, alt) -> images.put(locale,
                new OgImage(path, image.displayWidth(), image.displayHeight(), false, alt)));
        return new ShareImages(images);
    }

    /** 그 언어의 화면에 쓸 그림. 정하지 않은 사이트이면 {@code null}이다. */
    public @Nullable OgImage image(Locale locale) {
        return images.get(locale);
    }

    private static byte[] read(Resource file) {
        try (InputStream input = file.getInputStream()) {
            return input.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(KEY + ".path의 파일을 읽을 수 없습니다", e);
        }
    }
}
