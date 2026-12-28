import type { EditorHost } from '../../editor/host.tsx';
import { AdminDialog } from '../AdminDialog.tsx';
import { AltTextSuggestSlot } from '../extensions.tsx';

/** 관리자 화면이 편집기에 넣는 것: 실패 알림을 받는 대화상자와 AI의 대체 텍스트 제안. 웹 접근성 문제는 고쳐야 저장된다 */
export const ADMIN_EDITOR_HOST: EditorHost = {
  Dialog: AdminDialog,
  AltTextSuggest: AltTextSuggestSlot,
  accessibility: 'required',
};
