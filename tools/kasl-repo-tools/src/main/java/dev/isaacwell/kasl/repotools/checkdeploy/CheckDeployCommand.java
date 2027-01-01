package dev.isaacwell.kasl.repotools.checkdeploy;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxFs;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.repotools.linuxcheck.LinuxBox;
import dev.isaacwell.kasl.repotools.linuxcheck.LocalBoxFs;

/**
 * {@code check deploy}: 서버 파일의 정적 검사. 서비스를 설치하거나 실행하지 않는다.
 *
 * <pre>
 *   ./kasl-repo check deploy [작업 폴더(기본 build/deploy-check)]
 * </pre>
 *
 * 하는 것:
 * <ul>
 * <li>① 템플릿의 site.conf를 견본 값으로 채움
 * <li>② kasl-render로 Quadlet·Caddy 파일을 채움(채우지 못한 자리 확인)
 * <li>②-2 선택 모듈의 비밀 값: 모듈을 켜지 않은 사이트와 켠 사이트(회원 모듈, AI 모듈)의 앱 유닛을 모두 채워 Secret= 줄을 확인
 * <li>②-3 외부 PostgreSQL(DB_MODE=external): DB 유닛 없음, TLS 주소와 CA, DB_DUMP=dba, 틀린 값의 거부, 사이트의 deploy/에 있는 배포 템플릿은 읽지 않음
 * <li>②-4 역할별 스위치: 기본, 하나씩 external, 모두 external(유닛·타이머가 빠지고 바뀜, 알림), 앞단 장비 없이(EDGE=direct), 잘못된 조합의 거부. 결과 폴더는 ④에
 * 들어간다. EDGE=external의 자체 장비 주소(EDGE_TRUSTED): 필수·거부·경고의 값, 서버와 운영자 PC의 판정 일치, PublishPort 대신 소켓 유닛
 * <li>②-5 앞단의 업로드 한도(UPLOAD_MAX_MIB): 두 Caddyfile의 @upload max_size, 없으면 기본 27, 1~100 밖의 거부, ops check
 * site-conf·common.sh·코어의 기본값 일치
 * <li>②-6 방문자 접속 로그의 보관 기간(ACCESS_LOG_KEEP_DAYS): 두 Caddyfile과 앱 유닛이 같은 날수를 받는지, 없거나 범위 밖이면 거부
 * <li>②-7 아웃바운드 프록시: 인터넷에 닿는 컨테이너는 아웃바운드 프록시와 터널뿐, edge는 인터넷 없음, 허용 목록·AddHost·connect-to, OUTBOUND_EXTRA와 포트 겹침의 거부
 * <li>②-8 예전 마스터 키(PREVIOUS_MASTER_KEYS): 라벨마다 앱 유닛에만 Secret= 줄 하나, 틀린 라벨과 겹치는 라벨의 거부
 * <li>②-8-1 공개 API의 서버 호출자(API_CALLERS): 이름마다 앱 유닛에만 Secret= 줄 하나, 교체 중이면 이전 값도, 서버와 운영자 PC의 판정 일치
 * <li>②-8-2 외부 서버를 확인하는 비밀 값(INBOUND_CALLERS): ②-8-1과 같다
 * <li>②-9 사이트 기능의 비밀 값(SITE_SECRETS): 이름마다 앱 유닛에만 Secret= 줄 하나, 틀린 형식과 예약된 이름의 거부, 서버와 운영자 PC의 판정 일치
 * <li>②-10 kasl-render가 받는 것: 배포 폴더와 server.conf의 심볼릭 링크·FIFO, sudo로 부른 경로 옵션, 유닛의 구조를 바꾸는 값의 거부
 * <li>②-11 무중단 배포(DEPLOY_STRATEGY=blue-green): 기본값의 결과가 그대로인지, 색 유닛과 두 대상의 Caddyfile, 거부하는 규모와
 * 조합({@link BlueGreenChecks})
 * <li>②-12 사이트의 산출물 폴더(SITE_CACHE_VOLUMES)와 추가 호스트(EXTRA_HOSTS): 연결하는 유닛과 네트워크, 서버와 운영자 PC의 판정 일치
 * ({@link SiteExtensionChecks})
 * <li>③ 셸 스크립트 bash -n과 shellcheck, sudo 규칙, 호스트 알림 메일
 * <li>④ Quadlet 생성기 dry-run, ④-2 컨테이너의 읽기 전용 루트(DB 밖은 ReadOnlyTmpfs=false)
 * <li>⑤ 호스트 유닛과 사용자 유닛 systemd-analyze verify
 * <li>⑥ Caddy 설정 validate, 업로드 경로와 한도(앞단의 업로드 한도 ≥ 앱의 요청 한도). ⑥-2~⑥-10은 Caddy·HAProxy를 띄워 보는 실험과 호스트 방화벽의
 * 문법({@link CaddyChecks})
 * <li>⑦ YAML 파싱
 * <li>⑧ 작업 결과 파일을 만들어 형식 정의(JSON 스키마)로 검증
 * <li>⑨ root 작업이 사이트 폴더를 직접 읽거나 쓰지 않는지(금지 패턴, 유닛 하드닝, 권한 내리기 경로), ⑨-2 server-check가 찍는 값의 제어 문자, ⑨-3 접속기록의 pgaudit 줄
 * 고르기
 * <li>⑩ 서버 명령을 가짜 podman 등으로 돌려 보는 검사({@link ServerCommandChecks}, {@link ServiceToolChecks})
 * <li>⑪ server-setup과 server-check를 한 번 쓰는 컨테이너에서 끝까지 돌려 보는 검사({@link ServerSetupChecks})
 * <li>⑫ 운영자 계정: 서버 생성 스크립트부터 추가·접속·변경·제외까지 systemd로 띄운 컨테이너에서 해 보는 실험({@link OperatorChecks})
 * <li>⑬ SSH 연결: 배포·되돌리기·복구를 하는 동안 단계마다 연결을 끊어 보는 실험({@link SessionChecks})
 * <li>⑭ 운영자의 DB 접속(kasl-db): pgaudit이 든 PostgreSQL에 이 PC의 Podman으로 접속해 보는 실험({@link DbOperatorChecks})
 * <li>⑮ 무중단 배포의 흐름: 가짜 systemctl·podman으로 단계마다 실패와 강제 종료를 일으켜 보는 검사({@link BlueGreenDeployChecks})
 * </ul>
 *
 * <p>
 * 도구(shellcheck, Caddy, HAProxy)는 이 PC에 깔린 것을 쓰지 않고 버전과 다이제스트로 고정한 컨테이너 이미지로만 돌린다. shellcheck는
 * {@code tools/kasl-devtools/src/main/resources/kasl/check-images.env}, Caddy·HAProxy는 운영 이미지 목록
 * {@code infra/server/deploy/images.env}에 있다. 이미지가 없으면 받고, 받지 못했을 때만 {@code SKIPPED: <검사>: <이유>} 줄로 건너뛰었다고
 * 알린다({@code check all}이 건너뛴 검사로 적는다). 실제 서버에서의 동작(재부팅 후 자동 시작, 전환, 점검 모드)은 검증용 서버에서 확인한다(infra/server/README.md).
 *
 * <h2>도는 곳</h2>
 * <ul>
 * <li>Ubuntu LTS 컨테이너({@link LinuxBox}): 서버의 bash 스크립트를 실제로 돌려 보는 검사(kasl-render, common.sh의 함수, 알림 메일, 재부팅 작업,
 * kasl-cmd, restore)와 리눅스 도구가 필요한 검사(bash -n, Quadlet 생성기, systemd-analyze, visudo, nft). OS와 상관없이 운영 서버와 같은 환경이다. 이
 * PC의 폴더를 마운트하지 않고 실행마다 만든 볼륨 안에서 돈다. 띄울 수 없으면(podman 없음, 이미지 빌드 실패) 그 이유로 건너뛴 검사로 적는다.
 * <li>이 PC: 규칙 검사(업로드 컨트롤러, YAML, root 작업의 금지 패턴, 유닛 하드닝)와 shellcheck 컨테이너.
 * <li>이 PC의 Podman으로 띄우는 실험(⑥-2, ⑥-4~⑥-10). 소켓을 넘겨받는 실험(⑥-4~⑥-7)은 리눅스 검사 이미지의 컨테이너 안에서 {@code systemd-socket-activate}가
 * 소켓을 열어 운영과 같은 Caddy에 넘기므로 리눅스 호스트가 아니어도 같다.
 * </ul>
 *
 * <h2>만들고 지우는 것</h2>
 * <ul>
 * <li>실험의 컨테이너와 네트워크 {@code kasl-dev-chk-…}: 고정 서브넷을 쓰므로 ⑥은 PC 전체 잠금 안에서 한 번에 하나만 돈다(다른 작업 트리의 {@code check deploy}는
 * 그동안 기다린다).
 * <li>한 번 쓰고 지우는 {@code kasl-dev-shellcheck-<실행 id>}, {@code kasl-dev-caddy-validate-<실행 id>},
 * {@code kasl-dev-serversetup-<실행 id>}, {@code kasl-dev-operators-<실행 id>}, {@code kasl-dev-session-<실행 id>},
 * {@code kasl-dev-dbop-<실행 id>}
 * <li>리눅스 검사 컨테이너와 그 볼륨 {@code kasl-dev-linuxbox-<실행 id>}: 강제로 끝난 실행이 남긴 것은 다음 실행이 시작할 때 지운다(그 실행 id의 프로세스가 없는 것만).
 * </ul>
 * 작업 폴더는 작업 트리마다 따로다.
 *
 * <p>
 * 종료 코드: 0 통과, 1 실패가 있다.
 */
