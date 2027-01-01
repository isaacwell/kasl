package dev.isaacwell.kasl.devtools.site.services;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.WorkTreeId;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 사이트의 개발용 컨테이너·볼륨 이름을 정한다. 이름은 PC 전체에서 하나뿐이므로 {@code <사이트 코드>-<작업 트리 id>}를 쓴다: 같은 저장소의 다른 작업 트리가 같은 DB를 함께 쓰거나 서로 지우지
 * 않는다.
 *
 * <p>
 * 0.1.x는 작업 트리 id 없이 {@code <사이트 코드>-dev-*}를 썼다. 그때 만든 데이터를 잃은 것처럼 보이지 않게, 이 작업 트리가 그 DB의 접속 정보(상태 파일)를 가지고 있으면 옛 이름을
 * 그대로 이어 쓴다({@code reset}으로 지우면 그다음부터 새 이름이다). 다른 작업 트리가 쓰는 옛 데이터는 건드리지 않고 새 이름으로 시작한다. 다른 작업 트리가 쓰는지는 다음으로 본다.
 * <ul>
 * <li>옛 DB 컨테이너가 연결한 비밀번호 파일의 위치(그 컨테이너를 만든 작업 트리의 상태 폴더). 아직 KASL을 올리지 않은 작업 트리도 드러난다.
 * <li>옛 데이터를 이어 쓰기로 한 작업 트리가 PC 전체에 남기는 표시({@code ~/.cache/kasl-dev/dev-data/<볼륨>}). 컨테이너를 멈춘 동안에도 드러난다.
 * </ul>
 *
 * <p>
 * 정한 이름과 작업 트리의 위치는 상태 폴더의 {@code .<사이트>.names}에 남긴다. 폴더를 옮기면 작업 트리 id가 바뀌는데, 옮긴 것이면(적힌 위치가 없어졌으면) 적힌 이름을 이어 쓴다. 복사한
 * 것이면(적힌 위치가 그대로 있으면) 새 이름으로 시작한다.
 */
final class DevDataNames {

    private static final String NAMES = "NAMES";

    private static final String ROOT = "ROOT";

    /** 컨테이너 엔진에 묻는 것. 테스트는 가짜를 끼운다. */
    interface Engine {

        boolean volumeExists(String volume);

        /** 그 DB 컨테이너에 연결한 비밀번호 파일의 이 PC 경로. 컨테이너가 없으면 빈 글. */
        String pgpassSource(String dbContainer);
    }

    /**
     * 정한 이름.
     *
     * @param names
     *            컨테이너·볼륨 이름의 접두어
     * @param otherTree
     *            옛 데이터를 쓰고 있어 양보한 다른 작업 트리. 없으면 null
     */
    record Choice(String names, @Nullable Path otherTree) {
    }

    private final Path root;

    private final ServicesSettings legacy;

    private final Engine engine;

    private final Path claims;

    /**
     * @param root
     *            작업 트리 루트
     * @param settings
     *            사이트 코드와 상태 폴더. 이름 접두어는 보지 않는다
     * @param claims
     *            옛 데이터의 주인을 적는 PC 전체의 폴더
     */
    DevDataNames(Path root, ServicesSettings settings, Engine engine, Path claims) {
        this.root = real(root);
        this.legacy = settings.withNames(settings.site());
        this.engine = engine;
        this.claims = claims;
    }

    static DevDataNames of(Path root, ServicesSettings settings) {
        return new DevDataNames(root, settings, new PodmanEngine(), HostLocks.dir()
                .resolveSibling("dev-data"));
    }

    /** 이 작업 트리가 쓸 이름. 아무것도 쓰지 않는다. */
    Choice choose() {
        String own = legacy.site() + "-" + WorkTreeId.of(root);
        EnvFile record = EnvFile.readIfExists(recordFile());
        String recorded = record.getOrDefault(NAMES, "");
        if (!recorded.isEmpty() && !recorded.equals(legacy.site())) {
            Path recordedRoot = Path.of(record.getOrDefault(ROOT, root.toString()));
            boolean copied = !recordedRoot.equals(root) && Files.isDirectory(recordedRoot);
            return new Choice(copied ? own : recorded, null);
        }
        if (EnvFile.readIfExists(legacy.stateFile())
                .getOrDefault("KASL_DEV_DB_SUPERUSER_PASSWORD", "")
                .isEmpty()) {
            return new Choice(own, null);
        }
        Path other = otherTree();
        return new Choice(other == null && engine.volumeExists(legacy.dbVolume()) ? legacy.site() : own, other);
    }

