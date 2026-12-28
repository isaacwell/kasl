package dev.isaacwell.kasl.board;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 게시판 모듈의 설정({@code kasl.board.*}). 게시판은 개발자가 여기에 적는다({@code docs/recipes/modules.md} "기본 게시판"). 규칙은
 * {@link DeclaredBoards}가 본다.
 *
 * @param boards
 *            사이트의 게시판. 적은 순서가 게시판의 순서다
 */
@ModuleApi
@ConfigurationProperties("kasl.board")
public record BoardProperties(@DefaultValue List<BoardSetting> boards) {

    /**
     * 게시판 하나.
     *
     * @param slug
     *            주소 이름. 공개 화면의 주소 {@code /boards/<slug>}에 들어간다
     * @param name
     *            언어마다의 이름(언어 표기 → 이름). 켠 언어마다 적는다. 메뉴와 화면이 이 이름을 함께 쓴다
     * @param formerSlugs
     *            주소를 바꾸기 전의 주소 이름들. 앱이 시작할 때 그 게시판을 새 주소로 옮기고 옛 주소를 새 주소로 잇는다
     */
    public record BoardSetting(@Nullable String slug, @DefaultValue Map<String, String> name,
            @DefaultValue List<String> formerSlugs) {
    }
}
