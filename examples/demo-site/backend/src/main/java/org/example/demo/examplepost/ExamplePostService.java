package org.example.demo.examplepost;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import dev.isaacwell.kasl.publishing.AiAssistMarks;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.PublishStatusRequest;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.publishing.TranslationText;
import dev.isaacwell.kasl.tags.TagCount;
import dev.isaacwell.kasl.tags.Tags;
import dev.isaacwell.kasl.trash.Trash;
import dev.isaacwell.kasl.viewcount.ViewCounts;
import dev.isaacwell.kasl.web.RssItem;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostAdminDetail;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostAdminItem;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostAttachment;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostDetail;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostRequest;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostSitemapItem;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostSummary;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostTagPage;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 견본 게시물의 업무 규칙. 공개용 메소드와 관리용 메소드를 함께 둔다.
 *
 * <p>
 * 공개용 메소드는 공개 상태({@code PUBLISHED})이고 요청한 언어인 글만 돌려준다. 임시·예약·숨김·휴지통 글은 "없음"이다. 첫 HTML과 sitemap도 이 메소드를 쓴다.
 */
@Service
public class ExamplePostService {

    private static final Sort NEWEST = Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"));

    private static final Sort ADMIN_ORDER = Sort.by(Sort.Order.desc("id"));

    private final ExamplePostRepository repository;

    private final Publishing publishing;

    private final Trash trash;

    private final HtmlBodies bodies;

    private final StoredFiles files;

    private final FileAccess fileAccess;

    private final AuditLog auditLog;

    private final KaslLocales locales;

    private final ViewCounts viewCounts;

    private final ObjectProvider<AiAssistMarks> aiMarks;

    private final Tags tags;

    private final ExamplePostEventTexts eventTexts;

    ExamplePostService(ExamplePostRepository repository, Publishing publishing, Trash trash, HtmlBodies bodies,
            StoredFiles files, FileAccess fileAccess, AuditLog auditLog, KaslLocales locales, ViewCounts viewCounts,
            ObjectProvider<AiAssistMarks> aiMarks, Tags tags, ExamplePostEventTexts eventTexts) {
        this.eventTexts = eventTexts;
        this.aiMarks = aiMarks;
        this.tags = tags;
        this.repository = repository;
        this.publishing = publishing;
        this.trash = trash;
        this.bodies = bodies;
        this.files = files;
        this.fileAccess = fileAccess;
        this.auditLog = auditLog;
        this.locales = locales;
        this.viewCounts = viewCounts;
    }

    // ---- 공개용 ----

    /**
     * 공개 목록: 그 언어의 공개 글을 게시 시각의 내림차순으로.
     */
    @Transactional(readOnly = true)
    public PageResponse<ExamplePostSummary> findPublished(Locale locale, @Nullable String query,
            PageRequestParams page) {
        Pageable pageable = page.toPageable(NEWEST);
        String tag = locale.toLanguageTag();
        Optional<String> pattern = SearchPattern.contains(query);
        Page<ExamplePost> found = pattern.isPresent()
                ? repository.searchByStatusAndLocale(PublishStatus.PUBLISHED, tag, pattern.get(), pageable)
                : repository.findByStatusAndLocale(PublishStatus.PUBLISHED, tag, pageable);
        return PageResponse.of(found)
                .map(ExamplePostSummary::from);
    }

    /**
     * 공개 상세. 이 요청을 그 글의 조회로 센다: 공개 API와 첫 HTML이 이 메소드를 함께 쓰고, 같은 방문자는 하루에 한 번만 세어진다. 봇과 웹 요청 밖의 호출은 세지 않는다.
     *
     * @throws NotFoundException
     *             없는 글, 공개가 아닌 글, 다른 언어의 글
     */
    @Transactional(readOnly = true)
    public ExamplePostDetail getPublished(long id, Locale locale) {
        ExamplePost post = repository.findByIdAndStatusAndLocale(id, PublishStatus.PUBLISHED, locale.toLanguageTag())
                .orElseThrow(NotFoundException::new);
        Owner owner = owner(id);
        viewCounts.record(owner);
        return new ExamplePostDetail(id, post.getTitle(), post.getLocale(), post.getPublishedAt(),
                bodies.render(owner, post.getBody(), locale),
                files.publicDocuments(owner, ExamplePostFeature.ATTACHMENT_ROLE), viewCounts.get(owner),
                publicLabel(owner), tags.names(owner), post.getStartsOn(), post.getEndsOn(), post.getVenue());
    }

