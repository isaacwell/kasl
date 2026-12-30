package dev.isaacwell.kasl.member.internal;

import com.google.common.net.InternetDomainName;
import java.net.URI;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 회원 업로드를 켠 사이트의 media 도메인 검사.
 *
 * <p>
 * 회원이 올린 파일이 본 사이트와 같은 사이트(same-site)에서 열리면, 그 파일로 스크립트가 실행됐을 때 본 사이트에 쿠키를 심을 수 있다(cookie tossing). 그래서 media 도메인의
 * <b>등록 도메인</b>(공개 접미사 목록 기준 eTLD+1)이 본 사이트와 달라야 한다: {@code a.example.org}와 {@code m.example.org}는 둘 다
 * {@code example.org}라 안 되고, {@code example.or.kr}과 {@code example-media.or.kr}은 된다.
 */
public final class MemberUploadDomains {

    private MemberUploadDomains() {
    }

    /**
     * 주소의 호스트에서 등록 도메인(eTLD+1)을 구한다.
     *
     * @return 등록 도메인. 공개 접미사 아래의 이름이 아니면(localhost, IP 주소, 접미사 그 자체) {@code null}
     */
    public static @Nullable String registrableDomain(@Nullable URI url) {
        String host = url == null ? null : url.getHost();
        if (host == null || host.isBlank() || !InternetDomainName.isValid(host)) {
            return null;
        }
        InternetDomainName name = InternetDomainName.from(host.toLowerCase(Locale.ROOT));
        return name.isUnderPublicSuffix() || name.isTopPrivateDomain()
                ? name.topPrivateDomain()
                        .toString()
                : null;
    }

    /**
     * 회원 업로드를 켠 사이트의 주소 구성을 검사한다.
     *
     * @param siteUrl
     *            본 사이트의 주소({@code kasl.site.base-url})
     * @param mediaUrl
     *            media 도메인의 주소({@code kasl.media.base-url})
     * @param production
     *            운영 환경인지. 운영에서는 두 주소가 모두 있어야 하고 등록 도메인을 구할 수 있어야 한다. 개발 환경(localhost)에서는 둘 다 등록 도메인을 구할 수 있을 때만 비교한다
     * @throws IllegalStateException
     *             등록 도메인이 같거나, 운영 환경에서 판정할 수 없을 때
     */
    public static void verify(@Nullable URI siteUrl, @Nullable URI mediaUrl, boolean production) {
        String site = registrableDomain(siteUrl);
        String media = registrableDomain(mediaUrl);
        if (site == null || media == null) {
            if (production) {
                throw new IllegalStateException("회원 업로드(kasl.member.upload.enabled)를 활성화하려면 kasl.site.base-url과 "
                        + "kasl.media.base-url이 모두 있어야 하고, 둘 다 등록 도메인을 구할 수 있는 이름이어야 합니다");
            }
            return;
        }
        if (site.equals(media)) {
            throw new IllegalStateException("회원 업로드를 사용하는 사이트는 media 도메인이 본 사이트와 다른 등록 도메인이어야 합니다. 지금은 둘 다 " + site
                    + "입니다. media.<사이트 도메인> 같은 하위 도메인이 아니라 별도 도메인(예: example-media.org)을 kasl.media.base-url에 지정하세요");
        }
    }
}
