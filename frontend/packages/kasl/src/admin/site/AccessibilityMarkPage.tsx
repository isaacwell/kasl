import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useLayoutEffect, useRef, useState } from 'react';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  AccessibilityMark,
  AccessibilityMarkState,
  AccessibilityMarkStatus,
} from '../../api/types.ts';
import { focusByCode, useRemountFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ACCESSIBILITY_MARK_URL as PUBLIC_MARK_URL } from '../../site/AccessibilityMark.tsx';
import { ActionStatus, type ActionStatusControl, useActionStatus } from '../ActionStatus.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { AdminForm, TextField } from '../AdminForm.tsx';
import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { Button } from '../Button.tsx';
import { ImageSlotField, loadImageFieldValue } from '../content/fields.tsx';
import { ConflictNotice, useLeaveGuard, useReloadLatest } from '../content/edit.tsx';
import { useFileApi } from '../content/hooks.ts';
import { useHeldForms } from '../held-forms.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import { EMPTY_IMAGE_FIELD, type ImageFieldValue } from '../../editor/upload/types.ts';
import { ACCESSIBILITY_MARK_URL, useSiteApi } from './site-api.ts';
import { FieldError as ErrorText, HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

/** 마크 그림을 올릴 이미지 슬롯: 로고와 그림의 슬롯(PNG, 투명도 유지) */
const IMAGE_SLOT = 'logo';

type Field = 'imageFileId' | 'certifier' | 'certifiedOn' | 'expiresOn' | 'scope';
type Errors = Partial<Record<Field, string | undefined>>;
const FIELDS: readonly Field[] = ['imageFileId', 'certifier', 'certifiedOn', 'expiresOn', 'scope'];

const STATUS_TONE: Readonly<Record<AccessibilityMarkStatus, Tone>> = {
  NOT_STARTED: 'info',
  SHOWN: 'success',
  EXPIRING: 'warning',
  EXPIRED: 'danger',
};

const STATUS_LABEL = {
  NOT_STARTED: 'kasl.accessibilityMark.status.notStarted',
  SHOWN: 'kasl.accessibilityMark.status.shown',
  EXPIRING: 'kasl.accessibilityMark.status.expiring',
  EXPIRED: 'kasl.accessibilityMark.status.expired',
} as const;

interface Values {
  image: ImageFieldValue;
  certifier: string;
  certifiedOn: string;
  expiresOn: string;
  scope: string;
}

function parseDate(value: string): [number, number, number] | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (match === null) return null;
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])];
  const date = new Date(Date.UTC(year, month - 1, day));
  return date.getUTCMonth() === month - 1 ? [year, month, day] : null;
}

/**
 * 인증일(YYYY-MM-DD)에서 기본 만료일을 만든다: 1년 뒤 같은 날의 전날 (시행령 제21조 "인증을 받은 날부터 1년",
 * 첫날을 넣어 센다, 민법 제160조). 그날이 없으면(2월 29일) 그달의 마지막 날이다. 인증서에 적힌 날과 다르면 관리자가 고친다.
 */
export function defaultExpiresOn(certifiedOn: string): string {
  const parsed = parseDate(certifiedOn);
  if (parsed === null) return '';
  const [year, month, day] = parsed;
  // 다음 해의 같은 날의 전날. 2월 29일이면 3월 1일의 전날(2월 28일)이 된다
  return new Date(Date.UTC(year + 1, month - 1, day - 1)).toISOString().slice(0, 10);
}

function valuesOf(mark: AccessibilityMark | null, image: ImageFieldValue) {
  if (mark === null) {
    // 인증기관은 채워 두지 않는다: 지정된 기관이 여럿이고 이름이 바뀐다. 마크에 적힌 이름을 그대로 적게 한다
    return { image, certifier: '', certifiedOn: '', expiresOn: '', scope: '' };
  }
  return {
    image,
    certifier: mark.certifier,
    certifiedOn: mark.certifiedOn,
    expiresOn: mark.expiresOn,
    scope: mark.scope,
  };
}