    /**
     * 컨테이너를 띄우기 전에 정한 이름을 적고, 옛 데이터를 이어 쓰거나 쓰지 않는 까닭을 알린다.
     *
     * @param names
     *            {@link #choose}가 정한 이름
     * @return 옛 데이터를 이번에 처음 이어 쓰면 참. 다른 작업 트리가 함께 쓰며 역할의 비밀번호를 바꿨을 수 있어 부르는 쪽이 새로 정한다
     */
    boolean begin(String names, PrintStream out) {
        boolean first = !Files.exists(recordFile());
        boolean adopted = first && names.equals(legacy.site());
        if (adopted) {
            out.println(new GuideText().line("이전 버전에서 만든 개발용 데이터를 그대로 사용합니다.")
                    .item("DB 볼륨", legacy.dbVolume()));
        } else if (!names.equals(legacy.site()) && !engine.volumeExists(legacy.withNames(names)
                .dbVolume()) && engine.volumeExists(legacy.dbVolume())) {
            out.println(leftBehind(otherTree()));
        }
        if (names.equals(legacy.site())) {
            claim();
        }
        EnvFile.writePrivate(recordFile(), List.of("# 이 작업 트리의 개발용 컨테이너·볼륨 이름. 개발용 명령이 사용합니다.", NAMES + "=" + names,
                ROOT + "=" + root));
        return adopted;
    }

    private GuideText leftBehind(@Nullable Path other) {
        GuideText guide = new GuideText().line("이전 버전에서 만든 개발용 데이터를 두고 새 데이터베이스로 시작합니다.")
                .item("남겨 둔 DB 볼륨", legacy.dbVolume());
        if (other != null) {
            return guide.item("사용 중인 작업 트리", other.toString());
        }
        return guide.text("그 데이터의 접속 정보가 이 작업 트리에 없어 어느 작업 트리의 것인지 알 수 없습니다.")
                .text("어느 작업 트리에서도 사용하지 않으면 아래 명령으로 삭제할 수 있습니다.")
                .command("podman volume rm " + legacy.dbVolume());
    }

    /** 데이터를 지운 뒤: 다음에는 새 이름으로 시작하게 적어 둔 것을 지운다. */
    void purged(String names) {
        delete(recordFile());
        if (names.equals(legacy.site())) {
            delete(claimFile());
        }
    }

    /** 옛 데이터를 쓰는 다른 작업 트리. 없거나 그 폴더가 없어졌으면 null. */
    private @Nullable Path otherTree() {
        String source = engine.pgpassSource(legacy.dbContainer());
        if (!source.isEmpty() && !samePath(source, legacy.pgpassFile())) {
            Path file = hostPath(source);
            if (file != null && Files.exists(file)) {
                Path state = file.getParent();
                Path build = state == null ? null : state.getParent();
                return build != null && build.endsWith("build") && build.getParent() != null ? build.getParent() : file;
            }
        }
        String claimed = read(claimFile());
        if (!claimed.isEmpty() && !claimed.equals(root.toString()) && Files.isDirectory(Path.of(claimed))) {
            return Path.of(claimed);
        }
        return null;
    }

    private Path recordFile() {
        return legacy.stateDir()
                .resolve("." + legacy.site() + ".names");
    }

    private Path claimFile() {
        return claims.resolve(legacy.dbVolume());
    }

    private static boolean samePath(String source, Path file) {
        Path path = hostPath(source);
        return path != null && real(path).equals(real(file));
    }

    /** Podman이 알려 준 경로를 이 PC의 경로로. Windows의 podman machine은 {@code C:\a}를 {@code /mnt/c/a}로 알려 준다. */
    private static @Nullable Path hostPath(String source) {
        return hostPath(source, Os.isWindows());
    }

    static @Nullable Path hostPath(String source, boolean windows) {
        try {
            if (windows && source.matches("/mnt/[a-z]/.*")) {
                return Path.of(source.substring(5, 6)
                        .toUpperCase(Locale.ROOT) + ":" + source.substring(6));
            }
            return Path.of(source);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    private static Path real(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException e) {
            return path.toAbsolutePath()
                    .normalize();
        }
    }

    private static String read(Path file) {
        try {
            return Files.isRegularFile(file)
                    ? Files.readString(file, StandardCharsets.UTF_8)
                            .strip()
                    : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void claim() {
        try {
            Files.createDirectories(claims);
            Files.writeString(claimFile(), root + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** DB 컨테이너가 연결한 비밀번호 파일의 자리를 묻는 출력 형식. 글자는 역따옴표로 묶는다: 하위 프로세스의 인자에는 큰따옴표를 쓰지 못한다(Windows에서 인자가 쪼개진다). */
    static final String PGPASS_FORMAT = "{{range .Mounts}}{{if eq .Destination `" + Services.PGPASS
            + "`}}{{.Source}}{{end}}{{end}}";

    /** 실제 Podman. 없으면 아무것도 없는 것으로 답한다(컨테이너를 쓰는 명령은 그 전에 Podman이 없다고 알리며 멈춘다). */
    private static final class PodmanEngine implements Engine {

        @Override
        public boolean volumeExists(String volume) {
            return Tools.has("podman") && Podman.require()
                    .volumeExists(volume);
        }

        @Override
        public String pgpassSource(String dbContainer) {
            if (!Tools.has("podman")) {
                return "";
            }
            ProcResult result = Podman.require()
                    .command("container", "inspect", "--format",
                            PGPASS_FORMAT,
                            dbContainer)
                    .capture()
                    .stderr(Sink.discard())
                    .run();
            return result.ok()
                    ? result.out()
                            .strip()
                    : "";
        }
    }
}
