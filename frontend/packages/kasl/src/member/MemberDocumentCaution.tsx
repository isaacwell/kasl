import { Notice } from '../ui/Alert.tsx';
import { useMemberT } from './messages/index.ts';

/**
 * 회원이 첨부한 문서를 내려받는 자리의 주의 안내. 첨부 목록 앞에 둔다. 업로드할 때의 검사는 HWP·HWPX의 스크립트와 문서 안의 링크를 확인하지
 * 않는다.
 */
export function MemberDocumentCaution() {
  const t = useMemberT();
  return <Notice tone="warning">{t('kasl.member.document.caution')}</Notice>;
}
