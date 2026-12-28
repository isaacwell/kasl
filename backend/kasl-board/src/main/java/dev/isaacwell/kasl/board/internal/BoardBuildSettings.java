package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.autoconfigure.BuildSettingsSection;
import dev.isaacwell.kasl.board.BoardProperties;
import dev.isaacwell.kasl.board.DeclaredBoards;
import dev.isaacwell.kasl.board.DeclaredBoards.DeclaredBoard;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;

/**
 * 설정에 적은 게시판의 주소 이름과 이름을 프론트 빌드에 넘긴다({@code SiteConfig.boards}). 메뉴가 게시판을 주소 이름으로 가리키고 이름을 여기서 읽으므로, 메뉴와 게시판이 어긋나면 프론트
 * 빌드가 실패한다.
 */
public final class BoardBuildSettings implements BuildSettingsSection {

    @Override
    public String name() {
        return "boards";
    }

    @Override
    public String settingName() {
        return "kasl.board.boards";
    }

    @Override
    public Object value(Binder binder, KaslLocales locales) {
        BoardProperties properties = binder.bindOrCreate("kasl.board", Bindable.of(BoardProperties.class));
        return DeclaredBoards.of(properties, locales)
                .all()
                .stream()
                .map(BoardBuildSettings::valueOf)
                .toList();
    }

    private static Map<String, Object> valueOf(DeclaredBoard board) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("slug", board.slug());
        value.put("name", board.names());
        return value;
    }
}
