import { createI18n } from '../../../i18n/dictionary.ts';
import { useT } from '../../../i18n/react.tsx';
import { enDiff } from './en.ts';
import { koDiff } from './ko.ts';

/** 비교표의 사전. 공개 사전(`kaslI18n`)에 넣지 않는다: 비교 화면을 열 때만 받는다 */
export const diffI18n = createI18n('ko', koDiff, { en: enDiff });

export function useDiffT(): ReturnType<typeof useT<typeof koDiff>> {
  return useT(diffI18n);
}
