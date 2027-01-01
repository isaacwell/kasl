package dev.isaacwell.kasl.devtools.site.services;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.DevImages;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.SiteCode;

/**
 * 개발용 컨테이너의 설정. 사이트 저장소와 KASL 저장소는 기본값만 다르고 하는 일은 같다.
 *
 * <table>
 * <caption>환경 변수와 기본값</caption>
 * <tr>
 * <th>환경 변수</th>
 * <th>사이트 저장소</th>
 * <th>KASL 저장소({@code DevServicesCommand}, kasl-repo-tools)</th>
 * </tr>
 * <tr>
 * <td>{@code KASL_DEV_SITE}</td>
 * <td>{@code backend/src/main/resources/application.yaml}의 {@code kasl.site.code}</td>
 * <td>{@code demo}</td>
 * </tr>
 * <tr>
 * <td>{@code KASL_DEV_IMAGES_ENV}</td>
 * <td colspan="2">이 도구의 리소스 {@code kasl/dev-images.env}(KASL 버전을 따른다)</td>
 * </tr>
 * <tr>
 * <td>{@code KASL_DEV_STATE_DIR}</td>
 * <td>{@code build/dev-services}</td>
 * <td>{@code build/dev-services}</td>
 * </tr>
 * <tr>
 * <td>{@code KASL_BOOTSTRAP_SQL}</td>
 * <td>{@code backend/build/kasl/bootstrap/bootstrap.sql}</td>
 * <td>{@code backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql}</td>
 * </tr>
 * <tr>
 * <td>{@code KASL_DEV_MAIL_IMAGE}</td>
 * <td colspan="2">없으면 이미지 목록의 {@code IMAGE_DEV_MAIL}</td>
 * </tr>
 * </table>
 *
 * @param site
 *            사이트 코드. DB 이름과 상태 파일 이름이다
 * @param names
 *            컨테이너·볼륨 이름과 레이블의 접두어 {@code <사이트>-<작업 트리 id>}. 같은 PC의 다른 작업 트리와 겹치지 않게 한다. 0.1.x에서 만든 개발용 데이터를 이어 쓰는 사이트는
 *            사이트 코드와 같다({@link DevDataNames})
 * @param imagesEnv
 *            이미지 목록({@code IMAGE_DB}, {@code IMAGE_IMAGING}, {@code IMAGE_DEV_MAIL})을 바꿀 때의 파일. 없으면(null) 리소스의 목록
 *            ({@link DevImages})
 * @param stateDir
 *            상태 파일 폴더
 * @param bootstrapSql
 *            역할과 스키마를 만드는 SQL
 * @param mailImage
 *            메일 수신 이미지를 바꿀 때(다이제스트까지). 없으면 null
 */
public record ServicesSettings(String site, String names, @Nullable Path imagesEnv, Path stateDir, Path bootstrapSql,
        @Nullable String mailImage) {

    private static final Pattern SITE_CODE = Pattern.compile("[a-z][a-z0-9]{1,15}");

    /** 사이트 프로젝트의 기본값. 컨테이너·볼륨 이름은 {@link DevDataNames}가 정한다. */
    public static ServicesSettings forSite(Context context) {
        Path root = context.root();
        String site = context.env("KASL_DEV_SITE");
        if (site == null) {
            site = SiteCode.read(root);
        }
        ServicesSettings settings = withDefaults(context, validSite(site),
                root.resolve("backend/build/kasl/bootstrap/bootstrap.sql"));
        return settings.withNames(DevDataNames.of(root, settings)
                .choose()
                .names());
    }

    /**
     * 기본값을 주고 환경 변수({@code KASL_DEV_IMAGES_ENV}, {@code KASL_DEV_STATE_DIR}, {@code KASL_BOOTSTRAP_SQL},
     * {@code KASL_DEV_MAIL_IMAGE})로 바꾼다. 이름 접두어는 사이트 코드이고, 부르는 쪽이 작업 트리를 구분하는 것으로 바꾼다({@link #withNames}). 상태 폴더의 기본은
     * {@code <루트>/build/dev-services}다. KASL 저장소의 {@code DevServicesCommand}가 자기 기본값으로 부른다.
     */
    public static ServicesSettings withDefaults(Context context, String site, Path bootstrapSql) {
        String images = context.env("KASL_DEV_IMAGES_ENV");
        return new ServicesSettings(site, site, images == null
                ? null
                : context.cwd()
                        .resolve(images),
                context.envPath("KASL_DEV_STATE_DIR", context.root()
                        .resolve("build/dev-services")),
                context.envPath("KASL_BOOTSTRAP_SQL", bootstrapSql), context.env("KASL_DEV_MAIL_IMAGE"));
    }

    /**
     * 개발용 컨테이너가 띄우는 이미지(PostgreSQL, imgproxy, 메일 수신): 이미지 목록({@code KASL_DEV_IMAGES_ENV}가 있으면 그 파일)의 값을 다이제스트로, 메일 수신은
     * {@code KASL_DEV_MAIL_IMAGE}가 있으면 그것. {@code pull images services}가 미리 받는다. 사이트 코드는 읽지 않는다.
     */
    public static List<String> images(Context context) {
        String images = context.env("KASL_DEV_IMAGES_ENV");
        EnvFile list = DevImages.load(images == null
                ? null
                : context.cwd()
                        .resolve(images));
        String mail = context.env("KASL_DEV_MAIL_IMAGE");
        return List.of(Podman.imageByDigest(list.require("IMAGE_DB")),
                Podman.imageByDigest(list.require("IMAGE_IMAGING")),
                mail != null ? mail : Podman.imageByDigest(list.require("IMAGE_DEV_MAIL")));
    }

    /** 사이트 코드가 {@code ^[a-z][a-z0-9]{1,15}$}가 아니면 멈춘다. */
    public static String validSite(@Nullable String site) {
        if (site == null || !SITE_CODE.matcher(site)
                .matches()) {
            throw DevToolException.fail("사이트 코드를 알 수 없습니다. KASL_DEV_SITE 환경 변수로 지정하세요");
        }
        return site;
    }

    /** 컨테이너·볼륨 이름의 접두어만 바꾼 설정(DB 이름과 상태 파일은 그대로). */
    public ServicesSettings withNames(String prefix) {
        return new ServicesSettings(site, prefix, imagesEnv, stateDir, bootstrapSql, mailImage);
    }

    public String dbContainer() {
        return names + "-dev-db";
    }

    public String imagingContainer() {
        return names + "-dev-imaging";
    }

    public String mailContainer() {
        return names + "-dev-mail";
    }

    public String dbVolume() {
        return names + "-dev-db-data";
    }

    /** 앱에 줄 환경 변수 파일 {@code <상태 폴더>/<사이트>.env}. */
    public Path stateFile() {
        return stateDir.resolve(site + ".env");
    }

    /** DB 관리자 비밀번호 파일 {@code <상태 폴더>/.<사이트>.pgpass}. 컨테이너에 읽기 전용으로 건넨다. */
    public Path pgpassFile() {
        return stateDir.resolve("." + site + ".pgpass");
    }

    /** 컨테이너에 붙이는 레이블 {@code kasl.dev=<이름 접두어>}. */
    public String label() {
        return "kasl.dev=" + names;
    }
}
