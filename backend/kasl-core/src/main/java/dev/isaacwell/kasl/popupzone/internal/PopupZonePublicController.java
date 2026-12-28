package dev.isaacwell.kasl.popupzone.internal;

import dev.isaacwell.kasl.popupzone.PopupZone;
import dev.isaacwell.kasl.popupzone.PopupZoneCard;
import dev.isaacwell.kasl.popupzone.PopupZonePlacement;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 팝업존의 공개 API. 게시 기간 안의 공지만 내보낸다. 언어는 쿼리 {@code locale}이 정한다.
 */
@RestController
public class PopupZonePublicController {

    /** 공개 API의 주소. */
    public static final String BASE = PopupZone.PUBLIC_API;

    private final PopupZone popupZone;

    /**
     * @param popupZone
     *            팝업존 서비스
     */
    public PopupZonePublicController(PopupZone popupZone) {
        this.popupZone = popupZone;
    }

    /**
     * 지금 게시 중인 공지(순서대로).
     *
     * @param placement
     *            위치({@code TOP}, {@code LEFT}, {@code RIGHT}, {@code CONTENT}). 없으면 사이트 화면이 그리는 모든 위치. 그 밖의 위치는 400이다
     */
    @GetMapping(BASE)
    List<PopupZoneCard> list(Locale locale, @RequestParam(required = false) @Nullable PopupZonePlacement placement) {
        return popupZone.active(locale, placement);
    }
}
