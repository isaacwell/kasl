package dev.isaacwell.kasl.release.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 화면의 버전 정보: KASL 버전과 릴리스 정보, 그 옆의 오픈소스 고지 링크. 전체 오픈소스 목록(SBOM)은 내지 않는다(서버의 {@code kasl-cmd <사이트> sbom}이 본다).
 * 최고관리자만 부른다.
 */
@RestController
public class SystemInfoController {

    /** 버전 정보를 받는 주소. */
    public static final String INFO_PATH = "/api/admin/system/info";

    /** 서버의 오픈소스 고지 파일(평문)을 받는 주소. */
    public static final String NOTICES_PATH = "/api/admin/system/notices";

    /** 오픈소스 고지의 구조(서버와 화면, JSON)를 받는 주소. */
    public static final String NOTICE_DATA_PATH = "/api/admin/system/notices/data";

    private final SoftwareInventory inventory;

    private final ReleaseInfo release;

    /**
     * @param inventory
     *            jar의 SBOM과 고지 파일
     * @param release
     *            jar의 버전 정보
     */
    public SystemInfoController(SoftwareInventory inventory, ReleaseInfo release) {
        this.inventory = inventory;
        this.release = release;
    }

    /**
     * 버전과 릴리스 정보. 개발 빌드는 태그·커밋이 null이다.
     */
    @GetMapping(INFO_PATH)
    @SuperAdminOnly
    SystemInfo info() {
        return new SystemInfo(release.kaslVersion(), release.siteVersion(), release.releaseTag(),
                release.releaseCommit(), inventory.hasNotices());
    }

    /**
     * 서버 오픈소스 고지 원문(text/plain, 내려받기용). 화면 고지 원문은 공개 주소 {@code /assets/licenses.txt}다. 고지 파일이 없는 빌드(개발 중)는 404.
     *
     * @throws NotFoundException
     *             고지 파일이 없을 때
     */
    @GetMapping(NOTICES_PATH)
    @SuperAdminOnly
    ResponseEntity<String> notices() {
        String text = inventory.backendNotices()
                .orElseThrow(NotFoundException::new);
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noStore())
                .body(text);
    }

    /**
     * 오픈소스 고지의 구조(서버와 화면). 관리자 화면이 표와 원문으로 그린다. 둘 다 없는 빌드(개발 중)는 404.
     *
     * @throws NotFoundException
     *             고지가 하나도 없을 때
     */
    @GetMapping(NOTICE_DATA_PATH)
    @SuperAdminOnly
    ResponseEntity<NoticeData> noticeData() {
        @Nullable
        ThirdPartyNotices server = inventory.backendNoticeData()
                .orElse(null);
        @Nullable
        ThirdPartyNotices browser = inventory.frontendNoticeData()
                .orElse(null);
        if (server == null && browser == null) {
            throw new NotFoundException();
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new NoticeData(server, browser));
    }

    /**
     * 오픈소스 고지의 구조.
     *
     * @param server
     *            서버 구성 요소의 고지. 없는 빌드는 null
     * @param browser
     *            화면(브라우저) 구성 요소의 고지. 없는 빌드는 null
     */
    public record NoticeData(@Nullable ThirdPartyNotices server, @Nullable ThirdPartyNotices browser) {
    }

    /**
     * 버전 정보.
     *
     * @param kaslVersion
     *            KASL 버전
     * @param siteVersion
     *            사이트 버전
     * @param releaseTag
     *            릴리스 태그. 개발 빌드는 null
     * @param releaseCommit
     *            릴리스 커밋. 개발 빌드는 null
     * @param noticesAvailable
     *            오픈소스 고지 파일이 있는지(없으면 화면이 링크를 두지 않는다)
     */
    public record SystemInfo(@Nullable String kaslVersion, @Nullable String siteVersion, @Nullable String releaseTag,
            @Nullable String releaseCommit, boolean noticesAvailable) {
    }
}
