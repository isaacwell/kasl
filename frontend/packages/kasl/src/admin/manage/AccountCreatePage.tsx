import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { isoDate } from '../../i18n/format.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import {
  AdminForm,
  FieldRow,
  SelectField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../AdminForm.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { Notice, useNotify } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { type OptionalDateMode, OptionalDateField } from '../OptionalDateField.tsx';
import { EMAIL_PATTERN } from '../email-format.ts';
import { ACCOUNTS_PATH } from './AccountListPage.tsx';
import {
  ACCOUNTS_URL,
  REAUTH_QUERY,
  ROLES_URL,
  ROLE_MENUS_URL,
  useManageApi,
} from './manage-api.ts';
import { PRIVACY_TRAINING_PATH, PRIVACY_TRAINING_URL, useReviewApi } from '../review/review-api.ts';
import { ACTION_LABEL } from './PermissionGrid.tsx';
import type { AdminRole, MenuCatalog, PermissionAction } from '../../api/types.ts';

const USERNAME_PATTERN = /^[a-z0-9._-]{3,32}$/;

type Field = 'username' | 'displayName' | 'email' | 'roleId' | 'expiresOn' | 'reason';
const FIELD_ORDER: readonly Field[] = [
  'username',
  'displayName',
  'email',
  'roleId',
  'expiresOn',
  'reason',
];

/**
 * 계정 만들기(초대). 만들면 48시간짜리 초대 링크가 그 이메일로 간다.
 * 권한을 주는 일이므로 **부여 사유가 필수**다.
 */
