import { useQuery } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { apiKey } from '../../api/query.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { TextLink } from '../Button.tsx';
import { Notice } from '../Notice.tsx';
import { PageHeader, WhenSettled } from '../parts.tsx';
import { PolicyCreateHelp, PolicyKindSection } from './PolicyDocumentsPage.tsx';
import { type MissingSetting, missingSettingPath } from './PolicyMissingList.tsx';
import { POLICY_KINDS_URL, policyMissingUrl, useSiteApi } from './site-api.ts';
import { termsText } from './terms-texts.ts';

const KINDS = ['TERMS'] as const;

/**
 * 이용약관의 버전 목록과 새 버전 만들기 (`/terms-documents`, 최고관리자). 처리방침 화면의 종류 하나짜리다: 초안 작성 도우미·편집·시행·비교 화면과 권한도
 * 처리방침과 같고 주소만 이 메뉴 아래에 있다. 회원이 가입하거나 방문자의 게시물을 신고받는 사이트에서만 만들 수 있으므로 회원이나 신고 모듈의 관리자
 * 화면을 등록한 앱에만 넣는다. 설명은 약관이 적용되는 사람(회원, 비회원 댓글을 쓰는 방문자)에 맞춘다.
 */
export function TermsDocumentsPage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const kinds = useQuery({
    queryKey: apiKey(POLICY_KINDS_URL),
    queryFn: ({ signal }) => api.policyKinds(signal),
  });
  // 받지 못했으면 누구에게 적용되는지 모르므로 설명을 두지 않는다(목록의 실패는 목록이 알린다)
  const audience = kinds.data?.termsAudience ?? null;
  // 초안에 들어갈 사이트의 값(처리자 이름, 사이트 이름). 비었으면 도우미가 초안을 만들지 못하므로 질문에 답하기 전에 먼저 채우라고 안내한다
  const missing = useQuery({
    queryKey: apiKey(policyMissingUrl('TERMS')),
    queryFn: ({ signal }) => api.policyMissing('TERMS', signal),
    retry: false,
  });
  const settings = missing.data?.settings ?? [];
  const settingName = (item: MissingSetting) => t(`kasl.policy.questions.missing.setting.${item}`);
  const settled = useFirstLoadsSettled(true);
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.terms.title')}
        description={audience === null ? undefined : t(termsText(audience).description)}
      />
      {kinds.data?.guestCommentsBlocked === true && (
        <div className="mb-6 max-w-3xl" data-kasl-guest-comments-blocked="">
          <Notice tone="warning">
            {t(
              audience === 'GUESTS'
                ? 'kasl.terms.guestCommentsBlocked.guestsOnly'
                : 'kasl.terms.guestCommentsBlocked',
            )}
          </Notice>
        </div>
      )}
      <div className="mb-6 flex max-w-3xl flex-col gap-2">
        {settings.length > 0 && (
          <Notice
            tone="warning"
            actions={settings.map((item) => (
              <TextLink key={item} to={missingSettingPath(item)}>
                {t('kasl.policy.questions.missing.settingOf', { label: settingName(item) })}
              </TextLink>
            ))}
          >
            <span data-kasl-terms-settings-first="">
              {t('kasl.terms.contactsFirst', { items: settings.map(settingName).join(', ') })}
            </span>
          </Notice>
        )}
        <PolicyCreateHelp kinds={KINDS} />
      </div>
      <PolicyKindSection kind="TERMS" heading={t('kasl.terms.versions')} termsAudience={audience} />
    </WhenSettled>
  );
}
