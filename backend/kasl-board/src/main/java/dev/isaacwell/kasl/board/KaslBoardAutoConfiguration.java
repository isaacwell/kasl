package dev.isaacwell.kasl.board;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.autoconfigure.ConditionalOnAppMode;
import dev.isaacwell.kasl.autoconfigure.KaslAuthAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslContentAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSecurityAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSiteAutoConfiguration;
import dev.isaacwell.kasl.board.internal.BoardAdminController;
import dev.isaacwell.kasl.board.internal.BoardPost;
import dev.isaacwell.kasl.board.internal.BoardPostAdminController;
import dev.isaacwell.kasl.board.internal.BoardPostRepository;
import dev.isaacwell.kasl.board.internal.BoardPostService;
import dev.isaacwell.kasl.board.internal.BoardPublicController;
import dev.isaacwell.kasl.board.internal.BoardPublicPages;
import dev.isaacwell.kasl.board.internal.BoardRepository;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.publishing.AiAssistMarks;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.publishing.TranslationSource;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.web.Redirects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.trash.Trash;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 기본 게시판의 자동 구성. 사이트가 {@code kasl-board}를 의존성에 넣으면 켜진다: 관리자 메뉴 둘(글, 게시판 설정), 콘텐츠 종류, 파일 소유자 종류, 문구 사전, 서비스, 관리자·공개 API,
 * 첫 HTML ({@code docs/recipes/modules.md} "기본 게시판").
 *
 * <p>
 * 엔티티와 리포지토리는 따로 등록하지 않는다. 코어가 {@code dev.isaacwell.kasl} 패키지를 통째로 스캔한다. 테이블은 {@code migrate} 모드가
 * {@code db/kasl-board}에서 만든다. 콘텐츠 기반(공개 상태, 휴지통, 본문)이 켜진 앱에서만 켜진다.
 */
@AutoConfiguration(after = {KaslContentAutoConfiguration.class, KaslAuthAutoConfiguration.class,
        KaslSiteAutoConfiguration.class}, before = KaslSecurityAutoConfiguration.class)
@EnableConfigurationProperties(BoardProperties.class)
@ConditionalOnBean({Publishing.class, Trash.class, HtmlBodies.class, EntityManagerFactory.class, Redirects.class})
class KaslBoardAutoConfiguration {

    /** 문구 사전의 기본 이름. */
    public static final String MESSAGE_BASENAME = "messages/kasl-board";

    /** 관리자 메뉴 "게시판"의 순서. */
    public static final int MENU_ORDER = 200;

    /** 관리자 메뉴 "게시판 설정"의 순서. */
    public static final int SETTINGS_MENU_ORDER = 210;

    // ---- 코어에 알리는 등록 ----

    /**
     * 게시판 모듈 테이블의 보관 성격. 게시글({@code kasl.board_post})은 콘텐츠 종류의 엔티티 테이블이라 자동으로 선언된다.
     */
    @Bean
    RetentionTables boardRetentionTables() {
        return RetentionTables.notHeld("게시판의 설명과 분류(언어별 값 포함): 관리자가 정한 설정 값이고 개인정보·글이 없다", "kasl.board",
                "kasl.board_category", "kasl.board_description", "kasl.board_category_name");
    }

    /** 글 관리 메뉴. 모든 게시판의 글에 함께 적용된다. */
    @Bean
    AdminMenu boardMenu() {
        return AdminMenu
                .core(BoardFeature.MENU, "kasl.board.menu", AdminMenuGroup.CONTENT, PermissionAction.VIEW,
                        PermissionAction.CREATE, PermissionAction.UPDATE, PermissionAction.DELETE)
                .withOrder(MENU_ORDER);
    }

    /** 게시판의 설명과 분류를 다루는 메뉴. 글을 쓰는 권한과 따로 준다. 게시판의 추가·삭제는 사이트 설정이 정하므로 등록·삭제 권한이 없다. */
    @Bean
    AdminMenu boardSettingsMenu() {
        return AdminMenu
                .core(BoardFeature.SETTINGS_MENU, "kasl.board.settings.menu", AdminMenuGroup.SETTINGS,
                        PermissionAction.VIEW, PermissionAction.UPDATE)
                .withOrder(SETTINGS_MENU_ORDER);
    }

