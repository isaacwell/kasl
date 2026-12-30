import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import type { AdminMe } from '../../api/types.ts';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { Button } from '../../ui/Button.tsx';
import { RadioGroupField, type RadioOption } from '../../ui/form.tsx';
import { AdminDialog } from '../AdminDialog.tsx';
import { can } from '../auth/permissions.ts';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import type { ExposureFindingView } from './exposure-api.ts';

/** 숨긴 글의 처리: 삭제(그 글의 관리 화면으로 가거나 이 목록에서 바로), 수정한 뒤 공개, 숨김 해제 */
export type HiddenChoice = 'delete' | 'fix' | 'unhide';

const CHOICES = ['delete', 'fix', 'unhide'] as const satisfies readonly HiddenChoice[];

/**
 * "수정한 뒤 공개"를 어디서 하는지.
 * - `screen`: 관리자가 그 글의 관리 화면에서 고치고 공개한다
 * - `authorEdited`: 작성자가 이미 고쳤고 다시 검사에서 찾은 것이 없다. 바로 공개한다
 * - `stillFound`: 작성자가 고쳤지만 찾은 것이 남아 있다(고를 수 없다)
 * - `authorOnly`: 작성자만 고칠 수 있는데 아직 고치지 않았다(고를 수 없다)
 * - `noScreen`: 관리자가 고칠 수 있는 종류지만 관리 화면의 주소를 모른다(고를 수 없다)
 */
export type FixRoute = 'screen' | 'authorEdited' | 'stillFound' | 'authorOnly' | 'noScreen';

export function fixRouteOf(row: ExposureFindingView, path: string | undefined): FixRoute {
  if (row.adminEditable && path !== undefined) return 'screen';
  if (row.status === 'AUTHOR_EDITED') {
    return row.recheck === null || row.recheck.length === 0 ? 'authorEdited' : 'stillFound';
  }
  return row.adminEditable ? 'noScreen' : 'authorOnly';
}

/**
 * "삭제"를 어디서 하는지.
 * - `screen`: 그 글의 관리 화면에서 지운다
 * - `here`: 관리 화면이 없는 종류라 이 목록에서 사유를 적고 지운다
 * - `locked`: 처리 중인 신고가 있어 지울 수 없다(고를 수 없다. 이유는 서버가 준다)
 * - `superAdminOnly`: 다루는 메뉴가 없는 종류라 최고관리자만 지운다(고를 수 없다)
 * - `noPermission`: 그 글을 다루는 메뉴의 삭제 권한이 없다(고를 수 없다)
 * - `noScreen`: 관리 화면에서 지우는 종류지만 주소를 모른다(고를 수 없다)
 */
export type DeleteRoute =
  'screen' | 'here' | 'locked' | 'superAdminOnly' | 'noPermission' | 'noScreen';

export function deleteRouteOf(
  row: ExposureFindingView,
  path: string | undefined,
  me: AdminMe | null,
): DeleteRoute {
  const { deletion } = row;
  if (deletion === null) return path === undefined ? 'noScreen' : 'screen';
  if (deletion.menu === null) {
    if (me?.superAdmin !== true) return 'superAdminOnly';
  } else if (!can(me, `${deletion.menu}:DELETE`)) {
    return 'noPermission';
  }
  return deletion.locked === null ? 'here' : 'locked';
}

export interface HiddenDecisionDialogProps {
  /** 처리할 숨긴 글. 없으면 닫혀 있다 */
  row: ExposureFindingView | null;
  /** 글 이름(가린 제목이나 "종류 n번") */
  name: string;
  /** 처리 기한(처음 숨긴 때부터의 날 수). 법에서 온 값이라 서버가 준다 */
  maxDays: number;
  /** 그 글의 관리 화면 주소. 없으면 관리 화면으로 가는 선택지를 고를 수 없고 이유를 보인다 */
  path: string | undefined;
  /** 지금 관리자. "삭제"를 고를 수 있는지 본다(판단은 서버가 다시 한다) */
  me: AdminMe | null;
  busy: boolean;
  onConfirm: (choice: HiddenChoice) => void;
  onCancel: () => void;
}