    /**
     * 공개 태그 목록: 그 언어의 공개 글에 붙은 태그와 글 수. 임시·예약·숨김·휴지통 글에만 붙은 태그는 나오지 않는다.
     */
    @Transactional(readOnly = true)
    public List<TagCount> findPublishedTags(Locale locale) {
        return tags.publicTags(ExamplePostFeature.TYPE, locale);
    }

    /**
     * 공개 태그별 목록: 그 태그가 붙은 그 언어의 공개 글(최근 공개순).
     *
     * @throws NotFoundException
     *             공개 글에 붙은 적이 없는 태그(임시 글에만 붙은 태그 포함)
     */
    @Transactional(readOnly = true)
    public ExamplePostTagPage findPublishedByTag(Locale locale, String tag, PageRequestParams page) {
        String name = tags.publicName(ExamplePostFeature.TYPE, locale, tag)
                .orElseThrow(NotFoundException::new);
        PageResponse<Long> ids = tags.publishedIds(ExamplePostFeature.TYPE, locale, tag, page);
        Map<Long, ExamplePost> posts = new LinkedHashMap<>();
        for (ExamplePost post : repository.findAllById(ids.items())) {
            posts.put(ExamplePostDtos.idOf(post), post);
        }
        List<ExamplePostSummary> items = new ArrayList<>();
        for (Long id : ids.items()) {
            ExamplePost post = posts.get(id);
            if (post != null) {
                items.add(ExamplePostSummary.from(post));
            }
        }
        return new ExamplePostTagPage(name, PageResponse.of(items, page, ids.totalItems()));
    }

    /**
     * RSS 피드에 실을 그 언어의 최근 공개 글. 행사 날짜와 장소를 먼저 적고, 본문 대신 앞부분의 평문 요약을 싣는다.
     */
    @Transactional(readOnly = true)
    public List<RssItem> findPublishedForFeed(Locale locale, int limit) {
        List<ExamplePost> posts = repository
                .findByStatusAndLocale(PublishStatus.PUBLISHED, locale.toLanguageTag(),
                        PageRequest.of(0, limit, NEWEST))
                .getContent();
        Map<Long, List<String>> names = tags.names(ExamplePostFeature.TYPE, posts.stream()
                .map(ExamplePostDtos::idOf)
                .toList());
        return posts.stream()
                .map(post -> new RssItem(ExamplePostPublicPages.LIST_PATH + "/" + ExamplePostDtos.idOf(post),
                        post.getTitle(), feedSummary(post, locale), post.getPublishedAt(),
                        names.getOrDefault(ExamplePostDtos.idOf(post), List.of())))
                .toList();
    }

    /** "행사 날짜: … / 장소: … / 본문 요약". */
    private String feedSummary(ExamplePost post, Locale locale) {
        List<String> parts = new ArrayList<>(
                eventTexts.lines(post.getStartsOn(), post.getEndsOn(), post.getVenue(), locale));
        parts.add(RssItem.summaryOf(post.getBody()));
        return String.join(" / ", parts);
    }

    /**
     * sitemap에 넣을 그 언어의 공개 글.
     */
    @Transactional(readOnly = true)
    public List<ExamplePostSitemapItem> findPublishedForSitemap(Locale locale) {
        return repository
                .findTop50000ByStatusAndLocaleOrderByIdDesc(PublishStatus.PUBLISHED, locale.toLanguageTag())
                .stream()
                .map(post -> new ExamplePostSitemapItem(ExamplePostDtos.idOf(post), post.getUpdatedAt(),
                        post.getTranslationGroupId()))
                .toList();
    }