/** 저장하는 값. 이미지는 어느 파일인지만 본다 */
const contentOf = ({ image, ...rest }: Values) => ({
  ...rest,
  fileId: image.image?.fileId ?? null,
});

/**
 * 웹 접근성 인증마크 (`/accessibility-mark`, 최고관리자 전용).
 *
 * 웹 접근성 품질인증을 받은 사이트가 인증기관에서 받은 마크 파일과 인증 정보(인증기관, 인증일, 만료일, 인증 범위)를 적으면
 * 공개 화면의 푸터에 마크가 보인다. KASL은 마크 그림을 넣어 두지 않는다: 인증받지 않은 사이트의 표시는 과태료 대상이다.
 *
 * - 칸마다 왜 묻는지와 무엇이 바뀌는지를 칸 옆에 적는다(설명서 없이 이 화면만으로 알 수 있게).
 * - 마크 그림에는 인증기관과 유효기간이 그려져 있다: 폼 위에서 그 글을 칸에 똑같이 옮겨 적고, 갱신하면 새 마크를 받아 올리라고 안내한다.
 * - 인증기관 칸은 채워 두지 않고 자리 표시 글자로 예만 보인다(레이블과 설명은 따로 보인다, KWCAG 7.3.2).
 * - 인증일을 적으면 만료일 칸이 비었거나 앞서 저절로 채운 값일 때 1년 뒤의 전날로 채운다.
 * - 정보는 하나다. 있으면 같은 폼으로 고치고(버전을 함께 보낸다), 지우기는 확인 대화상자를 거친다.
 * - 다른 관리자가 먼저 고쳤으면(409) 쓰던 칸을 그대로 두고 알린다. [최신 내용 다시 불러오기]를 누를 때만 폼을 다시 채운다.
 * - 검사에 걸리면 첫 칸으로 초점을 옮기고 알림 영역으로 읽는다. 지운 뒤에는 누른 단추가 사라지므로 본문으로 초점을 옮긴다.
 */
export function AccessibilityMarkPage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const files = useFileApi();
  // 지운 횟수. 지우면 폼이 새로 그려지므로(버전이 바뀐다) 초점 옮김은 여기서 한다
  const [deleted, setDeleted] = useState(0);
  // 상태 줄은 폼 밖에 둔다: 저장하면 폼이 새 버전으로 다시 그려지는데, 새로 생긴 상태 줄의 글은 읽히지 않는다
  const status = useActionStatus();
  useLayoutEffect(() => {
    if (deleted === 0) return;
    const main = document.getElementById(ADMIN_MAIN_ID);
    if (main !== null) focusByCode(main);
  }, [deleted]);
  const state = useQuery({
    queryKey: apiKey(ACCESSIBILITY_MARK_URL),
    queryFn: async ({ signal }) => {
      const loaded = await api.accessibilityMark(signal);
      const image =
        loaded.mark === null
          ? EMPTY_IMAGE_FIELD
          : await loadImageFieldValue(files, loaded.mark.image, 240, signal);
      return { ...loaded, image };
    },
  });
  const formRef = useRemountFocus<HTMLDivElement>(state.data?.mark?.version, ADMIN_MAIN_ID);
  const header = (
    <PageHeader
      title={t('kasl.accessibilityMark.title')}
      description={t('kasl.accessibilityMark.description')}
    />
  );
  if (state.isPending) return <LoadingState />;
  if (isLoadFailed(state)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void state.refetch()} />
      </>
    );
  }
  return (
    <>
      {header}
      <div ref={formRef} className="contents">
        <AccessibilityMarkEditor
          state={state.data}
          query={state}
          status={status}
          onDeleted={() => {
            setDeleted((count) => count + 1);
          }}
        />
      </div>
      <ActionStatus state={status.state} className="mb-6" />
    </>
  );
}

