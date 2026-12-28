import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useState } from 'react';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { AdminForm, CheckboxField, RadioGroupField, TextField } from '../../admin/AdminForm.tsx';
import { useMe } from '../../admin/auth/AuthProvider.tsx';
import { Button, TextLink } from '../../admin/Button.tsx';
import { useUnsavedInput } from '../../admin/LeaveGuardScope.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { reloadedResultsShown } from '../../admin/manage/actions.ts';
import { REVIEW_ALERTS_URL } from '../../admin/review/review-api.ts';
import { SETTINGS_URL, useSiteApi } from '../../admin/site/site-api.ts';
import { settingHelpProps } from '../../admin/site/setting-help.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { isApiError, isConflict } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { SettingItem } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import {
  COPYRIGHT_AGENT_ADMIN_URL,
  COPYRIGHT_AGENT_URL,
  type CopyrightAgentAdminView,
  type CopyrightFaxStatus,
  useLegalRequestsApi,
} from './legal-api.ts';
import { useReportsAdminT } from './messages/index.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';

/** 이 구역이 다루는 설정 키. 사이트 설정 화면의 일반 카드에서 빠진다 */
export const COPYRIGHT_AGENT_SETTING_KEYS = [
  'kasl.copyright.agent.name',
  'kasl.copyright.agent.department',
  'kasl.copyright.agent.no-department',
  'kasl.copyright.agent.phone',
  'kasl.copyright.agent.fax-status',
  'kasl.copyright.agent.fax',
  'kasl.copyright.agent.fax-none-reason',
  'kasl.copyright.agent.email',
  'kasl.copyright.agent.address',
] as const;

type Field = 'name' | 'department' | 'phone' | 'fax' | 'faxNoneReason' | 'email' | 'address';

interface Draft {
  name: string;
  department: string;
  noDepartment: boolean;
  phone: string;
  faxStatus: CopyrightFaxStatus;
  fax: string;
  faxNoneReason: string;
  email: string;
  address: string;
}

/** 칸 이름 → 설정 키(이름과 도움말은 서버의 설정 목록 문구를 쓴다) */
const KEY_OF: Readonly<Record<Field | 'faxStatus' | 'noDepartment', string>> = {
  name: 'kasl.copyright.agent.name',
  department: 'kasl.copyright.agent.department',
  noDepartment: 'kasl.copyright.agent.no-department',
  phone: 'kasl.copyright.agent.phone',
  faxStatus: 'kasl.copyright.agent.fax-status',
  fax: 'kasl.copyright.agent.fax',
  faxNoneReason: 'kasl.copyright.agent.fax-none-reason',
  email: 'kasl.copyright.agent.email',
  address: 'kasl.copyright.agent.address',
};

const ORDER: readonly (Field | 'faxStatus')[] = [
  'name',
  'department',
  'phone',
  'faxStatus',
  'fax',
  'faxNoneReason',
  'email',
  'address',
];

function toDraft(view: CopyrightAgentAdminView): Draft {
  return {
    name: view.name,
    department: view.department,
    noDepartment: view.noDepartment,
    phone: view.phone,
    faxStatus: view.faxStatus,
    fax: view.fax,
    faxNoneReason: view.faxNoneReason,
    email: view.email,
    address: view.address,
  };
}

/**
 * 비어 있는 칸의 수. 법이 공지하라는 여섯 가지(성명, 소속 부서, 전화, 팩스, 이메일, 주소)를 센다(저작권법 시행령 제44조).
 * 팩스는 있는지를 고르기 전에도, 고른 뒤 번호나 없는 이유가 비었을 때도 한 칸이다: 아직 보이지 않는 칸까지 세면 화면의 칸 수와
 * 다르다. 다 찼는지(0칸)는 서버의 판정(`complete`)과 같은 규칙이다. 부서 없음을 골랐으면 서버가 소속 부서를 "대표"로 채우므로 찬 것으로 센다
 */
export function remainingFields(draft: Draft): number {
  const filled = (value: string) => value.trim() !== '';
  const checks = [
    filled(draft.name),
    draft.noDepartment || filled(draft.department),
    filled(draft.phone),
    draft.faxStatus === 'NUMBER'
      ? filled(draft.fax)
      : draft.faxStatus === 'NONE' && filled(draft.faxNoneReason),
    filled(draft.email),
    filled(draft.address),
  ];
  return checks.filter((ok) => !ok).length;
}

