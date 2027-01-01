package dev.isaacwell.kasl.infra.deploy;

import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.SemVer;
import dev.isaacwell.kasl.infra.servers.ServerInfo;
import dev.isaacwell.kasl.infra.servers.ServersConf;
import dev.isaacwell.kasl.infra.site.SiteConf;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code ops deploy}의 인자: 인자가 둘보다 적으면 사용법(2), 선택 인자를 모두 읽은 뒤 별칭, 이미지 이름의 모양을 보고, 마지막에 사이트 코드를 {@code site.conf}에서
 * 읽는다(사용법 오류를 먼저 알린다).
 *
 * @param alias
 *            서버 별칭({@code deploy/servers/<별칭>.conf})
 * @param site
 *            사이트 코드({@code site.conf}의 {@code SITE})
 * @param image
 *            앱 이미지
 * @param maintenance
 *            {@code --maintenance}
 * @param dbImage
 *            {@code --db-image}의 값. 없으면 null
 * @param concurrentStatementTimeout
 *            {@code --concurrent-statement-timeout}의 값. 없으면 null
 * @param yes
 *            {@code --yes}: 묻지 않는다
 */
record DeployArgs(String alias, String site, String image, boolean maintenance, @Nullable String dbImage,
        @Nullable String concurrentStatementTimeout, boolean yes) {

    static final String USAGE = "사용법: ./kasl ops deploy <서버 별칭> <이미지> [--maintenance] [--db-image <DB 이미지>]"
            + " [--concurrent-statement-timeout <시간>] [--yes]";
    private static final Pattern IMAGE = Pattern.compile("[A-Za-z0-9./_:@-]+");
    private static final Pattern TIMEOUT = Pattern.compile("[1-9][0-9]{0,3}[mh]");

    /**
     * @param site
     *            사이트 코드를 읽는 곳({@code site.conf}). 인자를 모두 본 뒤에 부른다
     */
    static DeployArgs parse(List<String> args, Supplier<String> site) {
        if (args.size() < 2) {
            throw new DevToolException(Exit.USAGE, USAGE);
        }
        String alias = args.get(0);
        String image = args.get(1);
        boolean maintenance = false;
        boolean yes = false;
        String dbImage = null;
        String timeout = null;
        for (int i = 2; i < args.size(); i++) {
            String arg = args.get(i);
            switch (arg) {
                case "--maintenance" -> maintenance = true;
                case "--db-image" -> {
                    // 값이 없거나 비면 멈춘다
                    String value = valueAt(args, i + 1);
                    if (value.isEmpty()) {
                        throw die("--db-image에 이미지 이름이 없습니다");
                    }
                    dbImage = value;
                    i++;
                }
                case "--concurrent-statement-timeout" -> {
                    String value = valueAt(args, i + 1);
                    if (!TIMEOUT.matcher(value)
                            .matches()) {
                        throw die("--concurrent-statement-timeout은 90m, 2h처럼 분(m)이나 시간(h)의 정수여야 합니다");
                    }
                    timeout = value;
                    i++;
                }
                case "--yes" -> yes = true;
                default -> throw die("모르는 인자: " + arg);
            }
        }
        if (!IMAGE.matcher(image)
                .matches()) {
            throw die("이미지 이름의 형식이 올바르지 않습니다: " + image);
        }
        return new DeployArgs(alias, site.get(), image, maintenance, dbImage, timeout, yes);
    }

    private static String valueAt(List<String> args, int index) {
        return index < args.size() ? args.get(index) : "";
    }

    /** {@code 오류: <알림>}과 종료 코드 1로 끝내는 예외. */
    static DevToolException die(String message) {
        return DevToolException.fail("오류: " + message);
    }

    /** DB 이미지는 {@code localhost/<사이트>-db:<버전>} 모양이다({@code ./kasl release build}가 만든 것). */
    boolean dbImageWellFormed() {
        return dbImage != null && Pattern.matches("localhost/" + Pattern.quote(site) + "-db:[A-Za-z0-9._-]+", dbImage);
    }

    /** 서버 명령에 붙일 {@code --maintenance}. 받지 않았으면 빈 글자. */
    String maintenanceOption() {
        return maintenance ? "--maintenance" : "";
    }

    /** 서버 명령에 붙일 {@code --concurrent-statement-timeout <시간>}. 받지 않았으면 빈 글자. */
    String timeoutOption() {
        return concurrentStatementTimeout == null ? "" : "--concurrent-statement-timeout " + concurrentStatementTimeout;
    }

    /** 이 배포를 점검 모드 없이 실행하는가. */
    boolean zeroDowntime(ServerInfo info) {
        return info.deployment()
                .strategy()
                .equals(SiteConf.BLUE_GREEN)
                && !info.deployment()
                        .changing()
                && !maintenance && dbImage == null;
    }

    /**
     * 서버가 거부할 배포 방식이면 이미지를 보내기 전에 멈춘다: 규모가 large가 아닌 서버의 무중단 배포와, 배포 방식을 변경한 뒤 첫 배포를 {@code --maintenance} 없이 실행하는 것.
     */
    void verifyStrategy(ServerInfo info) {
        ServerInfo.Deployment deployment = info.deployment();
        if (deployment.strategy()
                .equals(SiteConf.BLUE_GREEN)
                && !info.setupValue("SIZE")
                        .equals("large")) {
            throw die(SiteConf.BLUE_GREEN_NEEDS_LARGE);
        }
        if (deployment.changing() && !maintenance && !info.currentImage()
                .isEmpty()) {
            throw die("배포 방식을 변경한 뒤 첫 배포(DEPLOY_STRATEGY=" + deployment.strategy()
                    + ")는 점검 모드로 실행합니다. 점검 시간을 공지한 뒤 --maintenance로 다시 배포하세요");
        }
    }

    /** 요약의 배포 방식. 무중단 배포와 관계없는 서버면 null. */
    private @Nullable String strategyText(ServerInfo info) {
        ServerInfo.Deployment deployment = info.deployment();
        if (deployment.equals(ServerInfo.Deployment.SINGLE)) {
            return null;
        }
        if (zeroDowntime(info)) {
            return "무중단(지금 요청을 받는 앱: " + deployment.activeColor() + "). 확인이 통과하면 바로 전환합니다";
        }
        return "점검 모드" + (deployment.changing() ? "(배포 방식을 변경한 뒤 첫 배포: " + deployment.strategy() + ")" : "");
    }

    /**
     * 확인 전에 찍는 요약.
     *
     * @param server
     *            대상 서버
     * @param domain
     *            사이트 도메인({@code site.conf}의 {@code SITE_DOMAIN})
     * @param info
     *            서버가 알려 준 정보(지금 배포된 이미지, 서버의 site.conf)
     * @param localSiteConfSha256
     *            이 저장소의 {@code deploy/site.conf}의 sha256
     */
    List<String> summary(String imageId, ServersConf.Server server, String domain, ServerInfo info,
            String localSiteConfSha256) {
        GuideText guide = new GuideText().line("배포할 내용")
                .item("사이트", site + " (" + domain + ")")
                .item("서버", server.alias() + " (" + server.display() + ", " + server.kind() + ")")
                .item("지금 배포된 이미지", info.currentImage()
                        .isEmpty() ? "없음(첫 배포)" : info.currentImage())
                .item("이번 이미지", image)
                .item("이번 이미지의 id", imageId)
                .item("DB 이미지", dbImage == null ? "그대로" : dbImage);
        String strategy = strategyText(info);
        if (strategy != null) {
            guide.item("배포 방식", strategy);
        }
        String options = String.join(" ", List.of(maintenanceOption(), timeoutOption())
                .stream()
                .filter(option -> !option.isEmpty())
                .toList());
        if (!options.isEmpty()) {
            guide.item("선택한 옵션", options);
        }
        String warning = lowerVersionWarning(info.currentImage());
        if (warning != null) {
            guide.blank()
                    .line(warning);
        }
        if (!info.siteConfSha256()
                .isEmpty()
                && !info.siteConfSha256()
                        .equals(localSiteConfSha256)) {
            guide.blank()
                    .line("경고: 서버의 site.conf가 이 저장소의 deploy/site.conf와 다릅니다. 수정한 것을 서버에 복사하지 않았다면 deploy/ 폴더를 서버에 복사하고"
                            + " kasl-install-site를 다시 실행하세요(운영자 설명서 \"서버 준비\").");
        }
        return guide.blank()
                .line("확인할 것")
                .text("- 이 이미지는 릴리스 빌드 VM에서 태그한 커밋으로 다시 빌드한 것입니다(CI가 만든 것이 아닙니다).")
                .text("- 같은 커밋의 CI(CI가 없는 사이트는 ./kasl check all)가 통과했습니다.")
                .text("- 화면을 변경했다면 실제 서버 E2E(./kasl test e2e)도 통과했습니다. CI는 이 E2E를 실행하지 않습니다.")
                .text("- 이 릴리스의 취약점 검사(./kasl release scan)가 통과했습니다.")
                .toString()
                .lines()
                .toList();
    }

    /** 이번 버전이 서버의 지금 버전보다 낮으면 경고 한 줄(되돌리기는 정상 작업이라 막지 않는다). 비교할 수 없으면 null. */
    @Nullable
    String lowerVersionWarning(String currentImage) {
        if (currentImage.isEmpty()) {
            return null;
        }
        SemVer now = SemVer.tryParse(SbomTransfer.tag(currentImage));
        SemVer next = SemVer.tryParse(SbomTransfer.tag(image));
        if (now == null || next == null || next.compareTo(now) >= 0) {
            return null;
        }
        return "경고: 이번 버전(" + next + ")이 서버의 지금 버전(" + now + ")보다 낮습니다. 되돌리려는 것이 맞는지 확인하세요"
                + "(직전 이미지로 되돌리기는 서버의 kasl-deploy rollback도 있습니다)";
    }

    /** 서버의 배포 도구. */
    static final String REMOTE = ServerInfo.REMOTE;

    /** 이미지를 받는 서버 명령(ssh가 셸에 넘기는 한 줄). */
    String loadCommand() {
        return REMOTE + " load " + site;
    }

    /**
     * 배포를 실행하는 서버 명령. 받지 않은 선택 인자의 자리에는 빈칸이 남는다(서버의 셸이 단어로 나누므로 뜻은 같다).
     *
     * @param dbImageId
     *            DB 이미지의 id. DB 이미지가 없으면 null
     */
    String runCommand(String imageId, @Nullable String dbImageId) {
        String dbOptions = dbImage == null ? "" : "--db-image " + dbImage + " --expect-db-id " + dbImageId;
        return REMOTE + " run " + site + " " + image + " --expect-id " + imageId + " " + maintenanceOption() + " "
                + dbOptions + " " + timeoutOption();
    }
}