type LoadedMark = AccessibilityMarkState & { image: ImageFieldValue };

/** 고치는 동안 폼의 바탕을 붙들어 둔다(`useHeldForms`): 다른 관리자가 먼저 고쳐도 쓰던 칸을 지우지 않는다 */
function AccessibilityMarkEditor({
  state,
  query,
  status,
  onDeleted,
}: {
  state: LoadedMark;
  query: UseQueryResult<LoadedMark>;
  status: ActionStatusControl;
  onDeleted: () => void;
}) {
  const forms = useHeldForms(state, (each) => each.mark?.version);
  const reloadLatest = useReloadLatest();
  const form = forms.form('edit');
  return (
    <>
      {forms.stale && (
        <ConflictNotice
          onReload={() => {
            reloadLatest(query, () => {
              forms.discard();
              status.reset();
            });
          }}
        />
      )}
      <AccessibilityMarkForm
        key={form.key}
        state={form.data}
        image={form.data.image}
        status={status}
        onEdit={form.edit}
        onSaved={() => {
          form.edit(false);
        }}
        onConflict={() => forms.conflict(() => query.refetch())}
        onDeleted={onDeleted}
      />
    </>
  );
}

interface FormProps {
  state: AccessibilityMarkState;
  image: ImageFieldValue;
  onEdit: () => void;
  /** 저장했거나 지웠다. 새 내용이 오면 그 값으로 다시 채운다 */
  onSaved: () => void;
  onConflict: () => Promise<unknown>;
  /** 페이지가 쥔 상태 줄 */
  status: ActionStatusControl;
  onDeleted: () => void;
}