public final class CheckDeployCommand implements Command {

    /** 이 검사가 만드는 컨테이너·볼륨·네트워크의 이름 접두어(check all이 남은 것을 알릴 때 쓴다). */
    public static final List<String> RESOURCE_PREFIXES = List.of(LinuxBox.CONTAINER_PREFIX, CaddyChecks.LAB_PREFIX,
            "kasl-dev-shellcheck-", "kasl-dev-caddy-validate-", ServerSetupChecks.CONTAINER_PREFIX,
            OperatorChecks.CONTAINER_PREFIX, SessionChecks.CONTAINER_PREFIX, DbOperatorChecks.CONTAINER_PREFIX);

    /**
     * 이 검사가 받아 쓰는 고정 이미지(받을 때 쓰는 이름 그대로): shellcheck({@code check-images.env}), Caddy·HAProxy(운영 이미지 목록
     * {@code images.env}). {@code pull images checks}가 미리 받는다. 목록에 없거나 고정되지 않았으면 멈춘다.
     */
    public static List<String> pinnedImages(Path root) {
        Path imagesEnv = root.resolve("infra/server/deploy/images.env");
        String caddy = CaddyChecks.caddyImage(imagesEnv);
        String gate = OutboundLab.gateImage(imagesEnv);
        if (caddy == null || gate == null) {
            throw DevToolException.fail(imagesEnv + "에 다이제스트로 고정한 IMAGE_CADDY·IMAGE_OUTBOUND가 없습니다");
        }
        return List.of(ScriptChecks.shellcheckImage(root.resolve(ScriptChecks.CHECK_IMAGES)), caddy, gate);
    }

