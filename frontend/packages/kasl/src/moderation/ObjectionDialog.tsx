import { useState } from 'react';
import type { ApiClient } from '../api/client.ts';
import { Dialog, DialogTitle } from '../headless/Dialog.tsx';
import { useAskToLeave } from '../site/LeaveDialog.tsx';
import { useLeaveConfirm } from '../site/leave-confirm.ts';
import { ObjectionForm } from './ObjectionForm.tsx';
import { useReportT } from './messages/index.ts';
import { type ReportClassNames, Result } from './parts.tsx';

/**
 * 로그인한 게시자가 자신의 글에 적용된 조치에 대한 의견을 제출하는 대화상자. 제출하지 않은 의견이 있으면 닫기 전에 확인한다.
 * 제출하면 같은 대화상자에 결과를 표시한다
 */
export function ObjectionDialog({
  targetType,
  targetId,
  classNames,
  client,
  onSubmitted,
  onClose,
}: {
  targetType: string;
  targetId: number;
  classNames: ReportClassNames;
  client: ApiClient | undefined;
  onSubmitted: () => void;
  onClose: () => void;
}) {
  const t = useReportT();
  const askToLeave = useAskToLeave();
  const [progress, setProgress] = useState({ busy: false, unfinished: false });
  const [submitted, setSubmitted] = useState(false);
  const message = t('kasl.report.objection.leave');
  const unfinished = progress.unfinished && !submitted;
  useLeaveConfirm(unfinished, message);
  const close = () => {
    if (progress.busy && !submitted) return;
    if (unfinished) askToLeave({ message, leaveLabel: t('kasl.report.close'), onLeave: onClose });
    else onClose();
  };
  return (
    <Dialog
      open
      onClose={close}
      closeOnBackdrop={false}
      {...(classNames.dialog === undefined ? {} : { className: classNames.dialog })}
      {...(classNames.dialogBackdrop === undefined
        ? {}
        : { backdropClassName: classNames.dialogBackdrop })}
    >
      <DialogTitle className={classNames.dialogTitle}>
        {t('kasl.report.objection.title')}
      </DialogTitle>
      {submitted ? (
        <div className={classNames.form}>
          <Result classNames={classNames}>{t('kasl.report.objection.done')}</Result>
          <p className={classNames.actions}>
            <button type="button" className={classNames.button} onClick={onClose}>
              {t('kasl.report.close')}
            </button>
          </p>
        </div>
      ) : (
        <ObjectionForm
          of={{ targetType, targetId }}
          classNames={classNames}
          client={client}
          onProgress={setProgress}
          onSubmitted={() => {
            setSubmitted(true);
            onSubmitted();
          }}
          onCancel={close}
        />
      )}
    </Dialog>
  );
}
