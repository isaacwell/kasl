package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.BodyView;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionRequest.FocalPointRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.TranslationViews.Entry;
import dev.isaacwell.kasl.publishing.TranslationViews.LocaleSlot;
import dev.isaacwell.kasl.publishing.TranslationViews.Overview;
import dev.isaacwell.kasl.publishing.TranslationViews.TranslationPart;
import dev.isaacwell.kasl.publishing.internal.ContentTables;
import dev.isaacwell.kasl.publishing.internal.ContentTables.TrashedTranslation;
import dev.isaacwell.kasl.security.PermissionAction;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;

/**
 * 번역 묶음과 "번역 만들기".
 *
 * <ul>
 * <li><b>현황</b>({@link #overview}): 켠 언어마다 같은 묶음의 글이 있는지.
 * <li><b>원문 읽기</b>({@link #original}): 번역할 글자(AI 번역 초안이 쓴다).
 * <li><b>번역 글 만들기</b>({@link #createDraft}): 새 언어의 <b>임시 글</b>을 만들고 원문과 같은 묶음에 넣는다. 공개는 사람이 따로 한다. 같은 묶음에 같은 언어의 글이 이미
 * 있으면 만들지 않는다(휴지통의 글은 세지 않는다. 그 글을 나중에 복구하면 묶음에서 떼어 되돌린다).
 * </ul>
 * 권한은 그 종류의 메뉴로 본다: 현황은 {@code VIEW}, 원문 읽기와 만들기는 {@code VIEW}와 {@code CREATE}를 함께.
 */
@Transactional
public class Translations {

    private final ContentTypes types;

    private final EntityManager entityManager;

    private final KaslLocales locales;

    private final HtmlBodies bodies;

    private final AuditLog auditLog;

    private final ObjectProvider<AiAssistMarks> marks;

    private final ContentTables tables;

    /** 만든다. 번역 만들기를 지원하는 종류는 콘텐츠 종류의 {@link ContentType#translation()}으로 안다. */
    public Translations(ContentTypes types, EntityManager entityManager, KaslLocales locales, HtmlBodies bodies,
            AuditLog auditLog, ObjectProvider<AiAssistMarks> marks, ContentTables tables) {
        this.types = types;
        this.entityManager = entityManager;
        this.locales = locales;
        this.bodies = bodies;
        this.auditLog = auditLog;
        this.marks = marks;
        this.tables = tables;
    }

    /** "번역 만들기"를 지원하는 종류 이름. */
    public List<String> supportedTypes() {
        return types.all()
                .stream()
                .filter(type -> type.translation()
                        .isPresent())
                .map(ContentType::type)
                .toList();
    }

    /**
     * 원문의 글자와 이미지 설명.
     *
     * @param bodyHtml
     *            저장본(번역 화면의 에디터에 넣는 값)
     * @param renderedHtml
     *            원문을 참고용으로 그릴 출력본(정화·렌더된 HTML). 관리자 미리보기와 같아 이미지는 서명된 임시 주소로 나온다
     */
    public record Original(String type, long id, String locale, String title, String bodyHtml,
            RenderedHtml renderedHtml,
            List<ImageDescriptionView> images) {

        public Original {
            images = List.copyOf(images);
        }
    }

    /**
     * 번역 현황: 켠 언어마다 같은 묶음의 글.
     *
     * @throws NotFoundException
     *             없는 종류나 글
     * @throws ForbiddenException
     *             그 종류의 메뉴 조회 권한이 없을 때
     */
    @Transactional(readOnly = true)
    public Overview overview(AdminPrincipal admin, String type, long id) {
        ContentType<?> contentType = requireType(type);
        if (!admin.has(contentType.menu(), PermissionAction.VIEW)) {
            throw new ForbiddenException();
        }
        Publishable post = requirePost(contentType, id);
        List<Publishable> group = group(contentType, post);
        // 묶음은 id 순서다. 번역 글은 원문 뒤에만 생기므로 맨 앞이 원문이다. 원문이 휴지통에 있으면 남은 번역 글을 원문으로 보지 않는다.
        List<TrashedTranslation> trashed = trashed(contentType, post, group);
        Publishable first = group.get(0);
        TrashedTranslation trashedOriginal = trashed.isEmpty() || trashed.get(0)
                .id() > idOf(first)
                        ? null
                        : trashed.get(0);
        long originalId = trashedOriginal == null ? idOf(first) : trashedOriginal.id();
        List<LocaleSlot> slots = new ArrayList<>();
        for (Locale locale : locales.locales()) {
            Publishable found = null;
            for (Publishable member : group) {
                if (member.getLocale()
                        .equals(locale.toLanguageTag())) {
                    found = member;
                    break;
                }
            }
            slots.add(new LocaleSlot(locale.toLanguageTag(), post.getLocale()
                    .equals(locale.toLanguageTag()), found != null && idOf(found) == originalId,
                    found == null
                            ? null
                            : entry(contentType, found),
                    trashed.stream()
                            .anyMatch(row -> row.locale()
                                    .equals(locale.toLanguageTag()))));
        }
        boolean translatable = contentType.translation()
                .isPresent() && canTranslate(admin, contentType);
        return new Overview(type, id, post.getLocale(), post.getTranslationGroupId(), translatable, originalId,
                trashedOriginal == null ? first.getLocale() : trashedOriginal.locale(), slots,
                trashedOriginal == null ? sameAsOriginal(contentType, post, first) : List.of());
    }