    /**
     * 게시판 글의 콘텐츠 종류. 공개 범위·공개 검색·번역 만들기를 여기 한 곳에 붙인다. 서비스는 이 종류에 기대므로 늦게 꺼낸다.
     */
    @Bean
    ContentType<BoardPost> boardPostContent(ObjectProvider<BoardPostService> posts) {
        return ContentType
                .of(BoardFeature.POST_TYPE, BoardPost.class, BoardFeature.MENU, "kasl.board.post.label",
                        BoardPost::getTitle)
                // 게시판의 공개된 글은 로그인 없이 누구나 읽는다(게시판마다의 공개 범위가 없다). 방문자 AI의 지식에 넣는다
                .publicContentWithSearch()
                .withHtmlColumns("body")
                // 사이트 설정에서 빠진 게시판의 글은 공개 상태여도 방문자에게 보이지 않는다
                .withPublicCondition(id -> posts.getObject()
                        .isOpen(id))
                // "번역 만들기"를 지원한다
                .withTranslation(TranslationSource.of(id -> posts.getObject()
                        .translationText(id),
                        (admin, sourceId, target, title, body) -> posts.getObject()
                                .createTranslationDraft(admin, sourceId, target, title, body)));
    }

    @Bean
    FileOwnerType boardPostFiles() {
        return FileOwnerType.of(BoardFeature.POST_TYPE, BoardFeature.MENU);
    }

    @Bean
    MessageBasenames boardMessageBasenames() {
        return () -> List.of(MESSAGE_BASENAME);
    }

    // ---- 서비스 ----

    /** 사이트 설정에 적은 게시판의 목록. 설정이 틀리면 시작을 막는다. */
    @Bean
    DeclaredBoards declaredBoards(BoardProperties properties, KaslLocales locales) {
        return DeclaredBoards.of(properties, locales);
    }

    /**
     * 요청을 받기 전에 게시판의 행을 사이트 설정에 맞춘다. DB를 바꾸는 일이라 서버 명령과 조건 보고 모드에서는 하지 않는다: 살펴보기만 하는 명령이 게시판을 만들거나 파일의 공개 범위를 바꾸지 않게
     * 한다.
     */
    @Bean
    @ConditionalOnAppMode
    SmartInitializingSingleton declaredBoardSync(BoardService boards) {
        return boards::syncDeclared;
    }

    @Bean
    BoardService boardService(BoardRepository repository, BoardPostRepository posts, AuditLog auditLog,
            Redirects redirects, KaslLocales locales, DeclaredBoards declared, StoredFiles files) {
        return new BoardService(repository, posts, auditLog, redirects, locales, declared, files);
    }

    @Bean
    BoardPostService boardPostService(BoardPostRepository repository, BoardRepository boards, Publishing publishing,
            Trash trash, HtmlBodies bodies, StoredFiles files, FileAccess fileAccess, AuditLog auditLog,
            KaslLocales locales, Redirects redirects, ObjectProvider<AiAssistMarks> aiMarks,
            DeclaredBoards declared) {
        return new BoardPostService(repository, boards, publishing, trash, bodies, files, fileAccess, auditLog,
                locales, redirects, aiMarks, declared);
    }

    /** 웹 서버가 뜨는 앱 모드에서만: 관리자·공개 API와 첫 HTML. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        BoardAdminController boardAdminController(BoardService service) {
            return new BoardAdminController(service);
        }

        @Bean
        BoardPostAdminController boardPostAdminController(BoardPostService service, BoardService boards) {
            return new BoardPostAdminController(service, boards);
        }

        @Bean
        BoardPublicController boardPublicController(BoardService boards, BoardPostService posts) {
            return new BoardPublicController(boards, posts);
        }

        @Bean
        BoardPublicPages boardPublicPages(BoardService boards, BoardPostService posts, StoredFiles files) {
            return new BoardPublicPages(boards, posts, files);
        }
    }
}
