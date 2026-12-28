package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageSlot;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.internal.ImageVariantRegenerator.Progress;
import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.ops.OpsOption;
import java.util.List;
import java.util.Optional;

/**
 * {@code regenerate-images --slot=<이름> --reason=<사유>}: 그 슬롯으로 올린 이미지의 사본을 보관본에서 다시 만든다
 * ({@code docs/manual/operator/05-server-commands.md}).
 *
 * <p>
 * imaging을 오래 쓰므로 점검 시간에 실행한다. 한 장씩 처리하고, 진행 상황은 <b>표준 출력</b>에 쓴다. 서버 작업 결과 폴더({@code status/})는 앱에 읽기 전용으로 연결돼 있어 앱이 쓸
 * 수 없다. 중간에 멈춰도 다시 실행하면 이어서 한다. 끝까지 실패 없이 돌면 그 슬롯의 "설정이 달라졌다" 알림이 풀린다. 상태를 바꾸는 명령이라 사유가 필수이고 실행이 감사 로그에 남는다.
 */
public class RegenerateImagesOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "regenerate-images";

    private static final String SLOT = "slot";

    /** 이만큼 처리할 때마다 진행 상황을 한 줄 쓴다. */
    private static final int REPORT_EVERY = 20;

    private final ImageSlots slots;

    private final ImageProcessor processor;

    private final ImageVariantRegenerator regenerator;

    private final ImageSlotState state;

    /**
     * @param slots
     *            이미지 슬롯
     * @param processor
     *            이미지 처리기
     * @param regenerator
     *            사본 다시 만들기
     * @param state
     *            슬롯 설정이 달라졌다는 알림
     */
    public RegenerateImagesOpsCommand(ImageSlots slots, ImageProcessor processor, ImageVariantRegenerator regenerator,
            ImageSlotState state) {
        this.slots = slots;
        this.processor = processor;
        this.regenerator = regenerator;
        this.state = state;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.regenerate-images.description";
    }

    @Override
    public boolean mutating() {
        return true;
    }

    @Override
    public List<OpsOption> options() {
        return List.of(OpsOption.required(SLOT, "kasl.ops.regenerate-images.option.slot"));
    }

    @Override
    public int run(OpsInvocation invocation) {
        String name = String.valueOf(invocation.option(SLOT))
                .strip();
        Optional<ImageSlot> slot = slots.find(name);
        if (slot.isEmpty()) {
            invocation.println("kasl.ops.regenerate-images.unknown-slot", name, String.join(", ", slots.all()
                    .stream()
                    .map(ImageSlot::name)
                    .toList()));
            return OpsExitCode.USAGE;
        }
        if (!processor.available()) {
            invocation.println("kasl.ops.regenerate-images.unavailable");
            return OpsExitCode.FAILED;
        }
        Progress result = regenerator.regenerate(slot.get(), progress -> {
            if (progress.processed() % REPORT_EVERY == 0) {
                invocation.println("kasl.ops.regenerate-images.progress", progress.processed(), progress.total(),
                        progress.changed(), progress.failed());
            }
        });
        invocation.println("kasl.ops.regenerate-images.done", name, result.processed(), result.changed(),
                result.failed());
        if (result.failed() > 0) {
            return OpsExitCode.FAILED;
        }
        state.resolve(name);
        return OpsExitCode.OK;
    }
}
