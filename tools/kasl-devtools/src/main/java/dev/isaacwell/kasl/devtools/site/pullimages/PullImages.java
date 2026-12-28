package dev.isaacwell.kasl.devtools.site.pullimages;

import java.io.PrintStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code pull images [<묶음>]}의 구현: 고정한 개발용 이미지를 묶음별로 미리 받는다. 묶음을 주지 않으면 모든 묶음이다.
 *
 * <ul>
 * <li>이미지마다 한 줄을 찍는다: 이미 있으면 받지 않는다(네트워크에 가지 않는다), 없으면 {@code podman pull}로 받는다. 하나라도 받지 못하면 나머지를 끝까지 받고 1로 끝난다.
 * <li>이미지는 그것을 쓰는 명령이 찾는 모양 그대로 받는다(브라우저는 {@code 저장소:태그@다이제스트}, 나머지는 {@code 저장소@다이제스트}). 그래야 그 명령이 다시 받지 않는다.
 * <li>이 PC에서 빌드하는 이미지(KASL 저장소의 리눅스 검사·설명서 브라우저)는 받을 것이 아니라 묶음의 알림 줄로만 적는다.
 * </ul>
 */
public final class PullImages {

    /** 받기 한 번의 제한 시간(브라우저 이미지가 약 3GB). */
    static final Duration PULL_LIMIT = Duration.ofMinutes(30);

    /**
     * 묶음 하나.
     *
     * @param name
     *            묶음 이름(인자로 고르는 이름)
     * @param images
     *            받을 이미지. 고를 때만 읽는다(다른 묶음의 목록 파일이 깨져도 이 묶음은 받는다)
     * @param notes
     *            받지 않는 것의 알림 줄(예: 이 PC에서 빌드하는 이미지)
     */
    public record Group(String name, Supplier<List<String>> images, List<String> notes) {

        public Group {
            notes = List.copyOf(notes);
        }
    }

    /** 이미지 저장소(테스트에서 가짜로 바꾼다). */
    public interface Store {

        boolean exists(String image);

        /** 받는다. 받았으면 null, 아니면 알릴 까닭. */
        @Nullable
        String pull(String image);
    }

    private PullImages() {
    }

    /** 사용법 문자열. {@code program}은 실행 스크립트({@code ./kasl}, {@code ./kasl-repo})다. */
    public static String usage(String program, List<String> names) {
        return "사용법: " + program + " pull images [" + String.join(" | ", names) + "]\n"
                + "  고정한 개발용 컨테이너 이미지를 미리 받습니다. 묶음을 주지 않으면 모두 받습니다. 이미 있는 이미지는 받지 않습니다.";
    }

    /** podman으로 받는다. podman이 없으면 멈춘다. */
    public static int run(Context context, List<String> args, List<Group> groups, String usage) {
        if (!Tools.has("podman")) {
            throw DevToolException.fail("podman이 없습니다. 개발용 이미지는 podman으로 받습니다");
        }
        return run(context.out(), args, groups, usage, podmanStore());
    }

    /** 고른 묶음의 이미지를 받는다. */
    static int run(PrintStream out, List<String> args, List<Group> groups, String usage, Store store) {
        List<Group> chosen = choose(args, groups, usage);
        int total = 0;
        List<String> failed = new ArrayList<>();
        for (Group group : chosen) {
            out.println("== " + group.name());
            for (String image : group.images()
                    .get()) {
                total++;
                if (store.exists(image)) {
                    out.println(image + ": 이미 있습니다");
                    continue;
                }
                out.println(image + ": 받는 중…");
                out.flush();
                String problem = store.pull(image);
                if (problem == null) {
                    out.println(image + ": 받았습니다");
                } else {
                    out.println(image + ": 받지 못했습니다 (" + problem + ")");
                    failed.add(image);
                }
            }
            for (String note : group.notes()) {
                out.println(note);
            }
        }
        if (!failed.isEmpty()) {
            out.println(GuideText
                    .fold("이미지 " + total + "개 가운데 " + failed.size() + "개를 받지 못했습니다. 인터넷 연결과 podman을 확인하고 다시 실행하세요"));
            return Exit.FAIL;
        }
        out.println("이미지 " + total + "개가 준비되었습니다");
        return Exit.OK;
    }

    private static List<Group> choose(List<String> args, List<Group> groups, String usage) {
        if (args.isEmpty()) {
            return groups;
        }
        if (args.size() == 1) {
            for (Group group : groups) {
                if (group.name()
                        .equals(args.getFirst())) {
                    return List.of(group);
                }
            }
        }
        throw DevToolException.usage(usage);
    }

    private static Store podmanStore() {
        Podman podman = Podman.using("podman");
        return new Store() {

            @Override
            public boolean exists(String image) {
                return podman.imageExists(image);
            }

            @Override
            public @Nullable String pull(String image) {
                ProcResult result = Proc.of("podman", "pull", "--quiet", image)
                        .stdout(Sink.discard())
                        .stderr(Sink.capture())
                        .timeout(PULL_LIMIT)
                        .run();
                if (result.ok()) {
                    return null;
                }
                List<String> errors = result.stderr()
                        .strip()
                        .lines()
                        .toList();
                return errors.isEmpty()
                        ? "종료 코드 " + result.exitCode()
                        : errors.getLast()
                                .strip();
            }
        };
    }
}
