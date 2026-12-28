package org.example.demo.examplepage;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.BodyView;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.example.demo.examplepage.ExamplePageDtos.ExamplePageAdminView;
import org.example.demo.examplepage.ExamplePageDtos.ExamplePageRequest;
import org.example.demo.examplepage.ExamplePageDtos.ExamplePageView;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 견본 페이지의 업무 규칙. 공개용 메소드와 관리용 메소드를 함께 둔다.
 *
 * <p>
 * 공개 상태가 없는 기능이라 저장하면 바로 공개된다. 그래서 본문의 이미지에는 설명이 있어야 저장되고(설명 요청 상태로는 둘 수 없다), 파일의 공개 범위를 저장할 때 공개로 알린다.
 */
@Service
public class ExamplePageService {

    private final ExamplePageRepository repository;

    private final HtmlBodies bodies;

    private final StoredFiles files;

    private final AuditLog auditLog;

    private final KaslLocales locales;

    ExamplePageService(ExamplePageRepository repository, HtmlBodies bodies, StoredFiles files, AuditLog auditLog,
            KaslLocales locales) {
        this.repository = repository;
        this.bodies = bodies;
        this.files = files;
        this.auditLog = auditLog;
        this.locales = locales;
    }

    // ---- 공개용 ----

    /**
     * 그 언어판의 페이지.
     *
     * @throws NotFoundException
     *             그 언어판을 아직 저장한 적이 없을 때
     */
    @Transactional(readOnly = true)
    public ExamplePageView getPublic(Locale locale) {
        ExamplePage page = repository.findByLocale(locale.toLanguageTag())
                .orElseThrow(NotFoundException::new);
        return new ExamplePageView(page.getLocale(), page.getTitle(),
                bodies.render(owner(page), page.getBody(), locale), page.getUpdatedAt());
    }

    // ---- 관리용 ----

    /**
     * 편집 화면에 넣을 값. 아직 저장한 적이 없는 언어판은 빈 값과 {@code version = null}이다.
     */
    @Transactional(readOnly = true)
    public ExamplePageAdminView get(@Nullable String localeTag) {
        Locale locale = localeOf(localeTag);
        Optional<ExamplePage> found = repository.findByLocale(locale.toLanguageTag());
        if (found.isEmpty()) {
            return new ExamplePageAdminView(locale.toLanguageTag(), "", new BodyView("", List.of()), null, null);
        }
        return adminView(found.get());
    }

    /**
     * 저장. 그 언어판이 없으면 만든다.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때(처음 저장인 줄 알았는데 이미 있을 때 포함)
     */
    @Transactional
    public ExamplePageAdminView save(AdminPrincipal admin, ExamplePageRequest request) {
        Locale locale = localeOf(request.locale());
        Optional<ExamplePage> found = repository.findByLocale(locale.toLanguageTag());
        Long version = request.version();
        ExamplePage page;
        if (found.isEmpty()) {
            if (version != null) {
                throw new ConflictException();
            }
            page = repository.save(new ExamplePage(locale, request.title()));
        } else {
            page = found.get();
            page.beginEdit(version);
            page.changeTitle(request.title());
        }
        Owner owner = owner(page);
        // 저장하면 바로 공개되는 기능: 본문을 붙이기 전에 알려야 설명 요청 상태의 이미지가 거부된다.
        files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
        SavedBody body = bodies.save(admin, owner, request.body());
        page.changeBody(body.html(), body.sanitizerVersion());
        auditLog.record(AuditEntry.builder(ExamplePageAction.UPDATE)
                .target(ExamplePageFeature.TYPE, page.getId(), page.getTitle())
                .detail("locale", page.getLocale())
                .build());
        repository.flush();
        return adminView(page);
    }

    private ExamplePageAdminView adminView(ExamplePage page) {
        return new ExamplePageAdminView(page.getLocale(), page.getTitle(), bodies.forEdit(owner(page), page.getBody()),
                page.getUpdatedAt(), page.getVersion());
    }

    private Locale localeOf(@Nullable String tag) {
        if (tag == null || tag.isBlank()) {
            return locales.defaultLocale();
        }
        return locales.find(tag)
                .orElseThrow(() -> InvalidInputException.of("locale", "kasl.error.unknown-locale"));
    }

    private static Owner owner(ExamplePage page) {
        Long id = page.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 페이지입니다");
        }
        return Owner.of(ExamplePageFeature.TYPE, id);
    }
}
