package dev.isaacwell.kasl.newsite;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 생성 핵심: {@link SiteRequest} → 사이트의 파일 목록. CLI와 웹 생성기가 같은 코드를 쓰도록 파일 시스템, 표준 입출력, git에 의존하지 않는다.
 *
 * <p>
 * 파일마다 하는 일:
 * <ul>
 * <li>경로의 {@code __package__}를 패키지 폴더로 바꾸고, {@code .tmpl}이면 {@code {{이름}}}을 채우고 접미어를 뗀다({@link TemplateRenderer})
 * <li>줄 끝을 맞추고({@link TextFiles}), KASL이 관리하는 파일이면 첫 줄에 표시를 넣는다({@link ManagedFiles})
 * <li>첫 줄이 {@code #!}인 파일에 실행 비트를 준다
 * </ul>
 *
 * 관리자 주소와 첫 관리자 아이디가 요청에 있으면 파일에 넣는다(웹 생성기). 없으면 자리 표시를 넣고, 파일을 쓴 뒤 {@link SiteInit}이 채운다(CLI). {@value #INFRA_DIR}
 * 아래(권장 인프라의 {@code site.conf}와 그 안내)는 {@code kaslInfra=recommended}일 때만 만든다. CI 워크플로는 고른 곳({@link SiteRequest#ci()})의
 * 파일만 만든다({@link SiteCi}).
 */
public final class SiteGenerator {

    /** 권장 인프라를 쓰는 사이트({@code kaslInfra=recommended})에만 만드는 폴더. */
    static final String INFRA_DIR = "deploy/";

    private SiteGenerator() {
    }

    /** 이 jar의 템플릿 원본으로 만든다. */
    public static List<SiteFile> generate(SiteRequest request) {
        return generate(request, SiteTemplate.bundled());
    }

    /** 주어진 템플릿 원본으로 만든다. */
    public static List<SiteFile> generate(SiteRequest request, SiteTemplate template) {
        Map<String, String> values = request.templateValues();
        List<SiteFile> files = new ArrayList<>();
        for (String source : template.paths()) {
            byte[] original = template.read(source);
            if (original == null) {
                continue;
            }
            String path = TemplateRenderer.renderPath(source, request.packageName());
            if (path.startsWith(INFRA_DIR) && !request.recommendedInfra()) {
                continue;
            }
            if (request.ci()
                    .otherCiPath(path)) {
                // 저장소를 두는 곳과 맞지 않는 CI 파일은 실행되지 않아, 검사가 도는 줄 알고 지나치게 된다
                continue;
            }
            byte[] content;
            if (ManagedFiles.isManaged(path, request.ci())) {
                content = ManagedFiles.render(path, original, request.kaslVersion());
            } else if (TemplateRenderer.isTemplate(source)) {
                String rendered = TemplateRenderer.render(source, new String(original, StandardCharsets.UTF_8),
                        values);
                content = TextFiles.normalize(path, rendered.getBytes(StandardCharsets.UTF_8));
            } else if (path.equals(SiteLocales.BUILD_SETTINGS)) {
                // Gradle 플러그인이 만드는 파일이라 .tmpl로 둘 수 없다: 언어 목록과 다크 모드만 답에 맞춰 바꾼다
                content = TextFiles.normalize(path, SiteTheme.sells(SiteTheme.buildSettings(
                        SiteLocales.buildSettings(original, request.locales()), request.themeDark()),
                        request.sells()));
            } else {
                content = TextFiles.normalize(path, original);
            }
            files.add(new SiteFile(path, content, TextFiles.isScript(original)));
        }
        if (SiteLocales.english(request.locales())) {
            files.add(new SiteFile(SiteLocales.SITE_EN_PROPERTIES,
                    TextFiles.normalize(SiteLocales.SITE_EN_PROPERTIES, SiteLocales.siteEnProperties()), false));
        }
        return files;
    }
}