    /**
     * 그 글의 공개된 다른 언어판: 언어(BCP 47) → 글의 id. 첫 HTML의 {@code hreflang}에 쓴다. 번역 묶음이 없으면 비어 있다.
     */
    @Transactional(readOnly = true)
    public Map<String, Long> findPublishedTranslations(long id) {
        UUID group = repository.findById(id)
                .map(ExamplePost::getTranslationGroupId)
                .orElse(null);
        Map<String, Long> translations = new LinkedHashMap<>();
        if (group == null) {
            return translations;
        }
        for (ExamplePost post : repository.findByTranslationGroupIdAndStatus(group, PublishStatus.PUBLISHED)) {
            translations.put(post.getLocale(), ExamplePostDtos.idOf(post));
        }
        return translations;
    }

    // ---- 관리용 ----

    /**
     * 관리자 목록: 휴지통에 없는 글 전부(상태를 가리지 않는다), 최근에 만든 것부터.
     *
     * @param locale
     *            언어 필터(BCP 47). {@code null}이나 빈 값이면 모든 언어. 사이트 언어에서 꺼진 언어도 받는다(그 언어의 글을 찾아 정리할 수 있게)
     */
    @Transactional(readOnly = true)
    public PageResponse<ExamplePostAdminItem> find(@Nullable String locale, @Nullable String query,
            PageRequestParams page) {
        Pageable pageable = page.toPageable(ADMIN_ORDER);
        Optional<String> pattern = SearchPattern.contains(query);
        String language = KaslLocales.filterTag(locale);
        Page<ExamplePost> found;
        if (language == null) {
            found = pattern.isPresent()
                    ? repository.searchAll(pattern.get(), pageable)
                    : repository.findAll(pageable);
        } else {
            found = pattern.isPresent()
                    ? repository.searchByLocale(language, pattern.get(), pageable)
                    : repository.findByLocale(language, pageable);
        }
        AiAssistMarks marks = aiMarks.getIfAvailable();
        Map<Long, AiAssistKind> assists = marks == null
                ? Map.of()
                : marks.findAll(ExamplePostFeature.TYPE, found.getContent()
                        .stream()
                        .map(ExamplePostDtos::idOf)
                        .toList());
        return PageResponse.of(found)
                .map(post -> ExamplePostAdminItem.from(post, assists.get(ExamplePostDtos.idOf(post))));
    }

    /**
     * 관리자 상세(편집 화면에 넣을 값).
     */
    @Transactional(readOnly = true)
    public ExamplePostAdminDetail get(long id) {
        return adminDetail(require(id));
    }

    /**
     * 미리보기: 공개 상세와 같은 모양이되 공개가 아닌 글도 보여 주고, 파일 주소가 서명된 임시 주소다.
     */
    @Transactional(readOnly = true)
    public ExamplePostDetail preview(long id) {
        ExamplePost post = require(id);
        Owner owner = owner(id);
        Locale locale = Locale.forLanguageTag(post.getLocale());
        return new ExamplePostDetail(id, post.getTitle(), post.getLocale(), post.getPublishedAt(),
                bodies.renderPreview(owner, post.getBody(), locale),
                files.previewDocuments(owner, ExamplePostFeature.ATTACHMENT_ROLE), viewCounts.get(owner),
                publicLabel(owner), tags.names(owner), post.getStartsOn(), post.getEndsOn(), post.getVenue());
    }

