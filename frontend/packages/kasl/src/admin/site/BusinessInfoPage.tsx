import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { isApiError, isConflict } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { BusinessInfoState, BusinessInfoView } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { BUSINESS_INFO_URL as PUBLIC_BUSINESS_INFO_URL } from '../../site/BusinessInfo.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminForm, FormSection, RadioGroupField, TextField, useFormGuard } from '../AdminForm.tsx';
import { Button, TextLink } from '../Button.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useHeldDraft, useHeldForms } from '../held-forms.ts';
import { useLawBasis } from '../legal-basis.ts';
import { type KaslAdminPlainKey, useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { BUSINESS_INFO_URL, POLICY_CONTACTS_PATH, useSiteApi } from './site-api.ts';

/** 이 화면이 다루는 설정 키의 앞부분. 사이트 설정의 카드 목록에서는 뺀다(여러 칸을 함께 검사하고 저장한다) */
export const BUSINESS_INFO_SETTING_PREFIX = 'kasl.sales.business.';

/** 글로 적는 칸. 서버가 받는 길이(`BusinessInfo`)와 함께 둔다 */
const MAX_LENGTH = {
  representative: 100,
  address: 200,
  complaintAddress: 200,
  phone: 50,
  email: 254,
  registrationNumber: 50,
  mailOrderNumber: 50,
  mailOrderAgency: 100,
  hostingProvider: 100,
  purchaseSafetyProvider: 100,
  purchaseSafetyRegistration: 50,
  purchaseSafetyUrl: 500,
} as const;
type TextFieldName = keyof typeof MAX_LENGTH;

/** 화면의 칸 순서. 오류가 여럿이면 앞의 칸으로 초점을 옮긴다 */
const FIELDS = [
  'representative',
  'address',
  'complaintAddress',
  'phone',
  'email',
  'registrationNumber',
  'mailOrderReport',
  'mailOrderNumber',
  'mailOrderAgency',
  'hostingProvider',
  'purchaseSafety',
  'purchaseSafetyProvider',
  'purchaseSafetyRegistration',
  'purchaseSafetyUrl',
] as const;
type Field = (typeof FIELDS)[number];
type Values = Record<Field, string>;

const REPORTS = ['REPORTED', 'EXEMPT', 'NOT_YET'] as const;
const SAFETIES = ['DEPOSIT', 'INSURANCE', 'NOT_APPLICABLE'] as const;

const STATE_TEXT: Record<BusinessInfoState, KaslAdminPlainKey> = {
  MISSING: 'kasl.businessInfo.state.missing',
  NOT_REPORTED: 'kasl.businessInfo.state.notReported',
  COMPLETE: 'kasl.businessInfo.state.complete',
};

function valuesOf(view: BusinessInfoView): Values {
  return {
    representative: view.representative,
    address: view.address,
    complaintAddress: view.complaintAddress,
    phone: view.phone,
    email: view.email,
    registrationNumber: view.registrationNumber,
    mailOrderReport: view.mailOrderReport ?? '',
    mailOrderNumber: view.mailOrderNumber,
    mailOrderAgency: view.mailOrderAgency,
    hostingProvider: view.hostingProvider,
    purchaseSafety: view.purchaseSafety ?? '',
    purchaseSafetyProvider: view.purchaseSafetyProvider,
    purchaseSafetyRegistration: view.purchaseSafetyRegistration,
    purchaseSafetyUrl: view.purchaseSafetyUrl,
  };
}

/**
 * 사업자 정보 (`/business-info`, 최고관리자 전용, 물건이나 유료 서비스를 파는 사이트에만 있다).
 *
 * 방문자가 판매자를 알 수 있게 모든 공개 화면의 아래쪽에 표시하는 정보를 적는다(전자상거래법 제10조 ①, 제13조 ①).
 *
 * - 상호는 묻지 않는다: 처리방침의 개인정보처리자 이름을 그대로 쓰고, 값과 변경하는 곳을 보인다.
 * - 칸마다 무엇이고 어디에서 확인하는지를 칸 아래에 적는다. 통신판매업 신고와 구매안전서비스는 선택에 따라 칸이 나타난다.
 * - "아직 신고하지 않았습니다"도 저장된다: 막으면 다른 칸도 표시하지 못한다. 그 동안은 상태 줄과 점검 알림이 남는다.
 * - 구매안전서비스는 배송하는 물건을 파는 사이트에만 묻는다.
 * - 검사는 서버가 한 번에 한다. 걸리면 첫 칸으로 초점을 옮기고 알림 영역으로 읽는다.
 */
export function BusinessInfoPage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const lawBasis = useLawBasis();
  const info = useQuery({
    queryKey: apiKey(BUSINESS_INFO_URL),
    queryFn: ({ signal }) => api.businessInfo(signal),
  });
  const header = (
    <PageHeader
      title={t('kasl.businessInfo.title')}
      description={t('kasl.businessInfo.description')}
      descriptionBasis={lawBasis(
        'ecommerceAct',
        t('kasl.businessInfo.description.basis.article'),
        t('kasl.businessInfo.description.basis.summary'),
      )}
    />
  );
  if (info.isPending) return <LoadingState />;
  if (isLoadFailed(info)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void info.refetch()} />
      </>
    );
  }
  return (
    <>
      {header}
      <BusinessInfoForm view={info.data} query={info} />
    </>
  );
}

