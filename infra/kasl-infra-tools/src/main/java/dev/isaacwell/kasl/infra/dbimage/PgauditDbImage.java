package dev.isaacwell.kasl.infra.dbimage;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.release.Containers;
import dev.isaacwell.kasl.devtools.release.ReleaseBuild;
import dev.isaacwell.kasl.devtools.release.ReleaseExtension;
import dev.isaacwell.kasl.devtools.release.ReleaseRecord;
import dev.isaacwell.kasl.devtools.release.Sboms;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 릴리스에 pgaudit이 든 PostgreSQL 이미지를 더한다.
 *
 * <ul>
 * <li>build: 이 패키지의 리소스 {@code Containerfile}을 앱 이미지와 함께 같은 VM에서 캐시 없이 빌드해 {@code <사이트>-db-<버전>.tar}로 저장하고 기록에
 * {@code DB_IMAGE}, {@code DB_IMAGE_ID}, {@code DB_PLATFORM}, {@code DB_ARCHIVE}, {@code DB_ARCHIVE_SHA256}과 DB 이미지의
 * SBOM ({@code SBOM_DB_IMAGE})을 더한다. 실행 단계(apt-get)가 있어 릴리스 빌드 VM이 운영과 같은 CPU(x86_64)여야 에뮬레이션 없이 빌드된다. 환경 변수
 * {@code KASL_RELEASE_DB_PLATFORM}은 DB 이미지만 다른 CPU로 만든다(검사용).
 * <li>load: DB 이미지 파일을 올리고 id가 기록과 같은지 본다. DB 이미지의 CPU 종류가 앱과 다르면 검사용 릴리스로 거부한다.
 * </ul>
 */
public final class PgauditDbImage implements ReleaseExtension {

    /** 리소스 이름(이 패키지). 덮어쓰지 않는다. */
    static final String CONTAINERFILE = "Containerfile";

    static final Pattern DB_ARCHIVE = Pattern.compile("[a-z][a-z0-9]{0,30}-db-[A-Za-z0-9._-]+\\.tar");

    static final Pattern DB_IMAGE = Pattern.compile("localhost/[a-z][a-z0-9]{0,30}-db:[A-Za-z0-9._-]+");

    @Override
    public String name() {
        return "pgaudit DB 이미지";
    }