    @Override
    public String name() {
        return "check deploy";
    }

    @Override
    public String summary() {
        return "배포 파일과 서버 스크립트를 정적으로 검사합니다(서비스를 설치하거나 실행하지 않습니다)";
    }

    @Override
    public String usage() {
        return "사용법: ./kasl-repo check deploy [작업 폴더]";
    }

    @Override
    public Section section() {
        return Section.CHECK;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        // 첫 인자만 본다
        Path work = args.isEmpty()
                ? context.workspace()
                        .buildDir()
                        .resolve("deploy-check")
                : context.cwd()
                        .resolve(args.getFirst())
                        .toAbsolutePath()
                        .normalize();
        if (args.isEmpty()) {
            // 기본 작업 폴더는 이 명령만 쓴다: 지난 실행의 것을 비운다
            Checker.delete(work);
        }
        Checker.mkdirs(work);
        // 서버 스크립트와 리눅스 도구가 필요한 검사는 Ubuntu LTS 컨테이너에서 돌린다(리눅스 호스트도 같다). 작업 폴더는 그 컨테이너의
        // 볼륨(리눅스 파일 시스템)에 두고 이 PC의 폴더를 마운트하지 않는다: Windows에서 마운트한 폴더는 리눅스의 경로와 권한을 잃는다
        LinuxBox.Opened opened = LinuxBox.open(context, context.root(), work, Checker.SOURCES);
        LinuxBox box = opened.box();
        BoxFs fs;
        if (box != null) {
            fs = box.fs();
        } else {
            // 컨테이너가 없으면 리눅스 검사를 건너뛰고, 작업 폴더는 이 PC의 폴더로 흉내 낸다(규칙 검사만 돈다)
            Path local = work.resolve("no-box");
            Checker.delete(local);
            fs = new LocalBoxFs(local);
            LinuxBox.upload(fs, context.root(), Checker.SOURCES, Os.isWindows());
        }
        Checker checker = new Checker(context, work, fs, box, opened.reason());
        try {
            return run(checker);
        } finally {
            if (box != null) {
                // 실패를 이 PC에서 볼 수 있게 컨테이너의 작업 폴더를 내려받는다
                try {
                    checker.download(checker.work(), work.resolve(DOWNLOADED));
                    context.out()
                            .println("컨테이너의 작업 폴더 사본: " + work.resolve(DOWNLOADED));
                } catch (RuntimeException e) {
                    context.out()
                            .println("컨테이너의 작업 폴더를 내려받지 못했습니다: " + e.getMessage());
                }
                box.close();
            }
        }
    }