function BusinessInfoForm({
  view,
  query,
}: {
  view: BusinessInfoView;
  query: UseQueryResult<BusinessInfoView>;
}) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const lawBasis = useLawBasis();
  const queryClient = useQueryClient();
  const status = useActionStatus();
  const reloadLatest = useReloadLatest();
  const forms = useHeldForms(view, (each) => each.version);
  const form = forms.form('edit');
  const { values, change: edit } = useHeldDraft(form, valuesOf(form.data));
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});
  const [busy, setBusy] = useState(false);
  const refs = useRef<Partial<Record<Field, HTMLInputElement | null>>>({});

  const reported = values.mailOrderReport === 'REPORTED';
  const deposit = values.purchaseSafety === 'DEPOSIT';
  const joined = deposit || values.purchaseSafety === 'INSURANCE';

  const set = (field: Field) => (value: string) => {
    edit({ ...values, [field]: value });
    setErrors((current) => ({ ...current, [field]: undefined }));
    status.markDirty();
  };
  const guard = useFormGuard();
  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setErrors({});
    setBusy(true);
    status.start();
    api
      .saveBusinessInfo({
        ...values,
        mailOrderReport: REPORTS.find((each) => each === values.mailOrderReport) ?? null,
        purchaseSafety: SAFETIES.find((each) => each === values.purchaseSafety) ?? null,
        // 고치기 시작한 때의 버전: 그 사이 다른 관리자가 바꿨으면 서버가 409로 막는다
        version: form.data.version,
      })
      .then(
        async (saved) => {
          form.edit(false);
          guard.saved();
          status.succeed();
          queryClient.setQueryData(apiKey(BUSINESS_INFO_URL), saved);
          await queryClient.invalidateQueries({ queryKey: [PUBLIC_BUSINESS_INFO_URL] });
        },
        async (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const found: Partial<Record<Field, string>> = {};
            for (const item of error.fieldErrors) {
              if ((FIELDS as readonly string[]).includes(item.field)) {
                found[item.field as Field] ??= item.message;
              }
            }
            const first = FIELDS.find((field) => found[field] !== undefined);
            if (first !== undefined) {
              setErrors(found);
              announce(found[first] ?? '', 'assertive');
              const input = refs.current[first];
              if (input !== null && input !== undefined) focusByCode(input);
              status.failAtField();
              return;
            }
          }
          if (isConflict(error)) {
            const kept =
              (await forms.conflict(() => query.refetch()).catch(() => undefined)) === 'kept';
            status.fail(error, { reloaded: true, kept });
            return;
          }
          status.fail(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const text = (
    name: TextFieldName,
    autoComplete: string,
    options: { type?: 'tel' | 'email' | 'url'; optional?: boolean } = {},
  ) => (
    <TextField
      label={t(`kasl.businessInfo.field.${name}`)}
      help={t(`kasl.businessInfo.field.${name}.help`)}
      autoComplete={autoComplete}
      {...(options.type === undefined ? {} : { type: options.type })}
      {...(options.optional === true ? { optional: true } : { required: true })}
      maxLength={MAX_LENGTH[name]}
      characterCount={false}
      value={values[name]}
      error={errors[name]}
      inputRef={(element) => {
        refs.current[name] = element;
      }}
      onChange={set(name)}
    />
  );

  return (
    <>
      {forms.stale && (
        <ConflictNotice
          onReload={() => {
            reloadLatest(query, () => {
              forms.discard();
              setErrors({});
              status.reset();
            });
          }}
        />
      )}
      <Notice tone={view.state === 'COMPLETE' ? 'success' : 'warning'}>
        {t(STATE_TEXT[view.state])}
      </Notice>
      <AdminForm guardLeave={guard} onSubmit={save} className="mt-6 flex max-w-3xl flex-col gap-10">
        <FormSection title={t('kasl.businessInfo.section.seller')}>
          <dl>
            <dt className="font-semibold">{t('kasl.businessInfo.sellerName')}</dt>
            <dd className="wrap-anywhere">
              {view.tradeName ?? t('kasl.businessInfo.sellerName.none')}
            </dd>
            <dd className="text-text-muted">
              {t('kasl.businessInfo.sellerName.help')}{' '}
              <TextLink to={POLICY_CONTACTS_PATH}>
                {t('kasl.businessInfo.sellerName.link')}
              </TextLink>
            </dd>
          </dl>
          {text('representative', 'off')}
          {text('address', 'off')}
          {text('complaintAddress', 'off', { optional: true })}
          {text('phone', 'off', { type: 'tel' })}
          {text('email', 'off', { type: 'email' })}
          {text('registrationNumber', 'off')}
          {text('hostingProvider', 'off')}
        </FormSection>
        <FormSection title={t('kasl.businessInfo.section.report')}>
          <RadioGroupField
            label={t('kasl.businessInfo.field.mailOrderReport')}
            lead={t('kasl.businessInfo.field.mailOrderReport.lead')}
            basis={lawBasis(
              'ecommerceAct',
              t('kasl.businessInfo.field.mailOrderReport.basis.article'),
              t('kasl.businessInfo.field.mailOrderReport.basis.summary'),
            )}
            required
            name="kasl-business-info-report"
            value={values.mailOrderReport}
            error={errors.mailOrderReport}
            inputRef={(element) => {
              refs.current.mailOrderReport = element;
            }}
            onChange={set('mailOrderReport')}
            options={REPORTS.map((each) => ({
              value: each,
              label: t(`kasl.businessInfo.report.${each}`),
              help: t(`kasl.businessInfo.report.${each}.help`),
            }))}
          />
          {reported && (
            <>
              {text('mailOrderNumber', 'off')}
              {text('mailOrderAgency', 'off')}
              <p>{t('kasl.businessInfo.report.change', { days: view.changeReportDays })}</p>
            </>
          )}
        </FormSection>
        {view.sellsGoods && (
          <FormSection title={t('kasl.businessInfo.section.safety')}>
            <RadioGroupField
              label={t('kasl.businessInfo.field.purchaseSafety')}
              lead={t('kasl.businessInfo.field.purchaseSafety.lead')}
              basis={lawBasis(
                'ecommerceAct',
                t('kasl.businessInfo.field.purchaseSafety.basis.article'),
                t('kasl.businessInfo.field.purchaseSafety.basis.summary'),
              )}
              required
              name="kasl-business-info-safety"
              value={values.purchaseSafety}
              error={errors.purchaseSafety}
              inputRef={(element) => {
                refs.current.purchaseSafety = element;
              }}
              onChange={set('purchaseSafety')}
              options={SAFETIES.map((each) => ({
                value: each,
                label: t(`kasl.businessInfo.safety.${each}`),
                help: t(`kasl.businessInfo.safety.${each}.help`),
              }))}
            />
            {joined && (
              <>
                {text('purchaseSafetyProvider', 'off')}
                {deposit && text('purchaseSafetyRegistration', 'off')}
                {text('purchaseSafetyUrl', 'off', { type: 'url' })}
              </>
            )}
          </FormSection>
        )}
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.businessInfo.save')}
          </Button>
          <ActionStatus state={status.state} className="mt-3" />
        </div>
      </AdminForm>
    </>
  );
}
