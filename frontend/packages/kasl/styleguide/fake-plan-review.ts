import type { components as CoreComponents } from '../src/api/generated/schema.ts';
import { rendered } from './rendered-html.ts';

/**
 * 가짜 이행 점검의 물을 것: 다섯 묶음의 지금 값, 확인할 사실, 확인할 것의 문장(서버 `PlanReviewSheet`·`PlanReviewCheck`).
 * 문장과 번호는 서버의 메시지와 맞췄다. 지난 점검에서 조치하기로 한 것(`last`)은 `fake-review.ts`가 자기 기록으로 채운다.
 */

type Core = CoreComponents['schemas'];
type Check = Core['PlanCheckView'];

const section = (number: number, title: string, text: string): Core['PlanSectionView'] => ({
  number,
  title,
  renderedHtml: rendered(`<p>${text}</p>`),
});
const check = (
  key: string,
  title: string,
  text: string,
  sections: Core['PlanSectionView'][],
  sectionsShown = false,
): Check => ({
  key,
  title,
  numbers: sections.map((part) => part.number),
  text,
  sections,
  sectionsShown,
  last: null,
});

/** 확인할 것의 문장들의 표시. 서버는 문장으로 셈하지만 여기서는 고정된 값이다 */
export const PLAN_CHECKED_TEXT = 'fake-checked-text';
export const PLAN_REVISION = '2026-9';

