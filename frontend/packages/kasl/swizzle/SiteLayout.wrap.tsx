import { DefaultLayout } from '@isaacwell/kasl/site-ui';

/*
 * 사이트의 공개 배치: KASL의 기본 배치(`DefaultLayout`)를 감싸 자리만 채운다 (`./kasl site customize layout --wrap`).
 * 배치 자체(건너뛰기 링크, 머리글, 메뉴, 언어·테마 전환, 알림 자리, 푸터)는 KASL을 올리면 함께 따라온다.
 *
 * 채울 수 있는 자리(화면 순서): `brandMark`(사이트 이름 앞의 로고. 장식이라 읽히지 않는다), `headerEnd`(머리글 오른쪽, 언어 전환 앞), `afterMain`(본문 뒤, 푸터 앞),
 * `footerLinks`(푸터의 링크 줄, 사이트·모듈의 링크 뒤·사이트맵 링크 앞), `end`(배치의 맨 끝). 쓰지 않는 자리는 지운다.
 * `footerLinks` 자리의 부품은 사이트맵 페이지에 들어가지 않는다: 사이트맵에도 보일 링크는 `defineSite({ footer: { links } })`에 적는다.
 * 자리에 넣는 부품의 문구는 사이트 사전(`src/i18n.ts`)에서 읽는다.
 * 배치를 통째로 바꾸려면 이 파일을 지우고 `./kasl site customize layout --copy`를 쓴다(올릴 때 따라오지 않는다).
 */

/** 머리글 오른쪽, 언어 전환 앞에 둘 것 */
function HeaderEnd() {
  return null;
}

export function SiteLayout() {
  return <DefaultLayout parts={{ headerEnd: HeaderEnd }} />;
}
