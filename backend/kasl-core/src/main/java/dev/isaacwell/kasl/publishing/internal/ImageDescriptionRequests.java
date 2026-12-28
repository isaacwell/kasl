package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.files.RequestedDescriptions;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 이미지 설명 요청({@code REQUESTED})이 남은 글. 이미지를 보고 설명을 쓸 수 없는 관리자가 "다른 관리자가 입력"을 선택하면 그 일을 받을 사람이 알아야 한다: 그 종류의 메뉴를 고칠 수 있는
 * 관리자에게 대시보드 알림을 띄우고, 어느 글인지 목록으로 보인다. 휴지통의 글은 뺀다(고칠 수 없는 글이다).
 */
public class ImageDescriptionRequests {

    private final ContentTypes types;

    private final ContentTables tables;

    private final StoredFileOperations files;

    private final MessageSource messages;

    public ImageDescriptionRequests(ContentTypes types, ContentTables tables, StoredFileOperations files,
            MessageSource messages) {
        this.types = types;
        this.tables = tables;
        this.files = files;
        this.messages = messages;
    }

    /**
     * 설명을 기다리는 이미지가 있는 글 하나.
     *
     * @param type
     *            콘텐츠 종류
     * @param typeName
     *            종류의 표시 이름
     * @param id
     *            글의 id
     * @param title
     *            제목. 비었으면 빈 글
     * @param imageCount
     *            설명을 기다리는 이미지의 수
     */
    public record RequestedPost(String type, String typeName, long id, String title, int imageCount) {
    }

    /** 이 관리자가 고칠 수 있는 종류의 글들. 종류는 등록한 순서, 글은 id 순이다. */
    @Transactional(readOnly = true)
    public List<RequestedPost> requested(AdminPrincipal admin) {
        List<RequestedPost> posts = new ArrayList<>();
        Map<String, Map<Long, Integer>> counts = counts();
        for (ContentType<?> type : types.all()) {
            if (admin.has(type.menu(), PermissionAction.UPDATE)) {
                posts.addAll(posts(type, counts));
            }
        }
        return posts;
    }

    /** 점검 알림: 그런 글이 있는 종류마다 하나. 그 종류의 메뉴를 고칠 수 있는 관리자도 본다. */
    @Transactional(readOnly = true)
    public List<ReviewAlert> reviewAlerts() {
        List<ReviewAlert> alerts = new ArrayList<>();
        Map<String, Map<Long, Integer>> counts = counts();
        for (ContentType<?> type : types.all()) {
            int count = posts(type, counts).size();
            if (count > 0) {
                alerts.add(new ReviewAlert(CoreReviewAlertType.IMAGE_DESCRIPTION_REQUESTED, "found", count, null,
                        List.of(count, typeName(type)), type.menu()));
            }
        }
        return alerts;
    }

    /** 종류마다 글의 id와 기다리는 이미지의 수. */
    private Map<String, Map<Long, Integer>> counts() {
        Map<String, Map<Long, Integer>> counts = new LinkedHashMap<>();
        for (RequestedDescriptions found : files.findRequestedDescriptions()) {
            counts.computeIfAbsent(found.owner()
                    .type(), type -> new LinkedHashMap<>())
                    .put(found.owner()
                            .id(), found.images());
        }
        return counts;
    }

    private List<RequestedPost> posts(ContentType<?> type, Map<String, Map<Long, Integer>> counts) {
        Map<Long, Integer> images = counts.getOrDefault(type.type(), Map.of());
        List<RequestedPost> posts = new ArrayList<>();
        tables.visibleTitles(type, images.keySet())
                .forEach((id, title) -> posts.add(new RequestedPost(type.type(), typeName(type), id, title, images
                        .getOrDefault(id, 0))));
        return posts;
    }

    private String typeName(ContentType<?> type) {
        String name = messages.getMessage(type.labelKey(), null, type.type(), KaslLocales.ADMIN_LOCALE);
        return name == null ? type.type() : name;
    }
}
