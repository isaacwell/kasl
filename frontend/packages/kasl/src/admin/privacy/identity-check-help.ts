import type { LegalBasisInfo } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';

/** 본인 확인 방법 칸이 놓인 단계: 접수, 결정을 고칠 때, 결정하는 중, 요구한 사람이 거둬들인 뒤 */
export type IdentityCheckStage = 'intake' | 'decided' | 'decide' | 'withdrawn';

/**
 * 본인 확인 방법 칸의 도움말(늘 보이는 것, (?)로 펼치는 것, 법 근거). 단계마다 늘 보이는 문장이 다르고, 근거는
 * 거둬들인 경우를 빼면 모두 「개인정보 보호법 시행령」 제46조 ①이다
 */
export function useIdentityCheckHelp(stage: IdentityCheckStage): {
  help: string;
  moreHelp: string;
  basis?: LegalBasisInfo;
} {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  if (stage === 'withdrawn') {
    return {
      help: t('kasl.privacyRequests.field.identityCheck.withdrawnHelp'),
      moreHelp: t('kasl.privacyRequests.field.identityCheck.withdrawnHelp.more'),
    };
  }
  const basis = lawBasis(
    'pipaDecree',
    t('kasl.privacyRequests.field.identityCheck.help.basis.article'),
    t('kasl.privacyRequests.field.identityCheck.help.basis.summary'),
  );
  switch (stage) {
    case 'intake':
      return {
        help: t('kasl.privacyRequests.field.identityCheck.intakeHelp'),
        moreHelp: t('kasl.privacyRequests.field.identityCheck.intakeHelp.more'),
        basis,
      };
    case 'decided':
      return {
        help: t('kasl.privacyRequests.field.identityCheck.decidedHelp'),
        moreHelp: t('kasl.privacyRequests.field.identityCheck.decidedHelp.more'),
        basis,
      };
    case 'decide':
      return {
        help: t('kasl.privacyRequests.field.identityCheck.help'),
        moreHelp: t('kasl.privacyRequests.field.identityCheck.help.more'),
        basis,
      };
  }
}
