package dev.isaacwell.kasl.access;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

/**
 * 다른 영역의 테스트가 국내 IP 목록을 올리고 내릴 때 쓰는 도구. 목록은 메모리에도 남으므로 올린 테스트가 꼭 내려야 한다. 남으면 뒤에 실행되는 테스트에서 "관리자 접속은 국내 IP만"이 적용된다.
 */
public final class KrIpListFixture {

    private KrIpListFixture() {
    }

    /** 테스트에서 국내로 보는 목록(문서용 대역 198.51.100.0/24)을 올린다. */
    public static void load(KrIpRanges krIpRanges) {
        AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
    }

    /** 목록 파일을 지우고 읽어 둔 목록과 규칙 캐시를 비운다. */
    public static void unload(KrIpRanges krIpRanges, IpAccess ipAccess) {
        try {
            Files.deleteIfExists(AccessTestSupport.krListFile(krIpRanges));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        krIpRanges.clear();
        ipAccess.refresh();
    }
}