const GROUPS: readonly Core['PlanGroupView'][] = [
  {
    key: 'people',
    title: '사람과 권한',
    values: [
      {
        key: 'officer',
        label: '개인정보 보호책임자',
        text: '김보호 (사무국장)',
        link: 'policy-contacts',
      },
      { key: 'accounts', label: '관리자 계정', text: '2개(정지한 계정은 제외)', link: 'accounts' },
      {
        key: 'account-review',
        label: '마지막 정기 권한 점검',
        text: '2026년 9월 1일',
        link: 'account-review',
      },
      {
        key: 'training',
        label: '마지막 개인정보 보호 교육',
        text: '기록 없음',
        link: 'privacy-training',
      },
    ],
    notices: [
      '지난 1년 안의 개인정보 보호 교육 기록이 없습니다. 교육을 했다면 정기 점검 > 개인정보취급자 교육 화면에 먼저 기록해 주세요.',
    ],
    checks: [
      check('officer', '개인정보 보호책임자', '개인정보 보호책임자는 지금도 김보호입니다.', [
        section(2, '보호책임자 자격·지정', '사무국장을 개인정보 보호책임자로 지정합니다.'),
      ]),
      check(
        'accounts',
        '관리자 계정과 역할',
        '위 표의 관리자 계정을 가진 사람은 모두 지금도 이 사이트의 일을 담당하고 있고, 계정마다 역할이 그 사람이 담당하는 업무에 맞습니다.',
        [
          section(1, '보호 조직 구성·운영', '보호책임자와 관리자가 보호 조직을 이룹니다.'),
          section(3, '보호책임자·취급자의 역할·책임', '관리자는 맡은 일에만 권한을 사용합니다.'),
        ],
      ),
      check(
        'rights',
        '계정 정지와 공동 사용',
        '일을 그만두었거나 담당 업무가 변경된 사람의 관리자 계정은 바로 정지하거나 역할을 변경했고, 관리자 계정 하나를 여러 사람이 함께 사용하지 않습니다.',
        [section(5, '접근 권한 관리', '일이 바뀌면 지체 없이 권한을 바꿉니다.')],
      ),
      check(
        'training',
        '개인정보 보호 교육',
        '개인정보를 다루는 관리자는 모두 지난 1년 안에 개인정보 보호 교육을 받았고, 그 교육의 기록이 위에 있습니다.',
        [section(4, '취급자 관리·감독·교육', '한 해에 한 번 이상 교육합니다.')],
      ),
    ],
  },
  {
    key: 'access',
    title: '관리자 화면 접속과 접속기록',
    values: [
      {
        key: 'limits',
        label: '관리자 화면의 접속 제한',
        text: '국내 IP에서만 접속할 수 있게 하는 설정 켬, 접속을 허용한 IP 0개, 차단한 IP 1개, 30분 동안 사용하지 않으면 자동 로그아웃',
        link: 'access-rules',
      },
      { key: 'access-review', label: '접속기록 점검', text: '기록 없음', link: 'access-review' },
    ],
    notices: [],
    checks: [
      check(
        'devices',
        '관리자 화면에 접속하는 기기',
        '관리자는 관리자 화면에 내부 관리계획 6번에 기재한 기기로만 접속하고, 그 기기를 계획에 기재한 방법대로 관리합니다.',
        [section(6, '접근통제', '회사가 지급한 PC로만 접속하고 화면 잠금을 설정합니다.')],
        true,
      ),
      check(
        'logs',
        '접속기록 점검',
        '접속기록 점검을 달마다 했고, 평소와 다른 기록이 있었을 때는 누가 왜 접속했는지 확인하고 조치했습니다.',
        [section(8, '접속기록 보관·점검', '달마다 접속기록을 점검합니다.')],
      ),
    ],
  },
  {
    key: 'files',
    title: '다운로드한 파일, 백업, 종이 문서',
    values: [
      {
        key: 'downloads',
        label: '관리자가 개인정보를 파일로 다운로드한 기록',
        text: '3건',
        link: 'audit',
      },
    ],
    notices: [],
    checks: [
      check(
        'encryption',
        '파일의 암호와 백업',
        '관리자가 다운로드한 개인정보 파일은 암호를 걸어 저장합니다. 백업은 내부 관리계획 7번에 기재한 방법대로 보관합니다.',
        [section(7, '암호화', '백업은 암호화해 다른 곳에 둡니다.')],
        true,
      ),
      check(
        'printing',
        '다운로드와 인쇄',
        '관리자는 개인정보를 꼭 필요할 때 필요한 항목만 다운로드하거나 인쇄하고, 일이 끝나면 다운로드한 파일은 삭제하고 인쇄물은 파쇄합니다. (다운로드하거나 인쇄한 적이 없으면 그대로 사실입니다.)',
        [section(12, '출력·복사 시 안전조치', '필요한 항목만 인쇄합니다.')],
      ),
      check(
        'paper',
        '서류와 저장매체',
        '개인정보가 들어 있는 서류와 USB·외장 디스크는 잠기는 곳에 보관하고, 버릴 때는 파쇄하거나 복원할 수 없게 삭제합니다. (이런 서류나 저장매체가 없으면 그대로 사실입니다.)',
        [
          section(11, '물리적 안전조치', '서류는 잠기는 서랍에 보관합니다.'),
          section(13, '파기', '종이는 파쇄합니다.'),
        ],
      ),
    ],
  },
  {
    key: 'security',
    title: '서버와 PC의 보안',
    values: [
      {
        key: 'vulnerability',
        label: '취약점 점검',
        text: '이 사이트가 기록하지 않는 일입니다. 서버를 관리하는 담당자(운영 업체나 사이트 개발자)에게 점검 결과를 받아 확인합니다.',
        link: null,
      },
    ],
    notices: [],
    checks: [
      check(
        'malware',
        '보안 프로그램과 업데이트',
        '관리자 화면에 접속하는 업무용 PC에는 내부 관리계획 9번에 기재한 보안 프로그램이 활성화되어 있고 업데이트됩니다. PC와 서버에서 사용하는 프로그램의 보안 업데이트가 나오면 계획에 기재한 대로 적용했습니다.',
        [section(9, '악성프로그램 방지', 'PC의 기본 백신을 켜 두고 매일 업데이트합니다.')],
        true,
      ),
      check(
        'vulnerability',
        '취약점 점검',
        '이 사이트와 서버의 취약점 점검을 내부 관리계획 10번에 기재한 주기와 방법대로 했고, 점검에서 발견된 문제를 조치했으며, 결과를 계획에 기재한 곳에 남겼습니다.',
        [section(10, '취약점 점검', '한 해에 한 번 운영 업체가 점검합니다.')],
        true,
      ),
    ],
  },
  {
    key: 'plan',
    title: '사고 대응, 개인정보 처리를 맡긴 업체, 계획의 관리',
    values: [
      {
        key: 'contact',
        label: '유출이 의심될 때 관리자가 알릴 사람',
        text: '김보호, 02-0000-0000, privacy@example.org',
        link: 'policy-contacts',
      },
      {
        key: 'plan',
        label: '시행 중인 내부 관리계획',
        text: '버전 2(2026년 6월 1일 시행), 계획과 지금 설정이 다른 곳 0곳',
        link: 'internal-plan',
      },
      {
        key: 'trustees',
        label: '개인정보 처리를 맡긴 업체(수탁자)',
        text: '한빛호스팅',
        link: 'policy-questions',
      },
    ],
    notices: [],
    checks: [
      check(
        'breach',
        '유출이 의심될 때의 연락처',
        '개인정보 유출이 의심될 때 관리자가 알릴 사람과 그 연락처가 위와 같습니다. 유출 사고가 있었다면 정보주체에게 알리는 일과 신고를 마쳤습니다.',
        [section(14, '유출사고 대응 계획', '의심되면 바로 보호책임자에게 알립니다.')],
      ),
      check(
        'changes',
        '새로 생긴 일의 반영',
        '새 기능, 새로 받는 개인정보, 개인정보 처리를 새로 맡긴 업체가 생기지 않았습니다. 생겼다면 그 위험을 살피고 내부 관리계획을 수정해 시행했습니다.',
        [
          section(15, '위험 분석·관리', '새 기능을 만들 때 위험을 살핍니다.'),
          section(17, '수립·변경·승인', '대표자가 승인합니다.'),
        ],
      ),
      check(
        'trustees',
        '개인정보 처리를 맡긴 업체',
        '위 업체가 개인정보를 안전하게 다루는지 내부 관리계획 16번에 기재한 시기와 방법대로 교육하고 점검했으며, 그 결과를 기록으로 남겼습니다.',
        [section(16, '수탁자 관리·감독', '한 해에 한 번 점검표를 받습니다.')],
        true,
      ),
      check(
        'others',
        '계획 18번에 따로 정한 일',
        '내부 관리계획 18번에 따로 정한 일이 있으면 그 일을 지키고 있습니다. (따로 정한 일이 없으면 그대로 사실입니다.)',
        [section(18, '그 밖에 필요한 사항', '따로 정한 일이 없습니다.')],
        true,
      ),
    ],
  },
];

/** 물을 것. `last`는 확인할 것의 키로 지난 점검에서 조치하기로 한 것을 준다 */
export function planGroups(
  last: (key: string) => Core['PlanCheckLast'] | null = () => null,
): Core['PlanGroupView'][] {
  return GROUPS.map((group) => ({
    ...group,
    checks: group.checks.map((item) => ({ ...item, last: last(item.key) })),
  }));
}
