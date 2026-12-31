import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { ConfirmDialog } from '../../admin/AdminDialog.tsx';
import {
  AdminForm,
  NumberField,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../../admin/AdminForm.tsx';
import { Button } from '../../admin/Button.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { useManageAction } from '../../admin/manage/actions.ts';
import { Notice } from '../../admin/Notice.tsx';
import { LoadingState, PageHeader } from '../../admin/parts.tsx';
import { LEGAL_NOTICES_URL, useSiteApi } from '../../admin/site/site-api.ts';
import { TargetPicker } from '../../admin/TargetPicker.tsx';
import { useTypeNames } from '../../admin/type-names.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { isoDate } from '../../i18n/format.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import {
  ADMIN_REPORT_REASONS,
  AGENCY_CHANNELS,
  type AdminReportReason,
  type AgencyChannel,
  ILLEGAL_FILMING_KINDS,
  type IllegalFilmingKind,
  PERSONAL_CHANNELS,
  REPORTS_PATH,
  REPORTS_URL,
  REPORT_REGISTRATION_URL,
  type ReportOperatorRequest,
  reportPath,
  useReportsAdminApi,
} from './api.ts';
import {
  InvestigatorFields,
  type InvestigatorValue,
  KindsField,
  investigatorErrors,
  investigatorRequest,
} from './handle-fields.tsx';
import { useReportsAdminT } from './messages/index.ts';

/** 등록하는 것의 구분: 기관·단체 요청, 개인 요청, 운영자의 직접 조치 */
const REGISTER_KINDS = ['AGENCY', 'PERSONAL', 'OPERATOR'] as const;
type RegisterKind = (typeof REGISTER_KINDS)[number];
type OperatorAction = ReportOperatorRequest['action'];

/** 초점은 화면의 순서대로 처음 틀린 입력란으로 간다 */
const FIELDS = [
  'targetType',
  'targetId',
  'agencyName',
  'channel',
  'reason',
  'illegalKinds',
  'action',
  'days',
  'investigatorReportedOn',
  'investigatorAgency',
  'note',
] as const;
type Field = (typeof FIELDS)[number];
type Errors = Partial<Record<Field, string>>;

/**
 * 관리자가 대신 등록하는 삭제 요청과 운영자의 직접 조치 (`/reports/agency`, 메뉴 `reports`의 `UPDATE`).
 * 기관·단체 요청(시행령 제30조의5 ①): 성폭력피해상담소, 한국여성인권진흥원 등에서 이메일·공문으로 온 불법촬영물등 삭제 요청. 바로 가려진다.
 * 개인 요청: 신고 버튼을 누를 수 없는 사람이 1:1 문의·이메일·전화로 알려 온 요청. 불법촬영물등이면 바로 가려지고, 다른 사유는 접수한
 * 신고로 남아 신고 상세에서 처리한다(판단하기 전에 가리지 않는다). 요청한 사람의 이름·연락처는 받지 않는다.
 * 직접 조치: 신고나 요청 없이 운영자가 판단해 임시조치하거나 삭제한다(불법촬영물등은 숨김 처리나 삭제).
 */
export function ReportAgencyPage() {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const api = useReportsAdminApi();
  const siteApi = useSiteApi();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const types = useQuery({
    queryKey: apiKey(`${REPORTS_URL}/target-types`),
    queryFn: ({ signal }) => api.reportTargetTypes({ signal }),
  });
  const registration = useQuery({
    queryKey: apiKey(REPORT_REGISTRATION_URL),
    queryFn: ({ signal }) => api.reportRegistration({ signal }),
  });
  const notices = useQuery({
    queryKey: apiKey(LEGAL_NOTICES_URL),
    queryFn: ({ signal }) => siteApi.legalNotices(signal),
    retry: false,
  });
  const { typeName, settled: named } = useTypeNames();
  const [today] = useState(() => isoDate(Date.now()));
  const [kind, setKind] = useState<RegisterKind>('AGENCY');
  const personal = kind === 'PERSONAL';
  const operator = kind === 'OPERATOR';
  const channels: readonly AgencyChannel[] = personal ? PERSONAL_CHANNELS : AGENCY_CHANNELS;
  const [targetType, setTargetType] = useState('');
  const [targetId, setTargetId] = useState('');
  const [agencyName, setAgencyName] = useState('');
  const [channel, setChannel] = useState<AgencyChannel | ''>('');
  const [reason, setReason] = useState<AdminReportReason | ''>('ILLEGAL_FILMING');
  const [kinds, setKinds] = useState<ReadonlySet<IllegalFilmingKind>>(new Set());
  const [detail, setDetail] = useState('');
  const [action, setAction] = useState<OperatorAction | ''>('');
  const [days, setDays] = useState('');
  const [note, setNote] = useState('');
  const [investigator, setInvestigator] = useState<InvestigatorValue>({
    on: today,
    agency: '',
    receipt: '',
  });
  /** 등록하기 전에 한 번 더 확인하는 것: 삭제, 서비스 단위 전체의 숨김 처리 */
  const [confirming, setConfirming] = useState<'remove' | 'block' | null>(null);
  const [errors, setErrors] = useState<Errors>({});
  const targetTypeRef = useRef<HTMLElement>(null);
  const targetIdRef = useRef<HTMLButtonElement>(null);
  const agencyNameRef = useRef<HTMLInputElement>(null);
  const channelRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLInputElement>(null);
  const kindsRef = useRef<HTMLInputElement>(null);
  const actionRef = useRef<HTMLInputElement>(null);
  const daysRef = useRef<HTMLInputElement>(null);
  const investigatorOnRef = useRef<HTMLInputElement>(null);
  const investigatorAgencyRef = useRef<HTMLInputElement>(null);
  const noteRef = useRef<HTMLTextAreaElement>(null);
  const guard = useFormGuard();
  const { busy, run } = useManageAction();

  const illegal = reason === 'ILLEGAL_FILMING';
  const max = registration.data?.maxMeasureDays ?? 30;
  const actions: readonly OperatorAction[] = illegal
    ? ['BLOCK', 'REMOVE']
    : ['TEMPORARY_BLOCK', 'REMOVE'];
  // 신고의무 기관(판단을 못 불러오면 그렇게 다룬다)이 성착취물을 삭제하면 수사기관에 신고한 기록을 받는다. 서버가 같은 조건으로 거부한다
  const needsInvestigator =
    operator &&
    illegal &&
    action === 'REMOVE' &&
    kinds.has('CHILD_SEXUAL_EXPLOITATION') &&
    (notices.data?.childProtectionReporter ?? true);

  // 차단하면 게시물 하나가 아니라 그 종류의 서비스 단위 전체가 표시되지 않는 종류
  const wholeType = registration.data?.alertOnReceiptTypes.find((each) => each.type === targetType);
  const blocks = operator ? action === 'BLOCK' || action === 'TEMPORARY_BLOCK' : illegal;

  const show = (found: Errors) => {
    setErrors(found);
    const first = FIELDS.find((field) => found[field] !== undefined);
    const refOf = {
      targetType: targetTypeRef,
      targetId: targetIdRef,
      agencyName: agencyNameRef,
      channel: channelRef,
      reason: reasonRef,
      illegalKinds: kindsRef,
      action: actionRef,
      days: daysRef,
      investigatorReportedOn: investigatorOnRef,
      investigatorAgency: investigatorAgencyRef,
      note: noteRef,
    };
    const target = first === undefined ? null : refOf[first].current;
    if (target !== null) focusByCode(target);
  };

  const check = (): Errors => {
    const found: Errors = {};
    if (targetType === '') found.targetType = t('kasl.reports.agency.targetType.required');
    else if (targetId === '') found.targetId = t('kasl.reports.agency.targetId.required');
    if (kind === 'AGENCY' && agencyName.trim() === '') {
      found.agencyName = t('kasl.reports.agency.name.required');
    }
    if (!operator && channel === '') found.channel = t('kasl.reports.agency.channel.required');
    if (reason === '') found.reason = t('kasl.reports.agency.reason.required');
    if (illegal && kinds.size === 0) {
      found.illegalKinds = t('kasl.reports.agency.kinds.required');
    }
    if (operator) {
      if (action === '') found.action = t('kasl.reports.handle.action.required');
      const count = Number(days);
      if (
        action === 'TEMPORARY_BLOCK' &&
        !(/^[0-9]+$/.test(days.trim()) && count >= 1 && count <= max)
      ) {
        found.days = t('kasl.reports.handle.days.invalid', { max });
      }
      if (needsInvestigator) Object.assign(found, investigatorErrors(investigator, today, t));
      if (note.trim() === '') found.note = t('kasl.reports.handle.note.required');
    }
    return found;
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = check();
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    // 삭제는 되돌릴 수 없어 한 번 더 확인한다 (WCAG 3.3.4)
    if (operator && action === 'REMOVE') setConfirming('remove');
    else if (blocks && wholeType !== undefined) setConfirming('block');
    else save();
  };

  const save = () => {
    if (reason === '') return;
    const target = { targetType, targetId: Number(targetId) };
    const illegalKinds = ILLEGAL_FILMING_KINDS.filter((each) => kinds.has(each));
    run(
      async () => {
        try {
          const created =
            kind === 'OPERATOR'
              ? await api.registerOperatorMeasure({
                  ...target,
                  reason,
                  ...(illegal ? { illegalKinds } : {}),
                  action: action === '' ? 'REMOVE' : action,
                  ...(action === 'TEMPORARY_BLOCK' ? { days: Number(days) } : {}),
                  note: note.trim(),
                  ...(needsInvestigator ? investigatorRequest(investigator) : {}),
                })
              : await api.registerAgencyReport({
                  requestKind: kind,
                  ...target,
                  ...(personal ? {} : { agencyName: agencyName.trim() }),
                  channel: channel === '' ? 'OTHER' : channel,
                  ...(illegal ? { illegalKinds } : { reason }),
                  ...(detail.trim() === '' ? {} : { detail: detail.trim() }),
                });
          guard.saved();
          setConfirming(null);
          await queryClient.invalidateQueries({ queryKey: [REPORTS_URL] });
          void navigate(reportPath(created.id));
          if (kind === 'OPERATOR') return t('kasl.reports.agency.done.OPERATOR');
          if (!illegal) return t('kasl.reports.agency.done.OPEN');
          return t(personal ? 'kasl.reports.agency.done.PERSONAL' : 'kasl.reports.agency.done');
        } catch (error) {
          setConfirming(null);
          const fields = fieldErrorsFromApi<Record<Field, string>>(error);
          if (fields !== undefined) {
            show(fields);
            return null;
          }
          throw error;
        }
      },
      { keepOnNavigate: true },
    );
  };

  const submitLabel = () => {
    if (operator) return t('kasl.reports.agency.submit.OPERATOR');
    return t(illegal ? 'kasl.reports.agency.submit' : 'kasl.reports.agency.submit.OPEN');
  };

  if (!named) return <LoadingState />;
  return (
    <>
      <PageHeader
        title={t('kasl.reports.agency.title')}
        description={t('kasl.reports.agency.description')}
        parent={{ to: REPORTS_PATH, label: t('kasl.reports.title') }}
      />
      <AdminForm guardLeave={guard} onSubmit={submit}>
        <RadioGroupField
          label={t('kasl.reports.agency.kind')}
          name="requestKind"
          required
          value={kind}
          onChange={(value) => {
            const next = value as RegisterKind;
            setKind(next);
            // 구분마다 선택할 수 있는 경로와 사유가 다르다: 새 구분에 없는 값은 비운다
            const allowed: readonly AgencyChannel[] =
              next === 'PERSONAL' ? PERSONAL_CHANNELS : AGENCY_CHANNELS;
            if (channel !== '' && !allowed.includes(channel)) setChannel('');
            setReason(next === 'OPERATOR' ? '' : 'ILLEGAL_FILMING');
            setAction('');
            setErrors({});
          }}
          options={REGISTER_KINDS.map((value) => ({
            value,
            label: t(`kasl.reports.agency.kind.${value}`),
          }))}
        />
        {personal && <Notice>{t('kasl.reports.agency.personalNotice')}</Notice>}
        {operator && registration.data?.termsInForce === false && (
          <Notice tone="warning">
            <HelpParagraph
              subject={t('kasl.reports.agency.kind.OPERATOR')}
              basis={lawBasis(
                'networkAct',
                t('kasl.reports.operator.terms.basis.article'),
                t('kasl.reports.operator.terms.basis.summary'),
              )}
            >
              {t('kasl.reports.operator.terms')}
            </HelpParagraph>
          </Notice>
        )}
        <SelectField
          label={t('kasl.reports.agency.targetType')}
          required
          value={targetType}
          error={errors.targetType}
          inputRef={targetTypeRef}
          onChange={(next) => {
            setTargetType(next);
            // 종류가 바뀌면 고른 글을 비우고 찾기를 새로 연다
            setTargetId('');
          }}
          options={[
            { value: '', label: t('kasl.reports.agency.targetType.choose') },
            ...(types.data ?? []).map((value) => ({ value, label: typeName(value) })),
          ]}
        />
        {/* 게시물은 번호를 적지 않고 고른 종류에서 찾아 고른다 */}
        {targetType !== '' && (
          <TargetPicker
            key={targetType}
            type={targetType}
            typeName={typeName(targetType)}
            written
            label={t('kasl.reports.agency.targetId')}
            help={t('kasl.reports.agency.targetId.help')}
            moreHelp={t('kasl.reports.agency.targetId.help.more')}
            required
            value={targetId === '' ? [] : [targetId]}
            error={errors.targetId}
            inputRef={targetIdRef}
            onChange={(ids) => {
              setTargetId(ids[0] ?? '');
            }}
            search={(...request) => api.searchReportTargets(targetType, ...request)}
          />
        )}
        {kind === 'AGENCY' && (
          <TextField
            label={t('kasl.reports.agency.name')}
            help={t('kasl.reports.agency.name.help')}
            required
            maxLength={100}
            autoComplete="organization"
            value={agencyName}
            error={errors.agencyName}
            inputRef={agencyNameRef}
            onChange={setAgencyName}
          />
        )}
        {!operator && (
          <RadioGroupField
            label={t('kasl.reports.agency.channel')}
            name="channel"
            required
            value={channel}
            error={errors.channel}
            inputRef={channelRef}
            onChange={(value) => {
              setChannel(value as AgencyChannel);
            }}
            options={channels.map((value) => ({
              value,
              label: t(`kasl.reports.agency.channel.${value}`),
            }))}
          />
        )}
        {/* 기관·단체의 요청은 불법촬영물등만 등록하므로 사유를 묻지 않는다 */}
        {kind !== 'AGENCY' && (
          <RadioGroupField
            label={t('kasl.reports.agency.reason')}
            name="reason"
            required
            value={reason}
            error={errors.reason}
            inputRef={reasonRef}
            onChange={(value) => {
              setReason(value as AdminReportReason);
              setAction('');
              setErrors({});
            }}
            options={ADMIN_REPORT_REASONS.map((value) => ({
              value,
              label: t(`kasl.report.reason.${value}`),
            }))}
          />
        )}
        {illegal && (
          <KindsField
            value={kinds}
            error={errors.illegalKinds}
            inputRef={kindsRef}
            onChange={setKinds}
          />
        )}
        {!operator && (
          <>
            <TextAreaField
              label={t('kasl.reports.agency.detail')}
              optional
              help={t(
                personal
                  ? 'kasl.reports.agency.detail.help.PERSONAL'
                  : 'kasl.reports.agency.detail.help',
              )}
              rows={3}
              maxLength={1000}
              autoComplete="off"
              value={detail}
              onChange={setDetail}
            />
            {illegal ? (
              <Notice tone="warning">{t('kasl.reports.agency.blockNotice')}</Notice>
            ) : (
              <Notice>
                {t('kasl.reports.agency.openNotice')}
                {reason === 'RIGHTS_INFRINGEMENT' &&
                  ` ${t('kasl.reports.agency.openNotice.RIGHTS_INFRINGEMENT')}`}
              </Notice>
            )}
          </>
        )}
        {operator && reason !== '' && (
          <>
            {!illegal && (
              <Notice>
                {reason === 'RIGHTS_INFRINGEMENT' ? (
                  <HelpParagraph
                    subject={t('kasl.reports.agency.kind.OPERATOR')}
                    basis={lawBasis(
                      'networkAct',
                      t('kasl.reports.operator.rights.basis.article'),
                      t('kasl.reports.operator.rights.basis.summary'),
                    )}
                  >
                    {t('kasl.reports.operator.rights', { max })}
                  </HelpParagraph>
                ) : (
                  t('kasl.reports.operator.other')
                )}
              </Notice>
            )}
            <RadioGroupField
              label={t('kasl.reports.handle.action')}
              name="action"
              required
              value={action}
              error={errors.action}
              inputRef={actionRef}
              onChange={(value) => {
                setAction(value as OperatorAction);
              }}
              options={actions.map((value) => ({
                value,
                label: t(`kasl.reports.action.${value}`),
                help: t(
                  illegal
                    ? value === 'REMOVE'
                      ? 'kasl.reports.operator.action.REMOVE.illegal.help'
                      : 'kasl.reports.operator.action.BLOCK.help'
                    : value === 'REMOVE'
                      ? 'kasl.reports.operator.action.REMOVE.help'
                      : 'kasl.reports.operator.action.TEMPORARY_BLOCK.help',
                ),
              }))}
            />
            {action === 'TEMPORARY_BLOCK' && (
              <NumberField
                label={t('kasl.reports.handle.days')}
                unit={t('kasl.unit.days')}
                maxDigits={9}
                help={t(
                  reason === 'RIGHTS_INFRINGEMENT'
                    ? 'kasl.reports.operator.days.legal'
                    : 'kasl.reports.operator.days.policy',
                  { max },
                )}
                required
                value={days}
                error={errors.days}
                inputRef={daysRef}
                onChange={setDays}
              />
            )}
            {needsInvestigator && (
              <InvestigatorFields
                value={investigator}
                errors={errors}
                onRef={investigatorOnRef}
                agencyRef={investigatorAgencyRef}
                onChange={setInvestigator}
              />
            )}
            <TextAreaField
              label={t('kasl.reports.operator.note')}
              help={t('kasl.reports.operator.note.help')}
              required
              rows={4}
              maxLength={1000}
              autoComplete="off"
              value={note}
              error={errors.note}
              inputRef={noteRef}
              onChange={setNote}
            />
          </>
        )}
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {submitLabel()}
          </Button>
        </div>
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </AdminForm>
      <ConfirmDialog
        open={confirming !== null}
        title={
          confirming === 'block'
            ? t('kasl.reports.agency.wholeType.title')
            : t('kasl.reports.handle.remove.title')
        }
        description={
          confirming === 'block'
            ? t('kasl.reports.agency.wholeType.body', { typeName: typeName(targetType) })
            : t('kasl.reports.operator.remove.body')
        }
        confirmLabel={
          confirming === 'block' ? submitLabel() : t('kasl.reports.handle.remove.title')
        }
        danger
        busy={busy}
        onCancel={() => {
          setConfirming(null);
        }}
        onConfirm={save}
      />
    </>
  );
}
