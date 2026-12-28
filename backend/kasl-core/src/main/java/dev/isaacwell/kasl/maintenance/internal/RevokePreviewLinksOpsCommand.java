package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;

/**
 * {@code revoke-preview-links --reason=<사유>}: 지금 점검 회차의 확인 링크와 쿠키를 모두 무효로 한다. 링크가 엉뚱한 곳에 갔을 때 점검을 끄지 않고 거둔다. 그 뒤에 발급하는
 * 링크는 새 키로 서명한다. 앱이 키를 잠깐(30초) 기억하므로 이미 받은 쿠키는 그 안에 무효가 된다.
 */
public class RevokePreviewLinksOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "revoke-preview-links";

    private final PreviewLinks links;

    /**
     * @param links
     *            확인 링크
     */
    public RevokePreviewLinksOpsCommand(PreviewLinks links) {
        this.links = links;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.revoke-preview-links.description";
    }

    @Override
    public boolean mutating() {
        return true;
    }

    @Override
    public int run(OpsInvocation invocation) {
        String reason = invocation.reason();
        if (reason == null) {
            return OpsExitCode.USAGE;
        }
        long revoked = links.revokeCurrentRound(reason);
        invocation.println("kasl.ops.revoke-preview-links.done", revoked);
        return OpsExitCode.OK;
    }
}
