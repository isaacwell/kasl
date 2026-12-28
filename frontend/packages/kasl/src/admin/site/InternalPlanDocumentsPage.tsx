import { useQuery } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { apiKey } from '../../api/query.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { TextLink } from '../Button.tsx';
import { Notice } from '../Notice.tsx';
import { PageHeader, WhenSettled } from '../parts.tsx';
import { PolicyCreateHelp, PolicyKindSection } from './PolicyDocumentsPage.tsx';
import { type MissingSetting, missingSettingPath } from './PolicyMissingList.tsx';
import { INTERNAL_PLAN_PATH, policyListUrl, policyMissingUrl, useSiteApi } from './site-api.ts';
import { DEFAULT_PAGE_SIZE } from '../paging.ts';

const KINDS = ['INTERNAL_PLAN'] as const;

/**
 * 내부 관리계획의 버전 목록과 새 버전 만들기, 생략 기록 (`/internal-plan-documents`, 최고관리자). 처리방침 화면의 종류 하나짜리다: 초안 작성
 * 도우미·편집·시행·비교 화면과 권한도 처리방침과 같고 주소만 이 메뉴 아래에 있다. 시행 중인 버전은 모든 관리자가 읽기 화면
 * (`InternalPlanPage`)에서 읽는다. 최고관리자의 메뉴에는 그 화면이 따로 없어, 시행 중인 버전이 있으면 여기에 링크를 둔다.
 */
export function InternalPlanDocumentsPage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  // 초안에 들어갈 사이트의 값(처리자 이름, 보호책임자). 비었으면 도우미가 초안을 만들지 못하므로 질문에 답하기 전에 먼저 채우라고 안내한다
  const missing = useQuery({
    queryKey: apiKey(policyMissingUrl('INTERNAL_PLAN')),
    queryFn: ({ signal }) => api.policyMissing('INTERNAL_PLAN', signal),
    retry: false,
  });
  const settings = missing.data?.settings ?? [];
  const settingName = (item: MissingSetting) => t(`kasl.policy.questions.missing.setting.${item}`);
  // 버전 목록 첫 쪽과 같은 질의다. 시행 중인 버전보다 새것은 초안과 시행 예정뿐이라 첫 쪽에 늘 들어 있다
  const versions = useQuery({
    queryKey: apiKey(policyListUrl('INTERNAL_PLAN', 1, DEFAULT_PAGE_SIZE)),
    queryFn: ({ signal }) => api.policies('INTERNAL_PLAN', 1, DEFAULT_PAGE_SIZE, signal),
  });
  const inEffect = versions.data?.items.some((item) => item.status === 'CURRENT') ?? false;
  const settled = useFirstLoadsSettled(true);
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.internalPlanDocuments.title')}
        description={t('kasl.internalPlanDocuments.description')}
      />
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
            <span data-kasl-plan-settings-first="">
              {t('kasl.policy.contactsFirst', { items: settings.map(settingName).join(', ') })}
            </span>
          </Notice>
        )}
        {inEffect && (
          <p>
            <TextLink to={INTERNAL_PLAN_PATH}>
              {t('kasl.internalPlanDocuments.readCurrent')}
            </TextLink>
          </p>
        )}
        <PolicyCreateHelp kinds={KINDS} />
      </div>
      <PolicyKindSection kind="INTERNAL_PLAN" heading={t('kasl.policy.versions')} />
    </WhenSettled>
  );
}
