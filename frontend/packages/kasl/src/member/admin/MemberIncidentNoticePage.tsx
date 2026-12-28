import { useMemberAdminT } from './messages/index.ts';
import { useRef, useState } from 'react';
import { CheckboxField, RadioGroupField, TextField } from '../../admin/AdminForm.tsx';
import { DataSubjectPicker } from '../../admin/privacy/DataSubjectPicker.tsx';
import { DATA_SUBJECT_PICK_MAX } from '../../admin/privacy/data-subjects-api.ts';
import { ChannelNoticeForm } from '../../admin/privacy/ChannelNoticeForm.tsx';
import { useFieldErrors } from '../../admin/privacy/field-errors.ts';
import { kstDayStart } from '../../admin/review/review-api.ts';
import type { FieldError } from '../../api/errors.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import type { MemberStatus } from '../types.ts';
import {
  MEMBER_NOTICE_SCOPES,
  MEMBER_STATUSES,
  type MemberNoticeScope,
  type MemberNoticeTarget,
  periodAmount,
  useMemberAdminApi,
} from './api.ts';
import { FieldError as ErrorText } from '../../ui/form.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { HelpParagraph } from '../../ui/form.tsx';

type Translate = ReturnType<typeof useMemberAdminT>;

const MEMBER_REF = /^member:([0-9]{1,18})$/;
/** 고를 수 있는 종류: 회원 메일 통지는 회원만 받는다 */
const MEMBER_ONLY = ['member'] as const;

/** 기간(`P30D`)을 "30일"로 읽는다. 모르는 모양이면 받은 글자를 그대로 보인다 */
function periodText(value: string, t: Translate): string {
  const period = periodAmount(value);
  if (period === null) return value;
  return t(period.unit === 'hours' ? 'kasl.breach.period.hours' : 'kasl.breach.period.days', {
    count: period.amount,
  });
}

interface TargetErrors {
  scope?: string;
  target?: string;
  memberIds?: string;
}

/**
 * 사고의 회원 메일 통지 (`/privacy-incidents/:id/member-notices`, 최고관리자 전용 + 재인증).
 * 코어 유출 사고 상세의 "회원에게 메일" 링크가 오는 화면이다. 모든 회원, 조건(상태·가입 신청 날짜), 찾아서 고른 회원(정보주체 찾기 부품)으로 대상을 고르고
 * 미리 본 뒤 보낸다. 미리 보기는 보낼 회원 수와 이메일을 확인하지 않아 메일이 닿지 않을 수 있는 수를 보이고,
 * 닿지 않을 수 있는 사람이 있으면 홈페이지에 30일 이상 함께 게시하라고 안내한다(시행령 제39조 ③, 서버가 준 `postingMinimum`).
 * 통지문의 미리보기, 테스트 발송, 확인 대화상자, 보낸 뒤 사고로 돌아가는 흐름은 코어의 공용 틀(`ChannelNoticeForm`)이 맡는다
 */