    /**
     * 등록. 새 글은 임시 상태다. 공개는 {@link #changeStatus}로 한다.
     */
    @Transactional
    public ExamplePostAdminDetail create(AdminPrincipal admin, ExamplePostRequest request) {
        requireEventDates(request);
        ExamplePost post = repository.save(new ExamplePost(localeOf(request.locale()), request.title(),
                request.startsOn(), request.endsOn(), request.venue()));
        applyContent(admin, post, request);
        applyTags(post, request);
        aiMarks.ifAvailable(marks -> marks.claim(owner(ExamplePostDtos.idOf(post)), request.aiAssist()));
        auditLog.record(AuditEntry.builder(ExamplePostAction.CREATE)
                .target(ExamplePostFeature.TYPE, post.getId(), post.getTitle())
                .build());
        repository.flush();
        return adminDetail(post);
    }

    /**
     * 수정.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     */
    @Transactional
    public ExamplePostAdminDetail update(AdminPrincipal admin, long id, ExamplePostRequest request) {
        requireEventDates(request);
        ExamplePost post = require(id);
        post.beginEdit(request.version());
        post.changeTitle(request.title());
        post.changeEvent(request.startsOn(), request.endsOn(), request.venue());
        applyContent(admin, post, request);
        applyTags(post, request);
        aiMarks.ifAvailable(marks -> marks.claim(owner(id), request.aiAssist()));
        // 공개 중인 글을 고치면서 설명 없는 이미지가 생기지 않았는지 본다.
        publishing.verify(post);
        auditLog.record(AuditEntry.builder(ExamplePostAction.UPDATE)
                .target(ExamplePostFeature.TYPE, id, post.getTitle())
                .build());
        repository.flush();
        return adminDetail(post);
    }

    /**
     * 공개 상태 변경(공개, 예약, 숨김, 임시). 설명 없는 이미지 검사, 파일 공개 범위, 감사 기록은 {@code Publishing}이 한다.
     */
    @Transactional
    public ExamplePostAdminDetail changeStatus(long id, PublishStatusRequest request) {
        ExamplePost post = require(id);
        publishing.apply(post, request);
        repository.flush();
        return adminDetail(post);
    }

    /**
     * 삭제: 휴지통으로 옮긴다. 복구와 영구 삭제는 코어의 휴지통 화면이 한다.
     */
    @Transactional
    public void delete(long id) {
        trash.moveToTrash(require(id));
    }

    private void applyContent(AdminPrincipal admin, ExamplePost post, ExamplePostRequest request) {
        Owner owner = owner(ExamplePostDtos.idOf(post));
        SavedBody body = bodies.save(admin, owner, request.body());
        post.changeBody(body.html(), body.sanitizerVersion());

        List<String> attachments = request.attachmentFileIds() == null ? List.of() : request.attachmentFileIds();
        List<String> linked = files.links(owner, ExamplePostFeature.ATTACHMENT_ROLE)
                .stream()
                .map(link -> link.file()
                        .id())
                .toList();
        // 새로 붙이는 파일만 확인한다: 자기가 올린 임시 파일이거나, 볼 수 있는 글에 쓰인 파일이어야 한다.
        List<String> added = attachments.stream()
                .filter(fileId -> !linked.contains(fileId))
                .toList();
        fileAccess.requireLinkable(admin, added);
        for (String fileId : added) {
            if (files.find(fileId)
                    .filter(file -> file.kind() == FileKind.DOCUMENT)
                    .isEmpty()) {
                throw InvalidInputException.of("attachmentFileIds", "kasl.files.error.unknown-file");
            }
        }
        files.link(owner, ExamplePostFeature.ATTACHMENT_ROLE, attachments);
    }

    /** 행사 종료일은 시작일과 같거나 뒤여야 한다. 칸 하나의 검증 애너테이션으로 볼 수 없어 여기서 보고, 오류를 종료일 칸에 붙인다. */
    private static void requireEventDates(ExamplePostRequest request) {
        LocalDate endsOn = request.endsOn();
        if (endsOn != null && endsOn.isBefore(request.startsOn())) {
            throw InvalidInputException.of("endsOn", "site.example-post.error.ends-before-starts");
        }
    }