    /** 묶음의 휴지통 글. 그 언어의 글이 휴지통 밖에도 있으면 뺀다: 새로 만든 글이 그 자리를 대신했다. */
    private List<TrashedTranslation> trashed(ContentType<?> type, Publishable post, List<Publishable> group) {
        UUID groupId = post.getTranslationGroupId();
        if (groupId == null) {
            return List.of();
        }
        return tables.trashedTranslations(type, groupId)
                .stream()
                .filter(row -> group.stream()
                        .noneMatch(member -> member.getLocale()
                                .equals(row.locale())))
                .toList();
    }

    /**
     * 원문과 글자가 똑같은 부분. "번역 만들기"가 원문을 그대로 복사하므로 고치지 않은 부분이 남는다. 저장된 값으로 본다: 편집기는 원문을 모른다. 번역 만들기를 지원하지 않는 종류는 글자를 읽을 길이
     * 없어 빈 목록이다.
     */
    private List<TranslationPart> sameAsOriginal(ContentType<?> type, Publishable post, Publishable original) {
        Optional<TranslationSource> source = type.translation();
        if (source.isEmpty() || idOf(post) == idOf(original)) {
            return List.of();
        }
        TranslationText mine = source.get()
                .text(idOf(post));
        TranslationText theirs = source.get()
                .text(idOf(original));
        List<TranslationPart> same = new ArrayList<>();
        if (mine.title()
                .strip()
                .equals(theirs.title()
                        .strip())) {
            same.add(TranslationPart.TITLE);
        }
        String body = textOf(mine.bodyHtml());
        if (!body.isBlank() && body.equals(textOf(theirs.bodyHtml()))) {
            same.add(TranslationPart.BODY);
        }
        Map<String, String> descriptions = descriptions(type, original, theirs);
        boolean sameDescription = descriptions(type, post, mine).entrySet()
                .stream()
                .anyMatch(entry -> entry.getValue()
                        .equals(descriptions.get(entry.getKey())));
        if (sameDescription) {
            same.add(TranslationPart.IMAGES);
        }
        return same;
    }

    private static String textOf(String html) {
        return Jsoup.parseBodyFragment(html)
                .text()
                .strip();
    }

    /** 본문 이미지의 파일 id와 설명 글. 설명이 없는 이미지(장식, 설명 요청)는 뺀다. */
    private Map<String, String> descriptions(ContentType<?> type, Publishable post, TranslationText text) {
        Map<String, String> found = new HashMap<>();
        for (ImageDescriptionView image : bodies.forEdit(Owner.of(type.type(), idOf(post)), text.bodyHtml())
                .images()) {
            String alt = image.alt();
            if (alt != null && !alt.isBlank()) {
                found.put(image.fileId(), alt.strip());
            }
        }
        return found;
    }

    /**
     * 원문의 글자를 읽는다(AI 번역 초안과 화면의 원문 보기). 그 메뉴를 보고({@code VIEW}) 만들 수 있는({@code CREATE}) 사람만 읽는다: 원문에는 임시·예약·숨김 글의 본문도
     * 있으므로 보기 권한 없이 내주지 않는다.
     */
    @Transactional(readOnly = true)
    public Original original(AdminPrincipal admin, String type, long id) {
        ContentType<?> contentType = requireType(type);
        TranslationSource source = requireSource(contentType);
        requireTranslate(admin, contentType);
        Publishable post = requirePost(contentType, id);
        TranslationText text = source.text(id);
        Owner owner = Owner.of(type, id);
        BodyView view = bodies.forEdit(owner, text.bodyHtml());
        RenderedHtml rendered = bodies.renderPreview(owner, text.bodyHtml(), Locale.forLanguageTag(post.getLocale()));
        return new Original(type, id, post.getLocale(), text.title(), text.bodyHtml(), rendered, view.images());
    }

