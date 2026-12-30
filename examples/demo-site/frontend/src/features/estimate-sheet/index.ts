import { defineFeature } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';
import { ESTIMATE_SHEET_PATH } from './api.ts';
import { EstimateSheetPage } from './EstimateSheetPage.tsx';

export { ESTIMATE_SHEET_PATH };

/** 사이트 선언(`src/site.ts`의 `features`)에 넣는 기능의 공개 쪽. DB에 저장하는 것이 없어 관리자 화면이 없다 */
export default defineFeature({
  id: 'estimate-sheet',
  routes: [
    {
      path: ESTIMATE_SHEET_PATH,
      page: EstimateSheetPage,
      render: 'prerender',
      title: i18n.text('site.estimate-sheet.title'),
      description: i18n.text('site.estimate-sheet.description'),
    },
  ],
});
