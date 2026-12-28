import { useKaslAdminT } from './messages/index.ts';
import type { ReactNode } from 'react';
import { Notice } from './Notice.tsx';
import { HelpParagraph } from '../ui/form.tsx';
import { useLawBasis } from './legal-basis.ts';

export interface PersonalDataNoticeProps {
  /** 이 화면만의 사실을 한두 문장 덧붙인다(예: 상세는 본인 확인 뒤에 열린다, 민감정보 칸을 본 것도 따로 남는다) */
  children?: ReactNode;
}

/**
 * 개인정보가 보이는 관리자 목록·상세 화면의 공통 안내. 개인정보 처리 메뉴의 조회 화면(회원 관리, 정보주체 요구, 폼 접수,
 * 신고 등)과 최고관리자의 계정 관리가 제목 바로 아래에 둔다. 문구는 모든 화면에서 같고, 화면에 따로 알릴 사실이 있으면
 * `children`으로 덧붙인다. 열람 기록 자체는 코어가 응답을 쓰기 직전에 남긴다. 이 부품은 그 사실을 알릴 뿐이다.
 *
 * 사이트가 만든 개인정보 처리 메뉴의 화면도 이것을 쓴다.
 */
export function PersonalDataNotice({ children }: PersonalDataNoticeProps) {
  const t = useKaslAdminT();
  const extra = children !== undefined && children !== null && children !== false;
  return (
    <div className="mb-6" data-kasl-personal-data-notice="">
      <Notice tone="info">
        {t('kasl.personalData.notice')}
        {extra && <> {children}</>}
      </Notice>
    </div>
  );
}

/**
 * 개인정보가 담기는 파일을 받는 창(다운로드 사유를 묻는 대화상자)의 공통 문장: 받은 파일을 안전하게 보관하고 쓴 뒤 삭제한다
 * (개인정보의 안전성 확보조치 기준 제12조 ②). 신고 기록, 기관 요청 기록, 보관 파일처럼 개인정보가 들어가는 다운로드에만 붙인다.
 * 건수만 담는 점검 기록과 제공 대장에는 붙이지 않는다. 사이트가 만든 개인정보 다운로드 화면도 이것을 쓴다.
 */
export function PersonalDataDownloadCare() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <HelpParagraph
      className="mt-2"
      subject={t('kasl.download.personalData.subject')}
      basis={lawBasis(
        'safetyStandard',
        t('kasl.download.personalData.care.basis.article'),
        t('kasl.download.personalData.care.basis.summary'),
      )}
    >
      {t('kasl.download.personalData.care')}
    </HelpParagraph>
  );
}