/**
 * 저작권 수령인 (사이트 설정 "저작권" 탭의 맨 위, 저작권법 제103조 제4항·시행령 제44조).
 *
 * 일곱 칸을 한 번에 저장한다(`PUT /api/admin/copyright-agent`, 바뀐 키마다 감사 기록). 팩스는 "팩스 번호 있음 / 팩스 없음"을 고르고,
 * 없으면 그 이유가 필수다(빈칸에 뜻을 싣지 않는다). 소속 부서가 없으면 "부서 없음(대표가 직접 받음)"을 고르고, 서버가
 * 소속 부서를 "대표"로 채운다(고른 것은 설정 변경 기록에 남는다). 위쪽에 남은 칸 수와 공개 페이지 링크를 둔다.
 * 최고관리자만 본다.
 */
export function CopyrightAgentSection() {
  const me = useMe();
  if (!me.superAdmin) return null;
  return <CopyrightAgentForm />;
}

function CopyrightAgentForm() {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const api = useLegalRequestsApi();
  const siteApi = useSiteApi();
  const headingId = useId();
  const agent = useQuery({
    queryKey: apiKey(COPYRIGHT_AGENT_ADMIN_URL),
    queryFn: ({ signal }) => api.copyrightAgent({ signal }),
  });
  // 칸 이름과 도움말은 설정 목록의 서버 문구다(같은 화면이 이미 불러 둔 것)
  const settings = useQuery({
    queryKey: apiKey(SETTINGS_URL),
    queryFn: ({ signal }) => siteApi.settings(signal),
  });
  if (agent.data === undefined || settings.data === undefined) return null;
  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-copyright-agent=""
    >
      <h2 id={headingId} className="text-lg font-bold">
        {t('kasl.copyrightAgent.title')}
      </h2>
      <HelpParagraph
        className="text-text-muted"
        subject={t('kasl.copyrightAgent.title')}
        moreHelp={t('kasl.copyrightAgent.description.more')}
        basis={lawBasis(
          'copyrightAct',
          t('kasl.copyrightAgent.description.basis.article'),
          t('kasl.copyrightAgent.description.basis.summary'),
        )}
      >
        {t('kasl.copyrightAgent.description')}
      </HelpParagraph>
      <AgentForm view={agent.data} items={settings.data} onConflict={() => agent.refetch()} />
    </section>
  );
}

interface AgentFormProps {
  view: CopyrightAgentAdminView;
  items: readonly SettingItem[];
  onConflict: () => Promise<unknown>;
}