/**
 * 숨긴 글의 처리를 글마다 고르는 대화상자. 처음에는 아무것도 고르지 않은 채로 열고, 고르지 않고 진행하면 오류를 글로 보이고 초점을 옮긴다
 * (진행 버튼은 막지 않는다: 눌러서 오류를 듣게). 고를 수 없는 선택지는 초점은 가고 이유가 함께 읽힌다.
 * "계속 숨겨 둠"은 없다: 법이 정한 기한 안에 셋 중 하나를 골라야 한다.
 */
export function HiddenDecisionDialog({
  row,
  name,
  maxDays,
  path,
  me,
  busy,
  onConfirm,
  onCancel,
}: HiddenDecisionDialogProps) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const [choice, setChoice] = useState('');
  const [error, setError] = useState<string | undefined>(undefined);
  const choiceRef = useRef<HTMLInputElement>(null);
  const formId = useId();

  const reset = () => {
    setChoice('');
    setError(undefined);
  };

  const close = () => {
    if (busy) return;
    reset();
    onCancel();
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const chosen = CHOICES.find((each) => each === choice);
    if (chosen === undefined) {
      setError(t('kasl.exposure.decide.choiceRequired'));
      if (choiceRef.current !== null) focusByCode(choiceRef.current);
      return;
    }
    reset();
    onConfirm(chosen);
  };

  const route = row === null ? 'authorOnly' : fixRouteOf(row, path);
  const deleteRoute = row === null ? 'noScreen' : deleteRouteOf(row, path, me);
  const options: RadioOption[] = [
    {
      value: 'delete',
      label: t('kasl.exposure.decide.delete'),
      help:
        deleteRoute === 'locked'
          ? (row?.deletion?.locked ?? '')
          : t(`kasl.exposure.decide.delete.${deleteRoute}`),
      disabled: deleteRoute !== 'screen' && deleteRoute !== 'here',
    },
    {
      value: 'fix',
      label: t('kasl.exposure.decide.fix'),
      help: t(`kasl.exposure.decide.fix.${route}`),
      disabled: route !== 'screen' && route !== 'authorEdited',
    },
    {
      value: 'unhide',
      label: t('kasl.exposure.decide.unhide'),
      help: t('kasl.exposure.decide.unhide.help'),
    },
  ];
  const at =
    row === null || row.hideDeadline === null ? '' : formatDateTime(row.hideDeadline, locale);

  return (
    <AdminDialog
      open={row !== null}
      onClose={close}
      title={t('kasl.exposure.decide.title')}
      description={t('kasl.exposure.decide.body', { name })}
      initialFocus={choiceRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.exposure.decide.confirm')}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit} className="flex flex-col gap-4">
        <p className="font-bold">
          {row !== null && row.overdueDays !== null
            ? t('kasl.exposure.decide.overdue', { at, days: row.overdueDays })
            : t('kasl.exposure.decide.remaining', { at, days: row?.remainingDays ?? 0 })}
        </p>
        <p>{t('kasl.exposure.decide.authorNotice')}</p>
        <RadioGroupField
          label={t('kasl.exposure.decide.choice')}
          help={t('kasl.exposure.decide.choice.help', { days: maxDays })}
          moreHelp={t('kasl.exposure.decide.choice.more')}
          basis={lawBasis(
            'networkAct',
            t('kasl.exposure.decide.choice.help.basis.article'),
            t('kasl.exposure.decide.choice.help.basis.summary'),
          )}
          required
          name={`${formId}-choice`}
          value={choice}
          error={error}
          inputRef={choiceRef}
          onChange={(value) => {
            setChoice(value);
            setError(undefined);
          }}
          options={options}
        />
      </form>
    </AdminDialog>
  );
}