    /**
     * 번역 글(임시)을 만든다.
     *
     * @param title
     *            번역한 제목. {@code null}이면 원문 제목을 그대로 복사한다
     * @param body
     *            번역한 본문. {@code null}이면 원문 본문과 이미지 설명을 그대로 복사한다
     * @param aiTranslated
     *            AI가 만든 번역을 사람이 확인하고 저장하는 것이다. AI 모듈이 있으면 "AI 번역"으로 기록한다
     * @throws InvalidInputException
     *             {@code locale}: 켜지 않은 언어, 원문과 같은 언어, 그 언어의 번역이 이미 있음
     */
    public Entry createDraft(AdminPrincipal admin, String type, long id, String localeTag, @Nullable String title,
            @Nullable BodyRequest body, boolean aiTranslated) {
        ContentType<?> contentType = requireType(type);
        TranslationSource source = requireSource(contentType);
        requireTranslate(admin, contentType);
        Publishable post = requirePost(contentType, id);
        Locale target = locales.find(localeTag)
                .orElseThrow(() -> InvalidInputException.of("locale", "kasl.error.unknown-locale"));
        if (post.getLocale()
                .equals(target.toLanguageTag())) {
            throw InvalidInputException.of("locale", "kasl.translation.error.same-locale");
        }
        for (Publishable member : group(contentType, post)) {
            if (member.getLocale()
                    .equals(target.toLanguageTag())) {
                throw InvalidInputException.of("locale", "kasl.translation.error.exists");
            }
        }
        TranslationText text = source.text(id);
        String newTitle = title == null || title.isBlank() ? text.title() : title.strip();
        BodyRequest newBody = body != null ? body : copyBody(type, id, text);
        long newId = source.createDraft(admin, id, target, newTitle, newBody);
        Publishable created = requirePost(contentType, newId);
        UUID group = post.getTranslationGroupId();
        if (group == null) {
            group = UUID.randomUUID();
            post.joinTranslationGroup(group);
        }
        created.joinTranslationGroup(group);
        entityManager.flush();
        if (aiTranslated) {
            marks.ifAvailable(available -> available.mark(Owner.of(type, newId), AiAssistKind.TRANSLATION));
        }
        auditLog.record(AuditEntry.builder(ContentAuditAction.TRANSLATE)
                .target(type, newId, newTitle)
                .detail("source", id)
                .detail("locale", target.toLanguageTag())
                .detail("aiTranslated", aiTranslated && marks.getIfAvailable() != null)
                .build());
        return entry(contentType, created);
    }

    /** 원문의 본문과 이미지 설명을 그대로 옮긴 요청(번역하지 않은 복사). */
    private BodyRequest copyBody(String type, long id, TranslationText text) {
        BodyView view = bodies.forEdit(Owner.of(type, id), text.bodyHtml());
        List<ImageDescriptionRequest> images = new ArrayList<>();
        for (ImageDescriptionView image : view.images()) {
            FocalPointRequest focal = image.focalPoint() == null
                    ? null
                    : new FocalPointRequest(BigDecimal.valueOf(image.focalPoint()
                            .x()),
                            BigDecimal.valueOf(image.focalPoint()
                                    .y()));
            AltState state = image.altState();
            images.add(new ImageDescriptionRequest(image.fileId(), state, image.alt(), image.longDescription(),
                    focal));
        }
        return new BodyRequest(view.html(), images);
    }

    private List<Publishable> group(ContentType<?> type, Publishable post) {
        UUID group = post.getTranslationGroupId();
        if (group == null) {
            return List.of(post);
        }
        return entityManager
                .createQuery("select p from " + type.entityClass()
                        .getName() + " p where p.translationGroupId = :group order by p.id", Publishable.class)
                .setParameter("group", group)
                .getResultList();
    }

    private static long idOf(Publishable post) {
        Long id = post.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 글입니다");
        }
        return id;
    }

    private Entry entry(ContentType<?> type, Publishable post) {
        long id = idOf(post);
        AiAssistKind kind = marks.stream()
                .map(available -> available.find(Owner.of(type.type(), id)))
                .flatMap(Optional::stream)
                .findFirst()
                .orElse(null);
        return new Entry(id, post.getLocale(), post.getStatus(), titleOf(type, post), kind);
    }

    @SuppressWarnings("unchecked")
    private static String titleOf(ContentType<?> type, Publishable post) {
        return ((ContentType<Object>) type).title()
                .apply(post);
    }

    private Publishable requirePost(ContentType<?> type, long id) {
        Object found = entityManager.find(type.entityClass(), id);
        if (!(found instanceof Publishable post)) {
            throw new NotFoundException();
        }
        return post;
    }

    private ContentType<?> requireType(String type) {
        return types.find(type)
                .orElseThrow(NotFoundException::new);
    }

    private static TranslationSource requireSource(ContentType<?> type) {
        return type.translation()
                .orElseThrow(NotFoundException::new);
    }

    /** 번역할 수 있는지: 그 메뉴의 보기({@code VIEW})와 만들기({@code CREATE})를 함께 가진 사람. */
    private static boolean canTranslate(AdminPrincipal admin, ContentType<?> type) {
        return admin.has(type.menu(), PermissionAction.VIEW) && admin.has(type.menu(), PermissionAction.CREATE);
    }

    private static void requireTranslate(AdminPrincipal admin, ContentType<?> type) {
        if (!canTranslate(admin, type)) {
            throw new ForbiddenException();
        }
    }
}