export function MemberIncidentNoticePage() {
  const t = useMemberAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useMemberAdminApi();
  const [scope, setScope] = useState<MemberNoticeScope | ''>('');
  const [statuses, setStatuses] = useState<readonly MemberStatus[]>([]);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [memberRefs, setMemberRefs] = useState<readonly string[]>([]);
  const [errors, setErrors] = useFieldErrors<TargetErrors>({
    scope,
    target: [scope, statuses.join(), from, to, memberRefs.join()].join(' '),
    memberIds: `${scope} ${memberRefs.join()}`,
  });
  const scopeRef = useRef<HTMLInputElement>(null);
  const targetRef = useRef<HTMLFieldSetElement>(null);
  const idsRef = useRef<HTMLButtonElement>(null);
  const people = (count: number) => t('kasl.breach.people', { count: formatNumber(count, locale) });

  const show = (found: TargetErrors, focus: boolean) => {
    // 고른 방식에 그 칸이 없으면(예: 전체인데 회원 번호 오류) 대상 묶음의 오류로 보인다
    if (found.memberIds !== undefined && scope !== 'MEMBERS') {
      found.target ??= found.memberIds;
      delete found.memberIds;
    }
    setErrors(found);
    if (!focus) return;
    const element =
      found.scope !== undefined
        ? scopeRef.current
        : found.memberIds !== undefined
          ? idsRef.current
          : found.target !== undefined
            ? (targetRef.current ?? scopeRef.current)
            : null;
    if (element !== null) focusByCode(element);
  };

  const readTarget = (focus: boolean): MemberNoticeTarget | null => {
    if (scope === '') {
      show({ scope: t('kasl.breach.error.scope') }, focus);
      return null;
    }
    if (scope === 'FILTER') {
      if (statuses.length === 0 && from === '' && to === '') {
        show({ target: t('kasl.breach.error.filter') }, focus);
        return null;
      }
      if (from !== '' && to !== '' && from > to) {
        show({ target: t('kasl.breach.error.range') }, focus);
        return null;
      }
      setErrors({});
      return {
        scope,
        ...(statuses.length === 0 ? {} : { statuses: [...statuses] }),
        ...(from === '' ? {} : { signedUpFrom: kstDayStart(from) }),
        ...(to === '' ? {} : { signedUpTo: kstDayStart(to, 1) }),
      };
    }
    if (scope === 'MEMBERS') {
      // 찾기 부품이 고른 참조(`member:42`)에서 번호를 꺼낸다. API는 그대로 회원 번호 목록을 받는다
      const ids = memberRefs
        .map((ref) => MEMBER_REF.exec(ref)?.[1])
        .filter((id) => id !== undefined)
        .map(Number);
      if (ids.length === 0) {
        show({ memberIds: t('kasl.breach.error.memberIds') }, focus);
        return null;
      }
      setErrors({});
      return { scope, memberIds: ids };
    }
    setErrors({});
    return { scope };
  };

  /** 서버의 대상 오류: `target.scope`, `target.memberIds`, `target` */
  const showTargetErrors = (fieldErrors: readonly FieldError[], focus: boolean) => {
    const found: TargetErrors = {};
    for (const error of fieldErrors) {
      if (error.field === 'target.scope') found.scope ??= error.message;
      else if (error.field === 'target.memberIds') found.memberIds ??= error.message;
      else if (error.field.startsWith('target')) found.target ??= error.message;
    }
    if (Object.keys(found).length === 0) return false;
    show(found, focus);
    return true;
  };

  const targetFields = (
    <>
      <RadioGroupField
        label={t('kasl.breach.field.target')}
        name="memberNoticeScope"
        required
        value={scope}
        error={errors.scope}
        inputRef={scopeRef}
        onChange={(value) => {
          setScope(value as MemberNoticeScope);
        }}
        options={MEMBER_NOTICE_SCOPES.map((value) => ({
          value,
          label: t(`kasl.breach.scope.${value}`),
          help: t(`kasl.breach.scope.${value}.help`),
        }))}
      />
      {scope === 'FILTER' && (
        <fieldset
          ref={targetRef}
          tabIndex={-1}
          aria-describedby={errors.target === undefined ? undefined : 'kasl-breach-target-error'}
          className="border-line rounded-card flex flex-col gap-3 border p-4"
        >
          <legend className="px-1 font-bold">{t('kasl.breach.filter.legend')}</legend>
          <p>{t('kasl.breach.filter.help')}</p>
          <div className="flex flex-wrap gap-x-6 gap-y-2">
            {MEMBER_STATUSES.map((value) => (
              <CheckboxField
                key={value}
                label={t(`kasl.members.status.${value}`)}
                value={statuses.includes(value)}
                onChange={(checked) => {
                  setStatuses((current) =>
                    checked ? [...current, value] : current.filter((status) => status !== value),
                  );
                }}
              />
            ))}
          </div>
          <div className="flex flex-wrap gap-4">
            <TextField
              label={t('kasl.breach.filter.from')}
              type="date"
              autoComplete="off"
              value={from}
              onChange={setFrom}
            />
            <TextField
              label={t('kasl.breach.filter.to')}
              type="date"
              autoComplete="off"
              value={to}
              onChange={setTo}
            />
          </div>
        </fieldset>
      )}
      {scope === 'MEMBERS' && (
        <DataSubjectPicker
          context="breach"
          label={t('kasl.breach.memberIds')}
          help={t('kasl.breach.memberIds.help', {
            max: formatNumber(DATA_SUBJECT_PICK_MAX, locale),
          })}
          required
          types={MEMBER_ONLY}
          value={memberRefs}
          error={errors.memberIds}
          inputRef={idsRef}
          onChange={setMemberRefs}
        />
      )}
      {errors.target !== undefined && (
        <ErrorText id="kasl-breach-target-error" role="alert">
          {errors.target}
        </ErrorText>
      )}
    </>
  );

  return (
    <ChannelNoticeForm
      group="MEMBERS"
      heading={t('kasl.breach.title')}
      description={t('kasl.breach.description')}
      targetFields={targetFields}
      targetKey={JSON.stringify([scope, statuses, from, to, memberRefs])}
      readTarget={readTarget}
      showTargetErrors={showTargetErrors}
      preview={api.previewMemberNotice}
      send={api.sendMemberNotice}
      mailCount={(preview) => preview.recipientCount}
      renderPreview={(preview) => (
        <>
          <strong>
            {t('kasl.breach.preview.recipients', { people: people(preview.recipientCount) })}
          </strong>
          <div data-kasl-breach-posting="">
            <HelpParagraph
              subject={t('kasl.privacyIncidents.preview.title')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.breach.preview.posting.basis.article'),
                t('kasl.breach.preview.posting.basis.summary'),
              )}
            >
              {t('kasl.breach.preview.posting', { period: periodText(preview.postingMinimum, t) })}
            </HelpParagraph>
          </div>
        </>
      )}
      noRecipients={t('kasl.breach.error.noRecipients')}
      confirmBody={(kind, mails) => t('kasl.breach.confirm.body', { kind, people: mails })}
    />
  );
}