    /** 요청의 태그를 저장한다. 정규화·감사 기록은 코어가 한다(바뀐 경우에만 기록). */
    private void applyTags(ExamplePost post, ExamplePostRequest request) {
        tags.set(owner(ExamplePostDtos.idOf(post)), Locale.forLanguageTag(post.getLocale()), request.tags());
    }

    private ExamplePostAdminDetail adminDetail(ExamplePost post) {
        long id = ExamplePostDtos.idOf(post);
        Owner owner = owner(id);
        List<ExamplePostAttachment> attachments = new ArrayList<>();
        for (FileLink link : files.links(owner, ExamplePostFeature.ATTACHMENT_ROLE)) {
            attachments.add(new ExamplePostAttachment(link.file()
                    .id(),
                    link.file()
                            .originalName(),
                    link.file()
                            .sizeBytes()));
        }
        return new ExamplePostAdminDetail(id, post.getTitle(), post.getLocale(), post.getStatus(),
                post.getPublishedAt(), post.getScheduledAt(), bodies.forEdit(owner, post.getBody()), attachments,
                publishing.missingDescriptions(post), ExamplePostDtos.updatedAtOf(post), post.getVersion(),
                aiMarks.stream()
                        .map(marks -> marks.find(owner))
                        .flatMap(Optional::stream)
                        .findFirst()
                        .orElse(null),
                tags.names(owner), post.getStartsOn(), post.getEndsOn(), post.getVenue());
    }

    private @Nullable AiAssistKind publicLabel(Owner owner) {
        return aiMarks.stream()
                .map(marks -> marks.publicLabel(owner))
                .flatMap(Optional::stream)
                .findFirst()
                .orElse(null);
    }

    // ---- 번역 만들기 (콘텐츠 종류의 withTranslation이 이 둘을 잇고, 코어의 Translations가 부른다. ExamplePostFeature) ----

    /**
     * 번역할 글자.
     */
    @Transactional(readOnly = true)
    public TranslationText translationText(long id) {
        ExamplePost post = require(id);
        return new TranslationText(post.getTitle(), post.getBody());
    }

    /**
     * 원문에서 새 언어의 임시 글을 만든다: 제목과 본문은 받은 값을 쓰고 행사 날짜·장소와 첨부는 원문에서 복사한다(장소의 이름은 사람이 새 언어로 고친다). 번역 묶음은 코어가 맞춘다.
     *
     * @return 새 글의 id
     */
    @Transactional
    public long createTranslationDraft(AdminPrincipal admin, long sourceId, Locale target, String title,
            BodyRequest body) {
        ExamplePost source = require(sourceId);
        ExamplePost post = repository
                .save(new ExamplePost(target, title, source.getStartsOn(), source.getEndsOn(), source.getVenue()));
        Owner owner = owner(ExamplePostDtos.idOf(post));
        SavedBody saved = bodies.save(admin, owner, body);
        post.changeBody(saved.html(), saved.sanitizerVersion());
        List<String> attachments = files.links(owner(sourceId), ExamplePostFeature.ATTACHMENT_ROLE)
                .stream()
                .map(link -> link.file()
                        .id())
                .toList();
        fileAccess.requireLinkable(admin, attachments);
        files.link(owner, ExamplePostFeature.ATTACHMENT_ROLE, attachments);
        auditLog.record(AuditEntry.builder(ExamplePostAction.CREATE)
                .target(ExamplePostFeature.TYPE, post.getId(), post.getTitle())
                .detail("translationOf", sourceId)
                .build());
        repository.flush();
        return ExamplePostDtos.idOf(post);
    }

    private ExamplePost require(long id) {
        return repository.findById(id)
                .orElseThrow(NotFoundException::new);
    }

    private Locale localeOf(@Nullable String tag) {
        if (tag == null || tag.isBlank()) {
            return locales.defaultLocale();
        }
        return locales.find(tag)
                .orElseThrow(() -> InvalidInputException.of("locale", "kasl.error.unknown-locale"));
    }

    private static Owner owner(long id) {
        return Owner.of(ExamplePostFeature.TYPE, id);
    }
}