export function AccountCreatePage() {
  const t = useKaslAdminT();
  const api = useManageApi();
  const reviewApi = useReviewApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const [values, setValues] = useState<Record<Field, string>>({
    username: '',
    displayName: '',
    email: '',
    roleId: '',
    expiresOn: '',
    reason: '',
  });
  /** 사용 기한: 처음에는 "제한 없음"을 골라 둔다 */
  const [expiryMode, setExpiryMode] = useState<OptionalDateMode>('none');
  /** 화면을 연 날(한국 시간). 날짜 칸이 이보다 앞을 고르지 않게 한다. 보낼 때는 그때의 날짜로 다시 본다 */
  const [today] = useState(() => isoDate(Date.now()));
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});
  const [pending, setPending] = useState(false);
  const usernameRef = useRef<HTMLInputElement>(null);
  const displayNameRef = useRef<HTMLInputElement>(null);
  const emailRef = useRef<HTMLInputElement>(null);
  const roleRef = useRef<HTMLElement>(null);
  const expiresOnRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);

  /** 새 관리자의 첫 교육 시기(교육 일정). 개인정보를 다루는 관리자가 생기면 할 일을 계정을 만들 때 알린다 */
  const training = useQuery({
    queryKey: apiKey(PRIVACY_TRAINING_URL),
    queryFn: ({ signal }) => reviewApi.privacyTraining(signal),
    retry: false,
  });
  const roles = useQuery({
    queryKey: apiKey(ROLES_URL),
    queryFn: ({ signal }) => api.roles(signal),
    ...REAUTH_QUERY,
  });

  // 고른 역할로 할 수 있는 일을 메뉴 이름으로 보이려고 메뉴 목록을 받는다. 받지 못하면 권한 수만 보인다
  const catalog = useQuery({
    queryKey: apiKey(ROLE_MENUS_URL),
    queryFn: ({ signal }) => api.roleMenus({ signal }),
    ...REAUTH_QUERY,
    retry: false,
  });
  const chosenRole = roles.data?.find((role) => String(role.id) === values.roleId);
  // 최고관리자 계정에는 기한을 두지 않는다: 모두 만료되면 사이트를 관리할 사람이 없다
  const limited = expiryMode === 'date' && chosenRole?.system !== true;

  const set = (field: Field) => (value: string) => {
    setValues((current) => ({ ...current, [field]: value }));
    setErrors((current) => ({ ...current, [field]: undefined }));
  };
  /** 오류가 있는 첫 칸으로 초점을 옮긴다 (KWCAG 7.3.1) */
  const focusFirst = (found: Partial<Record<Field, string>>) => {
    const elements: Record<Field, HTMLElement | null> = {
      username: usernameRef.current,
      displayName: displayNameRef.current,
      email: emailRef.current,
      roleId: roleRef.current,
      expiresOn: expiresOnRef.current,
      reason: reasonRef.current,
    };
    const first = FIELD_ORDER.find((field) => found[field] !== undefined);
    const element = first === undefined ? null : elements[first];
    if (element !== null) focusByCode(element);
  };

  const guard = useFormGuard();
  const header = (
    <PageHeader title={t('kasl.accounts.create')} description={t('kasl.accounts.create.body')} />
  );

  // 안내 글이 늦게 와서 칸을 밀지 않게 함께 기다린다. 받지 못하면 시기를 정한 글 없이 폼만 보인다
  if (roles.isPending || training.isPending) return <LoadingState />;
  if (isLoadFailed(roles)) {
    return (
      <>
        {header}
        <ErrorState
          description={
            isReauthRequired(roles.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(roles.error, t)
          }
          onRetry={() => {
            void roles.refetch();
          }}
        />
      </>
    );
  }

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (pending) return;
    const username = values.username.trim();
    const displayName = values.displayName.trim();
    const email = values.email.trim();
    const reason = values.reason.trim();
    const next: Partial<Record<Field, string>> = {};
    if (!USERNAME_PATTERN.test(username)) next.username = t('kasl.accounts.field.username.format');
    if (displayName === '') next.displayName = t('kasl.accounts.field.displayName.required');
    if (!EMAIL_PATTERN.test(email)) next.email = t('kasl.account.emailChange.format');
    if (values.roleId === '') next.roleId = t('kasl.accounts.field.role.required');
    if (limited && values.expiresOn === '') {
      next.expiresOn = t('kasl.accounts.field.expiresOn.required');
    } else if (limited && values.expiresOn < isoDate(Date.now())) {
      next.expiresOn = t('kasl.accounts.field.expiresOn.past');
    }
    if (reason === '') next.reason = t('kasl.reason.required');
    setErrors(next);
    if (Object.keys(next).length > 0) {
      focusFirst(next);
      return;
    }
    setPending(true);
    api
      .createAccount({
        username,
        displayName,
        email,
        roleId: Number(values.roleId),
        ...(limited ? { expiresOn: values.expiresOn } : {}),
        reason,
      })
      .then(
        async (created) => {
          await queryClient.invalidateQueries({ queryKey: [ACCOUNTS_URL] });
          queryClient.setQueryData(apiKey(`${ACCOUNTS_URL}/${created.id}`), created);
          notify(t('kasl.accounts.create.done', { name: created.displayName, email }), {
            keepOnNavigate: true,
          });
          guard.saved();
          void navigate(`${ACCOUNTS_PATH}/${created.id}`);
        },
        (cause: unknown) => {
          setPending(false);
          const fieldErrors = fieldErrorsFromApi<Record<Field, string>>(cause);
          if (
            fieldErrors !== undefined &&
            FIELD_ORDER.some((field) => fieldErrors[field] !== undefined)
          ) {
            setErrors(fieldErrors);
            focusFirst(fieldErrors);
            return;
          }
          showFailure(cause);
        },
      );
  };

  return (
    <>
      {header}
      <Notice tone="info">{t('kasl.accounts.onePerson')}</Notice>
      {training.data !== undefined && (
        <div className="mt-4" data-kasl-training-notice="">
          <Notice tone="info" title={t('kasl.review.training.invite.title')}>
            <p>{t(`kasl.review.training.invite.${training.data.schedule.firstTraining}`)}</p>
            <p>
              <TextLink to={PRIVACY_TRAINING_PATH}>
                {t('kasl.review.training.invite.link')}
              </TextLink>
            </p>
          </Notice>
        </div>
      )}
      <AdminForm className="mt-4" guardLeave={guard} onSubmit={submit}>
        <FieldRow>
          <TextField
            label={t('kasl.account.username')}
            help={t('kasl.accounts.field.username.help')}
            width="md"
            required
            autoComplete="off"
            autoCapitalize="none"
            spellCheck={false}
            maxLength={32}
            value={values.username}
            error={errors.username}
            inputRef={usernameRef}
            onChange={set('username')}
          />
          <TextField
            label={t('kasl.accounts.field.displayName')}
            width="md"
            required
            autoComplete="off"
            maxLength={50}
            value={values.displayName}
            error={errors.displayName}
            inputRef={displayNameRef}
            onChange={set('displayName')}
          />
        </FieldRow>
        <FieldRow>
          <TextField
            label={t('kasl.account.email')}
            width="md"
            help={t('kasl.accounts.field.email.help')}
            required
            type="email"
            autoComplete="off"
            maxLength={254}
            value={values.email}
            error={errors.email}
            inputRef={emailRef}
            onChange={set('email')}
          />
          <SelectField
            label={t('kasl.account.role')}
            width="md"
            required
            value={values.roleId}
            error={errors.roleId}
            inputRef={roleRef}
            onChange={set('roleId')}
            options={[
              { value: '', label: t('kasl.accounts.field.role.choose') },
              ...roles.data.map((role) => ({ value: String(role.id), label: role.name })),
            ]}
          />
        </FieldRow>
        {chosenRole !== undefined && (
          // 역할 이름만으로는 무엇을 할 수 있는지 모른다: 고른 역할의 설명과 메뉴별 권한을 한 줄로
          <p className="text-help max-w-3xl" aria-live="polite" data-kasl-role-summary="">
            {roleSummary(chosenRole, catalog.data, t)}
          </p>
        )}
        {chosenRole?.system === true ? (
          <p data-kasl-no-expiry="">{t('kasl.accounts.superAdmin.noExpiry')}</p>
        ) : (
          <OptionalDateField
            name="kasl-account-expiry"
            label={t('kasl.accounts.field.expiry')}
            help={t('kasl.accounts.field.expiry.help')}
            moreHelp={t('kasl.accounts.field.expiry.help.more')}
            noneLabel={t('kasl.accounts.field.expiry.none')}
            dateLabel={t('kasl.accounts.field.expiry.date')}
            dateFieldLabel={t('kasl.accounts.field.expiresOn')}
            dateHelp={t('kasl.accounts.field.expiresOn.help')}
            mode={expiryMode}
            onModeChange={setExpiryMode}
            date={values.expiresOn}
            onDateChange={set('expiresOn')}
            error={errors.expiresOn}
            dateRef={expiresOnRef}
            min={today}
          />
        )}
        <TextAreaField
          label={t('kasl.accounts.field.reason')}
          help={t('kasl.accounts.field.reason.help')}
          required
          autoComplete="off"
          maxLength={500}
          value={values.reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={set('reason')}
        />
        <div className="flex flex-wrap items-center gap-3">
          <Button type="submit" variant="primary" aria-disabled={pending ? true : undefined}>
            {t('kasl.accounts.create.submit')}
          </Button>
          <LinkButton to={ACCOUNTS_PATH}>{t('kasl.confirm.cancel')}</LinkButton>
          <p role="status">{pending ? t('kasl.account.working') : ''}</p>
        </div>
      </AdminForm>
    </>
  );
}

