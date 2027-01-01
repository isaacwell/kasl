import { type Dictionary, createI18n, defineMessages } from '@isaacwell/kasl/headless';

/*
 * 메뉴와 화면 제목의 문구. 첫 화면에서 받는 코드(라우트 선언, 메뉴)에 들어가므로 나머지 문구(`messages.ts`, `admin/messages.ts`)와 나눈다.
 * 상점은 판매하는 사이트로 빌드할 때만 들어가므로 사이트의 사전(`src/i18n.ts`)에도 합치지 않는다.
 */
export const koShopTitles = defineMessages({
  'site.shop.title': '상점',
  'site.shop.order.title': '주문서 작성',
  'site.shop.library.title': '내 콘텐츠',
});

export const enShopTitles: Dictionary<typeof koShopTitles> = {
  'site.shop.title': 'Shop',
  'site.shop.order.title': 'Order form',
  'site.shop.library.title': 'My content',
};

export const shopTitles = createI18n('ko', koShopTitles, { en: enShopTitles });