    /** 리소스의 Containerfile 글. */
    static String containerfile() {
        try (InputStream in = PgauditDbImage.class.getResourceAsStream(CONTAINERFILE)) {
            if (in == null) {
                throw new IllegalStateException("리소스가 없습니다: " + CONTAINERFILE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public List<String> build(ReleaseBuild build) throws IOException {
        // 기반 이미지는 Containerfile에 다이제스트로 고정돼 있다. 캐시를 쓰지 않고 새로 빌드한다
        String dbImage = "localhost/" + build.site() + "-db:" + build.version();
        String dbArchiveName = build.site() + "-db-" + build.version() + ".tar";
        Path dbArchive = build.outDir()
                .resolve(dbArchiveName);
        String dbPlatform = build.context()
                .env("KASL_RELEASE_DB_PLATFORM", build.platform());
        Path dbContext = build.tempDir()
                .resolve("db");
        Path file = dbContext.resolve("Containerfile");
        Files.createDirectories(dbContext);
        Files.writeString(file, containerfile(), StandardCharsets.UTF_8);
        Containers containers = build.containers();
        try {
            containers.build(dbPlatform, true, null, dbImage, file, dbContext);
        } catch (DevToolException e) {
            // PGDG 저장소는 새 버전이 나오면 옛 버전을 내린다. apt의 영어 오류만으로는 무엇을 해야 하는지 알 수 없다
            throw new DevToolException(e.exitCode(), """
                    DB 이미지를 만들지 못했습니다. 위에 "Version '…' for 'postgresql-18-pgaudit' was not found"가 있으면 \
                    PostgreSQL 저장소(PGDG)가 KASL이 고정한 pgaudit 버전을 더 제공하지 않는 것입니다.
                      새 pgaudit 버전으로 변경한 KASL 버전이 있는지 확인해 업그레이드하세요(./kasl help upgrade). \
                    이미 만들어 둔 DB 이미지는 계속 사용할 수 있습니다.""");
        }
        Files.deleteIfExists(dbArchive);
        containers.save(dbImage, dbArchive);
        String dbId = containers.imageId(dbImage);
        if (!ReleaseRecord.SHA256.matcher(dbId)
                .matches()) {
            throw ReleaseRecord.die("만든 DB 이미지의 id를 읽을 수 없습니다: " + dbImage);
        }
        PrintStream out = build.context()
                .out();
        out.println(new GuideText().line("DB 이미지 파일을 만들었습니다 (" + Files.size(dbArchive) + " 바이트)")
                .item("이미지 파일", build.outDirName() + "/" + dbArchiveName));
        out.flush();
        List<String> lines = new ArrayList<>();
        // pgaudit이 든 DB 이미지. 파일은 같은 폴더에 둔다
        lines.add("DB_IMAGE=" + dbImage);
        lines.add("DB_IMAGE_ID=" + dbId);
        lines.add("DB_PLATFORM=" + dbPlatform);
        lines.add("DB_ARCHIVE=" + dbArchiveName);
        lines.add("DB_ARCHIVE_SHA256=" + FileOps.sha256(dbArchive));
        // DB 이미지의 SBOM: 앱 이미지와 같은 trivy 컨테이너로. 기록 줄의 이름 규칙(SBOM_<종류>)을 따르면 verify·load·deploy가 함께 다룬다
        String sbomName = Sboms.fileName(build.site(), build.version(), "DB_IMAGE");
        Path sbom = build.outDir()
                .resolve(sbomName);
        Files.deleteIfExists(sbom);
        boolean made = Sboms.createImageSbom(build.context(), containers, dbArchive, sbom);
        lines.add(Sboms.KEY_PREFIX + "DB_IMAGE=" + (made ? sbomName : ""));
        lines.add(Sboms.KEY_PREFIX + "DB_IMAGE_SHA256=" + (made ? FileOps.sha256(sbom) : ""));
        return lines;
    }

    /** 기록에 적힌 DB 이미지 파일(앱 이미지 파일과 같은 폴더). 이름에 폴더가 섞인 기록은 거부한다. */
    static ReleaseRecord dbArchive(ReleaseRecord record) {
        return record.sibling("DB_ARCHIVE", DB_ARCHIVE, "DB 이미지 파일");
    }

    @Override
    public void verify(ReleaseRecord record, PrintStream out) {
        ReleaseRecord db = dbArchive(record);
        ReleaseRecord.checkSum(db.archive(), db.display(), record.value("DB_ARCHIVE_SHA256"), out);
    }

    @Override
    public List<Path> scanArchives(ReleaseRecord record) {
        return List.of(dbArchive(record).archive());
    }

    @Override
    public @Nullable String testBuildReason(ReleaseRecord record) {
        return record.value("DB_PLATFORM")
                .equals(record.value("PLATFORM")) ? null : "DB 이미지의 CPU 종류가 앱과 다릅니다";
    }

    @Override
    public void checkBeforeLoad(ReleaseRecord record) {
        if (!DB_IMAGE.matcher(record.value("DB_IMAGE"))
                .matches()
                || !ReleaseRecord.SHA256.matcher(record.value("DB_IMAGE_ID"))
                        .matches()) {
            throw ReleaseRecord.die("기록 파일의 DB 이미지 이름이나 id를 읽을 수 없습니다: " + record.recordDisplay());
        }
    }

    @Override
    public void load(ReleaseRecord record, Containers containers, PrintStream out) {
        String dbImage = record.value("DB_IMAGE");
        String expectedDbId = record.value("DB_IMAGE_ID");
        containers.load(dbArchive(record).archive());
        String actualDbId = containers.imageId(dbImage);
        if (!actualDbId.equals(expectedDbId)) {
            throw ReleaseRecord.die("불러온 DB 이미지의 id가 릴리스 빌드의 기록과 다릅니다: " + dbImage + " (" + actualDbId + ", 기록 "
                    + expectedDbId + ")");
        }
        out.println(new GuideText().line("DB 이미지를 불러왔습니다.")
                .item("이미지", dbImage)
                .item("id", expectedDbId));
    }

    @Override
    public List<String> nextSteps(ReleaseRecord record) {
        String deploy = "./kasl ops deploy <서버 별칭> " + record.value("IMAGE");
        return new GuideText().blank()
                .line("이어서 할 일")
                .text("서버에 배포합니다. 서버가 같은 id인지 다시 확인합니다.")
                .command(deploy)
                .text("DB를 pgaudit 이미지로 변경할 때만 --db-image를 붙입니다. DB가 다시 시작됩니다.")
                .command(deploy + " --db-image " + record.value("DB_IMAGE"))
                .toString()
                .lines()
                .toList();
    }
}
