package dev.isaacwell.kasl.release.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실행 jar에 든 오픈소스 목록(SBOM)과 고지 파일. 빌드가 넣은 파일을 읽기만 한다.
 *
 * <ul>
 * <li>백엔드 SBOM: {@code META-INF/sbom/application.cdx.json}(CycloneDX Gradle 플러그인, Spring Boot가 jar에 넣는다)
 * <li>프론트 SBOM: 프론트 산출물 목록 파일 옆의 {@code kasl-sbom.cdx.json}(Vite 플러그인)
 * <li>백엔드 고지 파일: {@code META-INF/THIRD-PARTY-NOTICES.txt}(사이트 Gradle 플러그인)와 같은 원본의 JSON
 * {@code META-INF/kasl/third-party-notices.json}
 * <li>화면 고지 파일: 번들 폴더의 {@code assets/licenses.txt}(Vite 플러그인, 공개 주소 {@code /assets/licenses.txt})와 같은 원본의 JSON
 * {@code kasl-notices.json}(프론트 산출물 목록 파일 옆)
 * </ul>
 * 개발 중(클래스 폴더에서 실행, 프론트 산출물 없음)에는 없을 수 있다.
 */
public class SoftwareInventory {

    /** 백엔드 SBOM의 자리. */
    public static final String BACKEND_SBOM = "classpath:META-INF/sbom/application.cdx.json";

    /** 백엔드 고지 파일의 자리. */
    public static final String BACKEND_NOTICES = "classpath:META-INF/THIRD-PARTY-NOTICES.txt";

    /** 프론트 산출물 폴더 안의 프론트 SBOM 이름. */
    public static final String FRONTEND_SBOM_NAME = "kasl-sbom.cdx.json";

    /** 백엔드 고지의 구조(JSON). 관리자 화면이 그린다. */
    public static final String BACKEND_NOTICES_JSON = "classpath:META-INF/kasl/third-party-notices.json";

    /** 프론트 산출물 폴더 안의 화면 고지의 구조(JSON, Vite 플러그인). 번들 폴더 밖이라 공개로 내주지 않는다. */
    public static final String FRONTEND_NOTICES_NAME = "kasl-notices.json";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private final ResourceLoader resourceLoader;

    private final String frontendBase;

    /**
     * @param resourceLoader
     *            파일을 읽을 곳
     * @param frontendManifest
     *            프론트 산출물 목록 파일의 자리({@code kasl.frontend.manifest}). 그 폴더에서 프론트 SBOM과 화면 고지 파일을 찾는다
     */
    public SoftwareInventory(ResourceLoader resourceLoader, String frontendManifest) {
        this.resourceLoader = resourceLoader;
        int slash = frontendManifest.lastIndexOf('/');
        this.frontendBase = slash < 0 ? "" : frontendManifest.substring(0, slash + 1);
    }

    /** 백엔드 구성 요소. SBOM이 없으면 빈 값. */
    public Optional<List<SbomComponent>> backend() {
        return components(BACKEND_SBOM);
    }

    /** 프론트(화면 번들) 구성 요소. SBOM이 없으면 빈 값. */
    public Optional<List<SbomComponent>> frontend() {
        return components(frontendBase + FRONTEND_SBOM_NAME);
    }

    /**
     * 백엔드 고지 파일(평문, 법적 고지의 원본). 없으면 빈 값. 화면 고지 파일은 공개 주소 {@code /assets/licenses.txt}로 받는다.
     */
    public Optional<String> backendNotices() {
        return Optional.ofNullable(read(BACKEND_NOTICES));
    }

    /** 서버 고지의 구조(평문 고지 파일과 같은 원본). 없으면 빈 값. */
    public Optional<ThirdPartyNotices> backendNoticeData() {
        return noticeData(BACKEND_NOTICES_JSON);
    }

    /** 화면 고지의 구조(평문 고지 파일과 같은 원본). 없으면 빈 값. */
    public Optional<ThirdPartyNotices> frontendNoticeData() {
        return noticeData(frontendBase + FRONTEND_NOTICES_NAME);
    }

    /** 관리자 화면이 그릴 고지가 하나라도 있는지. */
    public boolean hasNotices() {
        return resourceLoader.getResource(BACKEND_NOTICES_JSON)
                .exists()
                || resourceLoader.getResource(frontendBase + FRONTEND_NOTICES_NAME)
                        .exists();
    }

    private Optional<ThirdPartyNotices> noticeData(String location) {
        String text = read(location);
        if (text == null) {
            return Optional.empty();
        }
        return Optional.of(JSON.readValue(text, ThirdPartyNotices.class));
    }

    private Optional<List<SbomComponent>> components(String location) {
        String text = read(location);
        if (text == null) {
            return Optional.empty();
        }
        List<SbomComponent> found = new ArrayList<>();
        collect(JSON.readTree(text)
                .path("components"), found);
        found.sort(Comparator.comparing(SbomComponent::name)
                .thenComparing(SbomComponent::version));
        return Optional.of(List.copyOf(found));
    }

    private static void collect(JsonNode components, List<SbomComponent> found) {
        for (JsonNode component : components) {
            String group = component.path("group")
                    .asString("");
            String name = component.path("name")
                    .asString("");
            String fullName;
            if (group.isEmpty()) {
                fullName = name;
            } else if (group.startsWith("@")) {
                fullName = group + "/" + name;
            } else {
                fullName = group + ":" + name;
            }
            List<String> licenses = new ArrayList<>();
            for (JsonNode choice : component.path("licenses")) {
                String expression = choice.path("expression")
                        .asString("");
                JsonNode license = choice.path("license");
                String id = license.path("id")
                        .asString("");
                String licenseName = license.path("name")
                        .asString("");
                if (!expression.isEmpty()) {
                    licenses.add(expression);
                } else if (!id.isEmpty()) {
                    licenses.add(id);
                } else if (!licenseName.isEmpty()) {
                    licenses.add(licenseName);
                }
            }
            found.add(new SbomComponent(fullName, component.path("version")
                    .asString(""), String.join(" / ", licenses),
                    component.path("purl")
                            .asString("")));
            collect(component.path("components"), found);
        }
    }

    private @Nullable String read(String location) {
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            return null;
        }
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * SBOM의 구성 요소 하나.
     *
     * @param name
     *            이름(Maven은 {@code group:name}, npm은 {@code @scope/name})
     * @param version
     *            버전
     * @param licenses
     *            라이선스(고를 수 있는 것이 여럿이면 {@code /}로 잇는다). 없으면 빈 글자
     * @param purl
     *            패키지 주소(purl). 없으면 빈 글자
     */
    public record SbomComponent(String name, String version, String licenses, String purl) {
    }
}