function AgentForm({ view, items, onConflict }: AgentFormProps) {
  const t = useReportsAdminT();
  const api = useLegalRequestsApi();
  const queryClient = useQueryClient();
  const status = useActionStatus();
  const [draft, setDraft] = useState(() => toDraft(view));
  useUnsavedInput(!sameValues(draft, toDraft(view)));
  const [errors, setErrors] = useState<Partial<Record<Field | 'faxStatus', string>>>({});
  const [busy, setBusy] = useState(false);
  // 칸 요소 목록: 렌더 중에 만드는 ref 콜백이 쓰므로 ref가 아니라 바뀌지 않는 Map을 상태로 둔다
  const [fieldElements] = useState(() => new Map<string, HTMLElement>());
  const [seen, setSeen] = useState(view.version);
  if (seen !== view.version) {
    setSeen(view.version);
    setDraft(toDraft(view));
    setErrors({});
  }

  const itemOf = (field: Field | 'faxStatus' | 'noDepartment') =>
    items.find((item) => item.key === KEY_OF[field]);
  const label = (field: Field | 'faxStatus' | 'noDepartment') =>
    itemOf(field)?.label ?? KEY_OF[field];
  const help = (field: Field | 'faxStatus' | 'noDepartment') => {
    const item = itemOf(field);
    return item === undefined ? {} : settingHelpProps(item);
  };
  const refFor = (field: string) => (element: HTMLElement | null) => {
    if (element === null) fieldElements.delete(field);
    else fieldElements.set(field, element);
  };
  const remaining = remainingFields(draft);

  const showErrors = (next: Partial<Record<Field | 'faxStatus', string>>) => {
    setErrors(next);
    const first = ORDER.find((field) => next[field] !== undefined);
    if (first === undefined) return;
    announce(next[first] ?? '', 'assertive');
    const target = fieldElements.get(first);
    if (target !== undefined) focusByCode(target);
  };

  const change = <K extends keyof Draft>(field: K, value: Draft[K]) => {
    setDraft((current) => ({ ...current, [field]: value }));
    setErrors((current) => ({ ...current, [field]: undefined }));
    status.markDirty();
  };

  const rejected = async (error: unknown) => {
    if (isApiError(error, 'validation')) {
      const next: Partial<Record<Field | 'faxStatus', string>> = {};
      for (const each of error.fieldErrors) {
        const field = ORDER.find((candidate) => candidate === each.field);
        if (field !== undefined) next[field] ??= each.message;
      }
      if (Object.keys(next).length > 0) {
        showErrors(next);
        status.failAtField();
        return;
      }
    }
    const reloaded = isConflict(error);
    if (reloaded) {
      await onConflict().catch(() => undefined);
      await reloadedResultsShown();
    }
    status.fail(error, { reloaded });
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Partial<Record<Field | 'faxStatus', string>> = {};
    if (draft.faxStatus === 'NUMBER' && draft.fax.trim() === '') {
      found.fax = t('kasl.copyrightAgent.error.fax');
    }
    if (draft.faxStatus === 'NONE' && draft.faxNoneReason.trim() === '') {
      found.faxNoneReason = t('kasl.copyrightAgent.error.faxNoneReason');
    }
    if (Object.keys(found).length > 0) {
      showErrors(found);
      return;
    }
    setBusy(true);
    status.start();
    api
      .updateCopyrightAgent({ ...draft, version: view.version })
      .then((saved) => {
        queryClient.setQueryData(apiKey(COPYRIGHT_AGENT_ADMIN_URL), saved);
        void queryClient.invalidateQueries({ queryKey: apiKey(SETTINGS_URL) });
        void queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] });
        // 기관 요청 화면의 "수령인을 아직 공지하지 않았습니다"가 옛 값으로 남지 않게 한다
        void queryClient.invalidateQueries({ queryKey: apiKey(COPYRIGHT_AGENT_URL) });
        // 칸이 남으면 공개 페이지는 아직 연락처를 보이지 않는다: 저장했다고 보이는 것으로 오해하지 않게 한다
        status.succeed((time) =>
          t(saved.complete ? 'kasl.copyrightAgent.saved' : 'kasl.copyrightAgent.savedIncomplete', {
            time,
          }),
        );
      }, rejected)
      .finally(() => {
        setBusy(false);
      });
  };

  // 수령인은 화면을 쓰는 관리자 자신이 아닐 수 있어 브라우저 자동 완성을 끈다
  const text = (field: Field, type?: 'tel' | 'email') => (
    <TextField
      key={field}
      label={label(field)}
      {...help(field)}
      required
      autoComplete="off"
      {...(type === undefined ? {} : { type })}
      maxLength={200}
      value={draft[field]}
      error={errors[field]}
      inputRef={refFor(field)}
      onChange={(value) => {
        change(field, value);
      }}
    />
  );

  return (
    <>
      <p className="flex flex-wrap items-center gap-2" data-kasl-copyright-agent-state="">
        {remaining === 0 ? (
          <StatusBadge tone="success">{t('kasl.copyrightAgent.complete')}</StatusBadge>
        ) : (
          <StatusBadge tone="warning">
            {t('kasl.copyrightAgent.remaining', { count: remaining })}
          </StatusBadge>
        )}
        <TextLink href={view.publicPath} newWindow>
          {t('kasl.copyrightAgent.public')}
        </TextLink>
      </p>
      <AdminForm onSubmit={save} className="gap-4">
        {text('name')}
        <CheckboxField
          label={label('noDepartment')}
          {...help('noDepartment')}
          value={draft.noDepartment}
          onChange={(value) => {
            change('noDepartment', value);
          }}
        />
        {draft.noDepartment ? (
          // 부서 없음: 칸 대신 무엇으로 채우는지 글로 보인다(서버가 채운다)
          <p data-kasl-copyright-no-department="">
            <span className="font-medium">{label('department')}</span>:{' '}
            {t('kasl.copyrightAgent.noDepartment.filled')}
          </p>
        ) : (
          text('department')
        )}
        {text('phone', 'tel')}
        <RadioGroupField
          label={label('faxStatus')}
          {...help('faxStatus')}
          required
          name="kasl-copyright-fax-status"
          value={draft.faxStatus === 'UNSET' ? '' : draft.faxStatus}
          error={errors.faxStatus}
          inputRef={refFor('faxStatus')}
          onChange={(value) => {
            change('faxStatus', value === 'NONE' ? 'NONE' : 'NUMBER');
          }}
          options={(['NUMBER', 'NONE'] as const).map((value) => ({
            value,
            label: itemOf('faxStatus')?.optionLabels[value] ?? value,
          }))}
        />
        {draft.faxStatus === 'NUMBER' && text('fax', 'tel')}
        {draft.faxStatus === 'NONE' && text('faxNoneReason')}
        {text('email', 'email')}
        {text('address')}
        <div className="flex flex-wrap gap-2">
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.copyrightAgent.save')}
          </Button>
        </div>
        <ActionStatus state={status.state} />
      </AdminForm>
    </>
  );
}