/** 역할로 할 수 있는 일: "설명. 할 수 있는 일: 메뉴(조회·수정), …". 메뉴 목록이 없으면 권한 수 */
function roleSummary(
  role: AdminRole,
  catalog: MenuCatalog | undefined,
  t: ReturnType<typeof useKaslAdminT>,
): string {
  const parts: string[] = [];
  if (role.description !== null && role.description.trim() !== '') parts.push(role.description);
  if (role.system) {
    parts.push(t('kasl.roles.allPermissions'));
  } else if (role.permissions.length === 0) {
    parts.push(t('kasl.accounts.field.role.none'));
  } else if (catalog === undefined) {
    parts.push(t('kasl.roles.permissionCount', { count: role.permissions.length }));
  } else {
    const granted = new Set(role.permissions);
    const menus = catalog.menus
      .map((menu) => {
        const actions = menu.actions.filter((action: PermissionAction) =>
          granted.has(`${menu.key}:${action}`),
        );
        return actions.length === 0
          ? null
          : `${menu.label}(${actions.map((action) => t(ACTION_LABEL[action])).join('·')})`;
      })
      .filter((text) => text !== null);
    parts.push(t('kasl.accounts.field.role.can', { menus: menus.join(', ') }));
  }
  return parts.join(' ');
}
