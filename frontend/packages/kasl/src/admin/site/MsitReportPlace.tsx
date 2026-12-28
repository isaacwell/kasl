import { TextLink } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { OFFICIAL_SITES } from '../official-sites.ts';

/**
 * 과학기술정보통신부장관에게 신고하는 방법과 전자민원센터의 링크(새 창). 문장 안에 이어 쓰도록 감싸는 태그가 없다.
 * `ciso`는 정보보호 최고책임자 지정 신고(정보통신망법 제45조의3 ①), `telecom`은 부가통신사업 신고(전기통신사업법 제22조 ①)다
 */
export function MsitReportPlace({ duty }: { duty: 'ciso' | 'telecom' }) {
  const t = useKaslAdminT();
  return (
    <>
      {t(`kasl.legal.place.${duty}`)}{' '}
      <TextLink href={OFFICIAL_SITES.msitCivilService} newWindow data-kasl-msit-report={duty}>
        {t('kasl.legal.place.link')}
      </TextLink>
    </>
  );
}
