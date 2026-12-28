package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.Owner;
import java.util.ArrayList;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/**
 * 본문의 동영상에 "화면 해설 필요 없음"({@code none-needed})을 골라 저장하면 누가 언제 그렇게 판단했는지 감사 로그에 남긴다.
 *
 * <p>
 * 이 선택은 "중요한 정보가 모두 소리로 전해진다"는 관리자의 판단이고 서버가 확인할 수 없다. 본문 저장과 같은 트랜잭션에 기록해 저장이 실패하면 기록도 남지 않는다. 저장 전
 * 검사({@link BodySaveCheck})로 등록해 본문을 저장하는 모든 곳에 같이 걸린다. 앞 저장본과 비교하지 않으므로 그 선택이 남아 있는 본문을 저장할 때마다 기록한다(마지막으로 확인한 사람과 시각이
 * 남는다).
 */
public final class VideoDescriptionAudit implements BodySaveCheck {

    private final AuditLog auditLog;

    public VideoDescriptionAudit(AuditLog auditLog) {
        this.auditLog = auditLog;
    }

    @Override
    public void check(Owner owner, String field, String html) {
        if (!html.contains("data-description=\"none-needed\"")) {
            return;
        }
        List<String> videos = new ArrayList<>();
        for (Element video : Jsoup.parseBodyFragment(html)
                .select("div[data-kasl-video][data-description=none-needed]")) {
            videos.add(video.attr("data-kasl-video") + ":" + video.attr("data-video-id"));
        }
        if (videos.isEmpty()) {
            return;
        }
        auditLog.record(AuditEntry.builder(FileAuditAction.VIDEO_DESCRIPTION_NOT_NEEDED)
                .target(owner.type(), owner.id())
                .detail("field", field)
                .detail("videos", String.join(",", videos))
                .build());
    }
}