    /** 끝난 뒤 컨테이너의 작업 폴더를 내려받는 이 PC의 폴더(작업 폴더 아래). */
    static final String DOWNLOADED = "box-work";

    static int run(Checker checker) {
        BoxPath work = checker.work();
        List<String> olds = new ArrayList<>(List.of("site", "rendered", "out", "out-large", "out-member", "out-ai",
                "out-unknown", RenderChecks.OUTBOUND_OUT, RenderChecks.EXTERNAL_OUT, RenderChecks.EXTERNAL_DBA_OUT,
                "srv", "etc-kasl"));
        olds.addAll(RoleChecks.OUTS);
        olds.add(BlueGreenChecks.OUT);
        olds.add(SiteExtensionChecks.OUT);
        for (String old : olds) {
            checker.delete(work.resolve(old));
        }
        checker.mkdirs(work.resolve("site/" + Checker.SITE), work.resolve("out"),
                work.resolve("srv/" + Checker.SITE + "/status"));

        new RenderChecks(checker).run();
        new ScriptChecks(checker).run();
        if (checker.linux()) {
            new UnitChecks(checker).run();
        }
        new CaddyChecks(checker).run();
        new StatusChecks(checker).run();
        new RootJobChecks(checker).run();
        new ServerCommandChecks(checker).run();
        new ServerSetupChecks(checker).run();
        new OperatorChecks(checker).run();
        new SessionChecks(checker).run();
        new BlueGreenDeployChecks(checker).run();
        new DbOperatorChecks(checker).run();

        checker.out()
                .print("\n");
        // 건너뛴 검사는 한 줄씩 낸다(check all이 모아 요약한다)
        checker.skipped()
                .forEach(checker::say);
        if (checker.failed()) {
            checker.say("정적 검사: 실패가 있습니다");
            return Exit.FAIL;
        }
        checker.say("정적 검사: 통과");
        return Exit.OK;
    }
}
