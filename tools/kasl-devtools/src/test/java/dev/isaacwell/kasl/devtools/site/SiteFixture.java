package dev.isaacwell.kasl.devtools.site;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.SiteGenerator;
import dev.isaacwell.kasl.newsite.SiteInit;
import dev.isaacwell.kasl.newsite.SiteRequest;
import dev.isaacwell.kasl.newsite.SiteWriter;

/** 사이트 명령 테스트의 도우미: 새 사이트 생성기로 만든 사이트 폴더와, 출력을 모으는 Context. */
public final class SiteFixture {

    private SiteFixture() {
    }

    /** 이 도구의 버전으로 만든 사이트(비밀 값은 채운다. CI는 forgejo). */
    public static Path createSite(Path root) throws IOException {
        return createSite(root, "kr.or.church");
    }

    /** 이 도구의 버전으로 만든, 패키지가 {@code packageName}인 사이트(비밀 값은 채운다. CI는 forgejo). */
    public static Path createSite(Path root, String packageName) throws IOException {
        return createSite(root, packageName, "forgejo");
    }

    /** 이 도구의 버전으로 만든, 패키지가 {@code packageName}이고 CI가 {@code ci}인 사이트(비밀 값은 채운다). */
    public static Path createSite(Path root, String packageName, String ci) throws IOException {
        Map<String, String> answers = new LinkedHashMap<>(SiteRequest.SAMPLE_CHOICES);
        answers.putAll(Map.of("site_code", "church", "site_name", "교회", "site_domain", "church.example.org",
                "media_domain", "media.church.example.org", "package_name", packageName, "legal_organization_type",
                "nonprofit", "legal_processor_name", "재단법인 교회", "ci", ci));
        SiteRequest request = SiteRequest.of(answers, KaslVersion.current(), null);
        SiteWriter.write(root, SiteGenerator.generate(request));
        SiteInit.apply(root, null, null);
        return root;
    }

    /** 출력을 모으는 Context. */
    public static Context createContext(Path root, ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), stream, stream, new Cleanups());
    }
}