function AccessibilityMarkForm({
  state,
  image,
  status,
  onEdit,
  onSaved,
  onConflict,
  onDeleted,
}: FormProps) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const mark = state.mark;
  const [values, setValues] = useState<Values>(() => valuesOf(mark, image));
  /** 마지막으로 저장한 값. 저장한 뒤 다시 불러오지 못해 이 폼이 남아도, 다시 고치면 떠나기 전에 묻는다 */
  const [savedValues, setSavedValues] = useState(values);
  const leave = useLeaveGuard(!sameValues(contentOf(values), contentOf(savedValues)));
  /** 만료일 칸을 화면이 채웠는지. 관리자가 고치면 인증일을 바꿔도 덮어쓰지 않는다 */
  const [autoExpires, setAutoExpires] = useState(mark === null);
  const [errors, setErrors] = useState<Errors>({});
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const imageRef = useRef<HTMLDivElement>(null);
  const certifierRef = useRef<HTMLInputElement>(null);
  const certifiedOnRef = useRef<HTMLInputElement>(null);
  const expiresOnRef = useRef<HTMLInputElement>(null);
  const scopeRef = useRef<HTMLInputElement>(null);

  const set = (field: Exclude<Field, 'imageFileId'>) => (value: string) => {
    setValues((current) => {
      const next = { ...current, [field]: value };
      if (field === 'certifiedOn' && autoExpires) next.expiresOn = defaultExpiresOn(value);
      return next;
    });
    if (field === 'expiresOn') setAutoExpires(false);
    setErrors((current) => ({ ...current, [field]: undefined }));
    status.markDirty();
    onEdit();
  };

  const fail = (found: Errors) => {
    setErrors(found);
    const first = FIELDS.find((field) => found[field] !== undefined);
    if (first === undefined) return;
    announce(found[first] ?? '', 'assertive');
    const inputs = {
      certifier: certifierRef,
      certifiedOn: certifiedOnRef,
      expiresOn: expiresOnRef,
      scope: scopeRef,
    };
    const target =
      first === 'imageFileId'
        ? imageRef.current?.querySelector<HTMLElement>('[data-kasl-pick]')
        : inputs[first].current;
    if (target !== null && target !== undefined) focusByCode(target);
  };

  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: [ACCESSIBILITY_MARK_URL] });
    await queryClient.invalidateQueries({ queryKey: [PUBLIC_MARK_URL] });
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Errors = {};
    const fileId = values.image.image?.fileId;
    if (fileId === undefined) found.imageFileId = t('kasl.accessibilityMark.error.image');
    if (values.certifier.trim() === '') {
      found.certifier = t('kasl.accessibilityMark.error.certifier');
    }
    if (values.certifiedOn === '') {
      found.certifiedOn = t('kasl.accessibilityMark.error.dateRequired');
    }
    if (values.expiresOn === '') {
      found.expiresOn = t('kasl.accessibilityMark.error.dateRequired');
    } else if (values.certifiedOn !== '' && values.expiresOn <= values.certifiedOn) {
      found.expiresOn = t('kasl.accessibilityMark.error.order');
    } else if (
      values.certifiedOn !== '' &&
      defaultExpiresOn(values.certifiedOn) !== '' &&
      values.expiresOn > nextYear(values.certifiedOn)
    ) {
      found.expiresOn = t('kasl.accessibilityMark.error.tooLong');
    }
    if (values.scope.trim() === '') found.scope = t('kasl.accessibilityMark.error.scope');
    if (Object.keys(found).length > 0 || fileId === undefined) {
      fail(found);
      return;
    }
    setErrors({});
    setBusy(true);
    status.start();
    api
      .saveAccessibilityMark({
        certifier: values.certifier.trim(),
        certifiedOn: values.certifiedOn,
        expiresOn: values.expiresOn,
        scope: values.scope.trim(),
        imageFileId: fileId,
        version: mark?.version ?? null,
      })
      .then(
        async () => {
          // 같은 화면에 머물므로 결과는 폼 아래 상태 줄만 알린다
          status.succeed();
          setSavedValues(values);
          onSaved();
          await refresh();
        },
        async (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const fromServer: Errors = {};
            for (const item of error.fieldErrors) {
              if ((FIELDS as readonly string[]).includes(item.field)) {
                fromServer[item.field as Field] ??= item.message;
              }
            }
            if (Object.keys(fromServer).length > 0) {
              fail(fromServer);
              status.failAtField();
              return;
            }
          }
          if (isApiError(error, 'conflict')) {
            // 다른 관리자가 먼저 바꿨다: 지금 정보를 다시 불러온 뒤 서버의 이유와 함께 알린다. 쓰던 칸은 그대로 둔다
            const kept = (await onConflict().catch(() => undefined)) === 'kept';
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

  const remove = () => {
    if (busy) return;
    setBusy(true);
    status.start(t('kasl.content.working'));
    let gone = false;
    api
      .deleteAccessibilityMark()
      .then(
        async () => {
          gone = true;
          onSaved();
          // 지우면 폼이 새로 그려지고 초점이 본문으로 간다(화면 구성이 바뀐다): 알림 영역이 알린다
          status.reset();
          await refresh();
          setConfirming(false);
          notify(t('kasl.accessibilityMark.deleted'));
        },
        async (error: unknown) => {
          status.reset();
          if (isApiError(error, 'not-found')) {
            gone = true;
            onSaved();
            setConfirming(false);
            await refresh();
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
        if (gone) onDeleted();
      });
  };

  return (
    <>
      <Notice tone="warning" title={t('kasl.accessibilityMark.law.title')}>
        <HelpParagraph
          subject={t('kasl.accessibilityMark.law.title.short')}
          moreHelp={t('kasl.accessibilityMark.law.body.more')}
          basis={lawBasis(
            'digitalInclusionAct',
            t('kasl.accessibilityMark.law.body.basis.article'),
            t('kasl.accessibilityMark.law.body.basis.summary'),
          )}
        >
          {t('kasl.accessibilityMark.law.body')}
        </HelpParagraph>
      </Notice>
      <section
        aria-labelledby="kasl-accessibility-mark-current"
        className="border-line rounded-card my-6 border p-4"
      >
        <h2 id="kasl-accessibility-mark-current" className="mb-3 text-lg font-bold">
          {t('kasl.accessibilityMark.current.title')}
        </h2>
        {mark === null ? (
          <p>{t('kasl.accessibilityMark.current.none')}</p>
        ) : (
          <>
            <dl className="mb-4 grid gap-y-1">
              <dt className="mt-2 font-bold first:mt-0">
                {t('kasl.accessibilityMark.status.label')}
              </dt>
              <dd className="flex flex-wrap items-center gap-2">
                <StatusBadge tone={STATUS_TONE[mark.status]}>
                  {t(STATUS_LABEL[mark.status])}
                </StatusBadge>
                <span>{statusText(mark, t, state.alertDaysBefore, locale)}</span>
              </dd>
              <dt className="mt-2 font-bold first:mt-0">
                {t('kasl.accessibilityMark.current.alt')}
              </dt>
              <dd className="break-words">{mark.altText}</dd>
              <dt className="mt-2 font-bold first:mt-0">
                {t('kasl.accessibilityMark.current.updated')}
              </dt>
              <dd>
                {t('kasl.accessibilityMark.current.updatedValue', {
                  name: mark.updatedByName,
                  at: formatDateTime(mark.updatedAt, locale),
                })}
              </dd>
            </dl>
            <Button
              variant="danger"
              onClick={() => {
                setConfirming(true);
              }}
            >
              {t('kasl.accessibilityMark.delete')}
            </Button>
          </>
        )}
      </section>
      <section
        aria-labelledby="kasl-accessibility-mark-form"
        className="border-line rounded-card mb-6 border p-4"
      >
        <h2 id="kasl-accessibility-mark-form" className="mb-3 text-lg font-bold">
          {t(
            mark === null
              ? 'kasl.accessibilityMark.form.create'
              : 'kasl.accessibilityMark.form.edit',
          )}
        </h2>
        <p className="mb-4">{t('kasl.accessibilityMark.form.guide')}</p>
        <AdminForm onSubmit={save}>
          <div ref={imageRef} className="flex flex-col gap-2">
            <ImageSlotField
              label={t('kasl.accessibilityMark.field.image')}
              required
              help={
                <HelpParagraph
                  className="text-text-muted"
                  subject={t('kasl.accessibilityMark.field.image')}
                  basis={lawBasis(
                    'digitalInclusionDecree',
                    t('kasl.accessibilityMark.field.image.help.basis.article'),
                    t('kasl.accessibilityMark.field.image.help.basis.summary'),
                  )}
                >
                  {t('kasl.accessibilityMark.field.image.help')}
                </HelpParagraph>
              }
              slot={IMAGE_SLOT}
              description={false}
              value={values.image}
              onChange={(next) => {
                setValues((current) => ({ ...current, image: next }));
                setErrors((current) => ({ ...current, imageFileId: undefined }));
                status.markDirty();
                onEdit();
              }}
            />
            {errors.imageFileId !== undefined && (
              <div data-kasl-field-error="">
                <ErrorText>{errors.imageFileId}</ErrorText>
              </div>
            )}
          </div>
          {/* 근거: 「디지털포용법 시행령」 제23조 ①(인증 표시는 별표 3의 도안으로)과 별표 3 제3호("도안에는 … 인증기관과
              유효기간을 명확히 표시해야 한다") */}
          <TextField
            label={t('kasl.accessibilityMark.field.certifier')}
            help={t('kasl.accessibilityMark.field.certifier.help')}
            moreHelp={t('kasl.accessibilityMark.field.certifier.help.more')}
            basis={lawBasis(
              'digitalInclusionDecree',
              t('kasl.accessibilityMark.field.certifier.basis.article'),
              t('kasl.accessibilityMark.field.certifier.basis.summary'),
            )}
            autoComplete="organization"
            required
            maxLength={state.maxCertifierLength}
            value={values.certifier}
            error={errors.certifier}
            inputRef={certifierRef}
            onChange={set('certifier')}
          />
          <TextField
            label={t('kasl.accessibilityMark.field.certifiedOn')}
            help={t('kasl.accessibilityMark.field.certifiedOn.help')}
            moreHelp={t('kasl.accessibilityMark.field.certifiedOn.help.more')}
            type="date"
            autoComplete="off"
            required
            value={values.certifiedOn}
            error={errors.certifiedOn}
            inputRef={certifiedOnRef}
            onChange={set('certifiedOn')}
          />
          <TextField
            label={t('kasl.accessibilityMark.field.expiresOn')}
            help={t('kasl.accessibilityMark.field.expiresOn.help')}
            moreHelp={t('kasl.accessibilityMark.field.expiresOn.help.more', {
              days: state.alertDaysBefore,
            })}
            basis={lawBasis(
              'digitalInclusionDecree',
              t('kasl.accessibilityMark.field.expiresOn.help.basis.article'),
              t('kasl.accessibilityMark.field.expiresOn.help.basis.summary'),
            )}
            type="date"
            autoComplete="off"
            required
            value={values.expiresOn}
            error={errors.expiresOn}
            inputRef={expiresOnRef}
            onChange={set('expiresOn')}
          />
          <TextField
            label={t('kasl.accessibilityMark.field.scope')}
            help={t('kasl.accessibilityMark.field.scope.help')}
            moreHelp={t('kasl.accessibilityMark.field.scope.help.more')}
            basis={lawBasis(
              'digitalInclusionDecree',
              t('kasl.accessibilityMark.field.scope.help.basis.article'),
              t('kasl.accessibilityMark.field.scope.help.basis.summary'),
            )}
            autoComplete="off"
            required
            maxLength={state.maxScopeLength}
            value={values.scope}
            error={errors.scope}
            inputRef={scopeRef}
            onChange={set('scope')}
          />
          <div>
            <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
              {t('kasl.accessibilityMark.save')}
            </Button>
          </div>
        </AdminForm>
      </section>
      <ConfirmDialog
        open={confirming}
        title={t('kasl.accessibilityMark.delete')}
        description={t('kasl.accessibilityMark.delete.body')}
        confirmLabel={t('kasl.accessibilityMark.delete')}
        danger
        busy={busy}
        onConfirm={remove}
        onCancel={() => {
          if (!busy) setConfirming(false);
        }}
      />
      {leave.dialog}
    </>
  );
}

/** 인증일의 1년 뒤 같은 날(만료일의 상한). 그날이 없으면 그달의 마지막 날이다(서버의 `LocalDate.plusYears`와 같다) */
function nextYear(certifiedOn: string): string {
  const parsed = parseDate(certifiedOn);
  if (parsed === null) return '';
  const [year, month, day] = parsed;
  const date = new Date(Date.UTC(year + 1, month - 1, day));
  if (date.getUTCMonth() !== month - 1) date.setUTCDate(0);
  return date.toISOString().slice(0, 10);
}

function statusText(
  mark: AccessibilityMark,
  t: ReturnType<typeof useKaslAdminT>,
  alertDaysBefore: number,
  locale: string,
): string {
  switch (mark.status) {
    case 'NOT_STARTED':
      return t('kasl.accessibilityMark.status.notStarted.text', {
        date: formatDate(mark.certifiedOn, locale),
      });
    case 'SHOWN':
      return t('kasl.accessibilityMark.status.shown.text', {
        date: formatDate(mark.expiresOn, locale),
        days: mark.daysLeft,
        alert: alertDaysBefore,
      });
    case 'EXPIRING':
      return t('kasl.accessibilityMark.status.expiring.text', {
        date: formatDate(mark.expiresOn, locale),
        days: mark.daysLeft,
      });
    case 'EXPIRED':
      return t('kasl.accessibilityMark.status.expired.text', {
        date: formatDate(mark.expiresOn, locale),
      });
  }
}
