import { kaslI18n } from '../i18n/messages/index.ts';
import {
  alertClass,
  dialogClassNames,
  fieldClassNames,
  formReplyClassNames,
  noticeBoxClass,
  privacyClassNames,
} from '../site-ui/classes.ts';
import {
  LoadFailed,
  Loading,
  NotFoundPage,
  inputClass,
  linkClass,
  primaryButtonClass,
  subtleButtonClass,
} from '../site-ui/parts.tsx';
import type { SiteModule } from '../site/define.ts';
import { TERMS_PATH, createTermsRoutes } from '../site/Terms.tsx';
import type { CopyrightPageClassNames, CopyrightPageOptions } from './CopyrightPage.tsx';
import { reportShellI18n } from './messages/shell.ts';
import type { ReportObjectionClassNames } from './ReportObjectionPage.tsx';
import { COPYRIGHT_PATH, createCopyrightRoutes, createReportObjectionRoutes } from './routes.tsx';

/*
 * `@isaacwell/kasl/moderation/site`: 신고 모듈(선택 모듈 `kasl-moderation`)의 사이트 묶음.
 * 공개 화면에 "저작권 보호 안내"(`/copyright`, 저작권법 제103조 ④)를 더하고 푸터 링크(`footerLinks`)로 바닥글과 사이트맵에 그 링크를 둔다.
 * 이용약관(`/terms`, `/terms/:version`, `/terms/:version/comparison`)과 그 푸터 링크도 더한다: 게시물을 조치하는 내용과 절차는 미리 약관에 밝혀야
 * 하므로(정보통신망법 제44조의2 ⑤) 회원이 없어도 신고 대상이 있는 사이트에는 약관이 있다. 약관을 만들 수 없는 사이트에서는 배치가 그 링크를 뺀다
 * (`useShownFooterLinks`).
 * 신고 부품은 글을 보이는 화면(회원 글, 댓글)이 직접 둔다. 이 묶음을 넣으면 관리자 진입 파일이
 * `@isaacwell/kasl/moderation/admin`의 신고 처리·기관 요청 화면을 불러온다. 회원 모듈이나 댓글 모듈을 쓰는 사이트는 함께 넣는다
 * (백엔드의 `kasl-member`·`kasl-comment`가 `kasl-moderation`을 데려온다, `checkKaslModules`).
 */

/** "저작권 보호 안내"의 기본 모양 */
export const copyrightClassNames: CopyrightPageClassNames = {
  root: 'flex max-w-3xl flex-col gap-6',
  title: 'text-3xl leading-tight font-bold',
  section: 'border-line flex flex-col gap-3 border-t pt-6',
  sectionTitle: 'text-xl font-bold',
  list: 'grid gap-x-6 gap-y-1 sm:grid-cols-2',
  term: 'font-bold',
  notice: noticeBoxClass,
  link: linkClass,
};

/** 조치에 대한 의견 제출 화면의 기본 모양. 게시자의 조치 안내(`AuthorMeasureNotice`)와 그 대화상자에도 넘길 수 있다 */
export const reportObjectionClassNames: ReportObjectionClassNames = {
  root: formReplyClassNames.root,
  title: formReplyClassNames.title,
  lead: formReplyClassNames.lead,
  ...fieldClassNames,
  input: inputClass,
  button: primaryButtonClass,
  secondaryButton: subtleButtonClass,
  actions: 'flex flex-wrap items-center gap-x-4 gap-y-2',
  notice: noticeBoxClass,
  alert: alertClass,
  ...dialogClassNames,
};

/** `moderation()`의 옵션: "저작권 보호 안내" 화면의 옵션을 바꾼다. 불러오는 중·실패 표시는 이용약관도 같은 것을 쓴다 */
export interface ModerationSiteOptions extends Partial<CopyrightPageOptions> {
  /**
   * 조치에 대한 게시자의 의견 제출 화면의 주소(언어 접두어 제외). 서버 설정 `kasl.report.objection.page-path`와 같은 글자로 정한다.
   * 없으면 화면을 만들지 않고, 게시자에게는 문의처를 안내한다
   */
  objectionPath?: string;
  /** 의견 제출 화면의 모양 */
  objectionClassNames?: ReportObjectionClassNames;
}

/** 신고 모듈의 사이트 묶음 */
export function moderation(options: ModerationSiteOptions = {}): SiteModule {
  return {
    id: 'moderation',
    routes: [
      ...createTermsRoutes({
        loading: options.loading ?? Loading,
        failed: options.failed ?? LoadFailed,
        notFound: NotFoundPage,
        classNames: privacyClassNames,
      }),
      ...createCopyrightRoutes({
        loading: options.loading ?? Loading,
        failed: options.failed ?? LoadFailed,
        classNames: options.classNames ?? copyrightClassNames,
      }),
      ...(options.objectionPath === undefined
        ? []
        : createReportObjectionRoutes({
            path: options.objectionPath,
            loading: options.loading ?? Loading,
            classNames: options.objectionClassNames ?? reportObjectionClassNames,
          })),
    ],
    // 데이터로 두어 푸터와 사이트맵(`/site-map`)에 함께 나온다. 처리방침 링크만 굵게 두고 이용약관 링크는 굵게 하지 않는다
    footerLinks: [
      {
        id: 'copyright',
        path: COPYRIGHT_PATH,
        label: reportShellI18n.text('kasl.report.copyright.title'),
      },
      { id: 'terms', path: TERMS_PATH, label: kaslI18n.text('kasl.terms.title') },
    ],
  };
}
