import { useT } from '@isaacwell/kasl/headless';
import { useLocalePath } from '@isaacwell/kasl/site';
import { DefaultLayout, linkClass } from '@isaacwell/kasl/site-ui';
import { Link } from 'react-router';
import { i18n } from '../i18n.ts';

/*
 * 데모 사이트의 공개 배치: KASL의 기본 배치(`DefaultLayout`)를 감싸 자리만 채운다 (`./kasl site customize layout --wrap`의 견본).
 * 배치 자체(건너뛰기 링크, 머리글, 메뉴, 언어·테마 전환, 알림 자리, 푸터)와 선택 모듈이 더하는 부품(회원 링크, 세션 만료 예고,
 * 방문자 AI)은 KASL을 올리면 함께 따라온다. 여기서는 푸터의 링크 줄에 문의하기를 더한다(사이트·모듈의 링크 뒤, 사이트맵 링크 앞).
 * 자리의 부품은 사이트맵 페이지에 들어가지 않는다: 문의하기는 주 메뉴에 있어 사이트맵에는 메뉴로 나온다.
 */

/** 푸터의 링크 줄: 온라인 문의 */
function FooterLinks() {
  const t = useT(i18n);
  const to = useLocalePath();
  return (
    <Link to={to('/contact')} className={linkClass}>
      {t('site.footer.contact')}
    </Link>
  );
}

export function SiteLayout() {
  return <DefaultLayout parts={{ footerLinks: FooterLinks }} />;
}
