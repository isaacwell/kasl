import type { LegalNotices } from '../../api/types.ts';
import { TextLink } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { LEGAL_PROFILE_PATH } from '../site/site-api.ts';

/**
 * 정보통신서비스 제공자가 아니라는 답(질문 6)이 다른 답과 어긋난 사이트에, 화면이 침해사고 신고와 이용자 통지를 왜 법적 의무로 안내하는지
 * 알린다. 영리이기만 하면 답이 맞을 수도 있어 "해당 없음"을 고르는 방법을, 부가통신사업자이면 설정이 틀렸으니 고치는 방법을 적는다
 */
export function ProviderConflictNotice({
  conflict,
}: {
  conflict: LegalNotices['providerAnswersConflict'];
}) {
  const t = useKaslAdminT();
  if (conflict === null) return null;
  return (
    <Notice tone="warning">
      <span data-kasl-provider-conflict={conflict}>
        {t(`kasl.privacyIncidents.intrusion.conflict.${conflict}`)}
      </span>{' '}
      <TextLink to={LEGAL_PROFILE_PATH}>
        {t('kasl.privacyIncidents.intrusion.conflict.link')}
      </TextLink>
    </Notice>
  );
}
