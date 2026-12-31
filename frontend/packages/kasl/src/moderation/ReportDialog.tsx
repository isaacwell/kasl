import { type ReactNode, useCallback, useRef, useState } from 'react';
import type { ApiClient } from '../api/client.ts';
import {
  CONCEALED_NOTICE,
  type Concealment,
  concealedProps,
  useConcealedFocus,
} from '../headless/a11y/concealment.ts';
import { Dialog, DialogTitle } from '../headless/Dialog.tsx';
import { useAskToLeave } from '../site/LeaveDialog.tsx';
import { useLeaveConfirm } from '../site/leave-confirm.ts';
import { ReportForm, type ReportProgress } from './ReportForm.tsx';
import { useReportT } from './messages/index.ts';
import type { ReportClassNames } from './parts.tsx';

export interface ReportDialogProps {
  open: boolean;
  /** 닫기(취소, Esc, 접수를 마친 뒤의 [닫기]). 초점은 연 버튼으로 돌아간다 */
  onClose: () => void;
  /** 대화상자의 제목. 무엇을 신고하는지 적는다("이 글 신고하기", "홍길동의 댓글 신고") */
  title: ReactNode;
  /** 기능이 정한 종류 (`ReportTarget`의 종류) */
  targetType: string;
  /** 글의 번호. 서버는 수만 받는다 */
  targetId: number;
  /**
   * 로그인한 회원이 보는 화면인지. 회원은 계정 이메일로 결과를 받으므로 권리침해 신고의 이메일 칸을 그리지 않는다.
   * 회원만 보는 화면이면 true를 넘긴다. 기본은 false(비회원도 보는 화면)
   */
  signedIn?: boolean;
  /**
   * 신고나 정식 신고서가 접수됐다. 불법촬영물 신고는 접수와 함께 글이 가려질 수 있으므로 기능이 글을 다시 읽는다. 대화상자는 열려 있다:
   * 글이 가려져도 대화상자를 계속 그린다
   */
  onReported?: () => void;
  /**
   * 적던 신고를 가릴지. 앞서 적던 회원과 지금 로그인한 회원이 같은 사람인지 모르는 동안 준다: 지우지 않으므로 같은 사람이면 이어서 적는다.
   * 제목도 무엇을 신고하던 중인지 드러내므로 부르는 쪽이 함께 바꾼다
   */
  concealed?: Concealment | null;
  /**
   * 이 종류가 받지 않는 신고 사유(서버 `ReportTarget.reasons()`)가 있을 때 사유 선택 아래에 표시하는 안내. 제외한 문제를 어디에 알려야 하는지
   * 적는다("사이트 전체에 관한 문제는 문의로 알려 주세요"와 링크). 모든 사유를 받는 종류에는 표시하지 않는다
   */
  otherReasonGuide?: ReactNode;
  classNames?: ReportClassNames;
  client?: ApiClient;
}

/**
 * 방문자의 신고 대화상자. 방문자가 쓴 글(회원 글, 댓글)을 보이는 화면에 신고 버튼(`aria-haspopup="dialog"`)과 함께 둔다. 누가 신고할 수
 * 있는지, 무엇을 받는지는 `ReportForm`에 있다.
 *
 * - 별도 화면이 아니라 대화상자인 이유: 신고하는 글을 떠나지 않고, 불법촬영물의 정식 신고서는 신고 직후 30분 안에만 낼 수 있는 일회용 값에
 *   매여 있어 주소가 있는 화면으로 나누면 새로 고침과 뒤로 가기에 그 값을 잃는다. 신고서는 같은 대화상자의 다음 단계다.
 * - 적던 내용이 있거나 정식 신고서를 내지 않았으면 닫기 전과 다른 화면으로 이동하기 전에 묻는다. 바깥을 눌러도 닫히지 않는다.
 * - 보내는 동안에는 닫히지 않는다: 닫으면 취소한 것처럼 보이지만 보낸 요청은 끝까지 간다.
 */
export function ReportDialog({ open, ...rest }: ReportDialogProps) {
  return open ? <OpenReport {...rest} /> : null;
}

const IDLE: ReportProgress = { busy: false, unfinished: null };

function OpenReport({
  onClose,
  title,
  targetType,
  targetId,
  signedIn = false,
  onReported,
  concealed = null,
  otherReasonGuide,
  classNames = {},
  client,
}: Omit<ReportDialogProps, 'open'>) {
  const t = useReportT();
  const askToLeave = useAskToLeave();
  const [progress, setProgress] = useState(IDLE);
  const content = useRef<HTMLDivElement>(null);
  const { busy, unfinished } = progress;
  const message = unfinished === null ? null : t(`kasl.report.leave.${unfinished}`);
  const close = () => {
    if (busy) return;
    if (message === null) onClose();
    else askToLeave({ message, leaveLabel: t('kasl.report.close'), onLeave: onClose });
  };
  // 다음 단계는 맨 위부터 보인다: 아래의 버튼까지 내려온 스크롤이 남으면 대화상자의 제목이 가려진 채 시작한다
  const toTop = useCallback(() => {
    const panel = content.current?.closest('[role="dialog"]');
    if (panel) panel.scrollTop = 0;
  }, []);
  // 가리는 동안 초점은 대화상자에 둔다: 문서로 빠지면 Esc와 Tab을 받지 못한다
  useConcealedFocus(
    content,
    concealed !== null,
    () => content.current?.closest<HTMLElement>('[role="dialog"]') ?? null,
  );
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
      <DialogTitle className={classNames.dialogTitle}>{title}</DialogTitle>
      {message !== null && <LeaveGuard message={message} />}
      {concealed !== null && concealed.notice !== null && (
        <div {...CONCEALED_NOTICE} data-kasl-report-concealed="">
          {concealed.notice}
          <p className={classNames.actions}>
            <button type="button" className={classNames.secondaryButton} onClick={close}>
              {t('kasl.report.close')}
            </button>
          </p>
        </div>
      )}
      <div ref={content} {...concealedProps(concealed)}>
        <ReportForm
          targetType={targetType}
          targetId={targetId}
          signedIn={signedIn}
          onReported={onReported}
          otherReasonGuide={otherReasonGuide}
          classNames={classNames}
          client={client}
          onProgress={setProgress}
          onStep={toTop}
          onCancel={close}
          onClose={onClose}
        />
      </div>
    </Dialog>
  );
}

/** 잃을 내용이 있는 동안에만 두어 화면을 떠나기 전에 묻는다: 라우터가 막는 자리는 하나라, 늘 두지 않는다 */
function LeaveGuard({ message }: { message: string }) {
  useLeaveConfirm(true, message);
  return null;
}
