import type {
  FakeFirstHtmlOptions,
  FakePage,
  FakePageProvider,
} from '../../../../frontend/packages/kasl/styleguide/fake-first-html.ts';
import type { components } from '../src/generated/site-api.ts';

/*
 * 데모 사이트 백엔드의 `PublicPageProvider`를 흉내 낸 것. 빌드 결과를 내주는 가짜 서버(`vite preview`)가 쓴다.
 *
 * 백엔드의 제공자와 같은 주소 패턴, 같은 초기 데이터 주소, 같은 서버 본문을 만든다. 백엔드를 고치면 여기도 함께 고친다:
 * - `ExamplePostPublicPages`: `/example-posts`(목록, `page`는 언제나·`q`는 있을 때만), `/example-posts/:id`,
 *   `/example-posts/tags`(태그 목록), `/example-posts/tags/:tag`(태그별 목록, `page`는 언제나. 둘 다 noindex)
 * - `ExampleOrderedPublicPages`: `/example-ordered`
 * - `ExamplePagePublicPages`: `/example-page`
 * - 첫 화면 `/`: 팝업존과 최근 공지사항의 초기 데이터만 넘기는 제공자(섞인 페이지)
 * - `/contact`, `/seminar`: 폼 정의의 초기 데이터만 넘기는 제공자.
 * - 코어의 `PrivacyRequestPublicPages`: `/privacy-request`(기한과 보관 기간의 초기 데이터만)
 * - 코어의 `PolicyPublicPages`: `/privacy`(시행 중인 처리방침), `/privacy/:version`(이전 버전·예고 중인 버전),
 *   `/privacy/:version/comparison`(직전 버전과의 비교)
 * - 코어의 `TermsPublicPages`: `/terms`(시행 중인 이용약관), `/terms/:version`(이전 버전·예고 중인 버전),
 *   `/terms/:version/comparison`(직전 버전과의 비교). 회원 가입이나 신고 대상(댓글, 회원 글)이 있는 사이트만
 * - `OpenPostPublicPages`: `/open-posts`(가짜 API에 글이 없어 늘 빈 목록), `/open-posts/:id`(늘 404). 글이 있는 화면은 실제 서버 E2E가 확인한다
 * - 회원 모듈의 `MemberOnlyPages`: `/open-posts/new`와 `/open-posts/mine…`(데모의 `OpenPostFeature`가 등록), `/member-posts`와 글 쓰기·상세·수정(데모의 `MemberPostFeature`가 등록)
 * - 회원 모듈의 `MemberSocialCallbackPages`: `/member/social/callback/:provider`(가짜 API의 테스트용 제공자 `fake`만 HTML 템플릿, 그 밖은 404)
 * - 신고 모듈의 `CopyrightPublicPages`: `/copyright`(저작권 보호 안내, 초기 데이터는 수령인 `/api/public/copyright-agent`)
 * - 신고 모듈의 `ReportObjectionPages`: `/report-objection`(의견 제출을 설정하지 않은 상태와 같이 늘 404)
 * - 선택 모듈의 `BoardPublicPages`: `/boards/:slug`(목록: `board`·`page`는 언제나, `category`·`q`는 있을 때만, `withPaging`), `/boards/:slug/:id`
 */

// 공개 API의 응답은 백엔드의 API 명세에서 만든 타입으로 읽는다 (`./kasl-repo build`)
type Schemas = components['schemas'];
type PostSummary = Schemas['ExamplePostSummary'];
type PostDetail = Schemas['ExamplePostDetail'];
type TagCount = Schemas['TagCount'];
type TagPage = Schemas['ExamplePostTagPage'];
type OrderedItem = Schemas['ExampleOrderedView'];
type PageView = Schemas['ExamplePageView'];

const LIST_TITLE: Record<string, string> = { ko: '행사 안내', en: 'Events' };
const TAGS_TITLE: Record<string, string> = { ko: '행사 안내 태그', en: 'Event tags' };
const TAG_TITLE: Record<string, string> = { ko: '태그: ', en: 'Tag: ' };
const ORDERED_TITLE: Record<string, string> = { ko: '사업 분야', en: 'Business areas' };

/** 백엔드의 `ExamplePostEventTexts`: 행사 날짜 한 줄과 장소 한 줄. 종료일이 없거나 시작일과 같으면 날짜를 하나만 적는다 */
function eventTexts(post: PostDetail, locale: string): string[] {
  const format = (date: string) =>
    new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeZone: 'UTC' }).format(
      new Date(`${date}T00:00:00Z`),
    );
  const days = [format(post.startsOn)];
  if (post.endsOn !== null && post.endsOn !== post.startsOn) days.push(format(post.endsOn));
  return locale === 'en'
    ? [`Event dates: ${days.join(' to ')}`, `Venue: ${post.venue}`]
    : [`행사 날짜: ${days.join(' ~ ')}`, `장소: ${post.venue}`];
}

const examplePosts: FakePageProvider = {
  patterns: [
    '/example-posts',
    '/example-posts/:id',
    '/example-posts/tags',
    '/example-posts/tags/:tag',
  ],
  async page(request): Promise<FakePage | null> {
    if (request.pattern === '/example-posts') {
      const q = request.query.get('q');
      const page = String(request.pageNumber);
      const url =
        q === null || q.trim() === ''
          ? request.apiUrl('/api/public/example-posts', { page })
          : request.apiUrl('/api/public/example-posts', { page, q });
      const found = (await request.fetchApi(url)) as { items: PostSummary[] } | null;
      if (found === null) return null;
      const title = LIST_TITLE[request.locale] ?? '';
      return {
        title,
        search: q,
        body: {
          title,
          links: found.items.map((post) => ({
            href: `/example-posts/${post.id}`,
            text: post.title,
          })),
        },
        initialData: [{ url, data: found }],
      };
    }
    if (request.pattern === '/example-posts/tags') {
      const url = request.apiUrl('/api/public/example-posts/tags');
      const tags = (await request.fetchApi(url)) as TagCount[] | null;
      if (tags === null) return null;
      const title = TAGS_TITLE[request.locale] ?? '';
      return {
        title,
        body: {
          title,
          links: tags.map((tag) => ({
            href: `/example-posts/tags/${encodeURIComponent(tag.name)}`,
            text: tag.name,
          })),
        },
        initialData: [{ url, data: tags }],
      };
    }
    if (request.pattern === '/example-posts/tags/:tag') {
      const tag = request.params['tag'] ?? '';
      const url = request.apiUrl(`/api/public/example-posts/tags/${encodeURIComponent(tag)}`, {
        page: String(request.pageNumber),
      });
      const found = (await request.fetchApi(url)) as TagPage | null;
      if (found === null) return null;
      const title = `${TAG_TITLE[request.locale] ?? ''}${found.tag}`;
      return {
        title,
        paged: true,
        body: {
          title,
          links: found.posts.items.map((post) => ({
            href: `/example-posts/${String(post.id)}`,
            text: post.title,
          })),
        },
        initialData: [{ url, data: found }],
      };
    }
    const id = request.params['id'] ?? '';
    if (!/^[0-9]{1,18}$/.test(id)) return null;
    const url = request.apiUrl(`/api/public/example-posts/${id}`);
    const post = (await request.fetchApi(url)) as PostDetail | null;
    if (post === null) return null;
    return {
      title: post.title,
      body: {
        title: post.title,
        date: post.publishedAt,
        html: post.renderedHtml,
        texts: eventTexts(post, request.locale),
      },
      initialData: [{ url, data: post }],
    };
  },
};

const exampleOrdered: FakePageProvider = {
  patterns: ['/example-ordered'],
  async page(request): Promise<FakePage | null> {
    const url = request.apiUrl('/api/public/example-ordered-items');
    const items = (await request.fetchApi(url)) as OrderedItem[] | null;
    if (items === null) return null;
    const title = ORDERED_TITLE[request.locale] ?? '';
    return {
      title,
      body: {
        title,
        texts: items.map((item) =>
          item.description.trim() === '' ? item.name : `${item.name}: ${item.description}`,
        ),
      },
      initialData: [{ url, data: items }],
    };
  },
};

const examplePage: FakePageProvider = {
  patterns: ['/example-page'],
  async page(request): Promise<FakePage | null> {
    const url = request.apiUrl('/api/public/example-page');
    const page = (await request.fetchApi(url)) as PageView | null;
    if (page === null) return null;
    return {
      title: page.title,
      body: { title: page.title, html: page.renderedHtml },
      initialData: [{ url, data: page }],
    };
  },
};

/** 첫 화면: 본문은 프리렌더 파일이고, 팝업존의 공지와 공지사항 게시판의 최근 글을 초기 데이터로 넘긴다 */
const home: FakePageProvider = {
  patterns: ['/'],
  async page(request): Promise<FakePage | null> {
    const popups = request.apiUrl('/api/public/popup-zone', { placement: 'CONTENT' });
    const notices = request.apiUrl('/api/public/board-posts', {
      board: 'notice',
      page: '1',
      size: '5',
    });
    return {
      initialData: [
        { url: popups, data: await request.fetchApi(popups) },
        { url: notices, data: await request.fetchApi(notices) },
      ],
    };
  },
};

/** 공개 폼이 있는 화면: 본문은 프리렌더 파일이고, 폼 정의만 초기 데이터로 넘긴다 */
const formPage = (path: string, form: string): FakePageProvider => ({
  patterns: [path],
  async page(request): Promise<FakePage | null> {
    const url = request.apiUrl(`/api/public/forms/${form}`);
    return { initialData: [{ url, data: await request.fetchApi(url) }] };
  },
});

const contact = formPage('/contact', 'contact');
const seminar = formPage('/seminar', 'seminar');

/** 코어의 개인정보 요구 화면(`PrivacyRequestPublicPages`): 본문은 프리렌더 파일이고, 기한과 보관 기간만 초기 데이터로 넘긴다 */
const privacyRequest: FakePageProvider = {
  patterns: ['/privacy-request'],
  async page(request): Promise<FakePage | null> {
    const url = request.apiUrl('/api/public/privacy-requests/profile');
    return { initialData: [{ url, data: await request.fetchApi(url) }] };
  },
};

type PolicyView = Schemas['PublicPolicyView'];
type PolicyVersionView = Schemas['PublicPolicyVersionView'];
type PolicyComparisonView = Schemas['PublicPolicyComparisonView'];

/** 한 자리 수 뒤의 "과"·"와" (2, 4, 5, 9는 받침이 없다) */
const wa = (value: number) => ([2, 4, 5, 9].includes(value % 10) ? '와' : '과');

/** 비교 화면의 첫 HTML 안내 (`*.public.comparison-text`) */
const COMPARISON_TEXT = {
  ko: '아래 두 버전의 본문이 어떻게 다른지 표로 비교합니다. 표가 표시되지 않으면 두 버전을 각각 열어 확인해 주세요.',
  en: 'A table compares the text of the two versions below. If you cannot see the table, please open each version.',
};

/** 버전마다 공개하는 문서의 첫 HTML 문구 */
interface PolicyTexts {
  title: string;
  titleOf: (name: string) => string;
  version: (version: number) => string;
  upcoming: (version: number) => string;
  upcomingLink: (version: number, date: string) => string;
  comparison: (version: number, previous: number) => string;
  previousLink: (version: number, from: string, to: string) => string;
  /** 시행한 버전이 없을 때 */
  preparing: string;
}

/** 문구 (`messages/kasl/policy.properties`의 `kasl.policy.public.*`) */
const POLICY: Record<'ko' | 'en', PolicyTexts> = {
  ko: {
    title: '개인정보 처리방침',
    titleOf: (name: string) => `${name} 개인정보 처리방침`,
    version: (version: number) => `개인정보 처리방침 (제${version}판)`,
    upcoming: (version: number) => `개인정보 처리방침 (제${version}판, 시행 예정)`,
    upcomingLink: (version: number, date: string) => `시행 예정인 제${version}판 (${date} 시행)`,
    comparison: (version: number, previous: number) =>
      `개인정보 처리방침 제${version}판과 제${previous}판의 비교`,
    previousLink: (version: number, from: string, to: string) =>
      `이전 제${version}판 (${from} ~ ${to})`,
    preparing:
      '개인정보 처리방침을 준비하고 있습니다. 개인정보 처리에 관해 궁금한 점은 이 사이트에 문의해 주세요.',
  },
  en: {
    title: 'Privacy Policy',
    titleOf: (name: string) => `Privacy Policy of ${name}`,
    version: (version: number) => `Privacy Policy (version ${version})`,
    upcoming: (version: number) => `Privacy Policy (version ${version}, upcoming)`,
    upcomingLink: (version: number, date: string) =>
      `Upcoming version ${version} (effective ${date})`,
    comparison: (version: number, previous: number) =>
      `Privacy Policy: version ${version} compared with version ${previous}`,
    previousLink: (version: number, from: string, to: string) =>
      `Previous version ${version} (${from} to ${to})`,
    preparing:
      'The privacy policy is being prepared. For questions about how your personal information is handled, please contact this site.',
  },
};

/** 문구 (`messages/kasl/terms.properties`의 `kasl.terms.public.*`) */
const TERMS: Record<'ko' | 'en', PolicyTexts> = {
  ko: {
    title: '이용약관',
    titleOf: (name: string) => `${name} 이용약관`,
    version: (version: number) => `이용약관 버전 ${version}`,
    upcoming: (version: number) => `시행 예정인 이용약관(버전 ${version})`,
    upcomingLink: (version: number, date: string) =>
      `시행 예정인 약관 보기: 버전 ${version} (${date} 시행)`,
    comparison: (version: number, previous: number) =>
      `이용약관 버전 ${version}${wa(version)} 버전 ${previous}의 비교`,
    previousLink: (version: number, from: string, to: string) =>
      `이전 버전 ${version} (${from} ~ ${to})`,
    preparing: '이용약관을 준비하고 있습니다.',
  },
  en: {
    title: 'Terms of Use',
    titleOf: (name: string) => `Terms of Use of ${name}`,
    version: (version: number) => `Terms of Use version ${version}`,
    upcoming: (version: number) => `Upcoming Terms of Use (version ${version})`,
    upcomingLink: (version: number, date: string) =>
      `See the upcoming terms: version ${version} (effective ${date})`,
    comparison: (version: number, previous: number) =>
      `Terms of Use: version ${version} compared with version ${previous}`,
    previousLink: (version: number, from: string, to: string) =>
      `Previous version ${version} (${from} to ${to})`,
    preparing: 'The terms of use are being prepared.',
  },
};

/** 한국 시간의 날짜 (`KstTime.toDate`) */
const kstDate = (value: string) =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date(value));

/**
 * 코어의 버전마다 공개하는 문서의 제공자 (`VersionedPolicyPages`). 시행한 버전이 없으면 "준비 중", 없는 버전이면 404다.
 * `current`는 API의 응답에서 시행 중인 버전을 꺼낸다(없으면 null).
 */
const versionedPolicy = (
  path: string,
  apiPath: string,
  texts: Record<'ko' | 'en', PolicyTexts>,
  current: (data: unknown) => PolicyView | null,
): FakePageProvider => ({
  patterns: [path, `${path}/:version`, `${path}/:version/comparison`],
  async page(request): Promise<FakePage | null> {
    const text = request.locale === 'en' ? texts.en : texts.ko;
    if (request.pattern === path) {
      const url = request.apiUrl(apiPath);
      const data = await request.fetchApi(url);
      const view = current(data);
      // 아직 시행한 버전이 없으면 404가 아니라 "준비 중"이다(가짜 서버는 noindex를 따라 하지 않는다)
      if (view === null) {
        return {
          title: text.title,
          body: {
            title: text.title,
            texts: [text.preparing],
          },
          ...(data === null ? {} : { initialData: [{ url, data }] }),
        };
      }
      // 그 버전을 만들 때의 처리자 이름을 제목에 붙인다(`*.public.title-of`)
      const title = view.processorName === null ? text.title : text.titleOf(view.processorName);
      return {
        title,
        body: {
          title,
          date: view.effectiveFrom,
          html: view.renderedHtml,
          links: [
            ...(view.upcoming === null
              ? []
              : [
                  {
                    href: `${path}/${view.upcoming.version}`,
                    text: text.upcomingLink(
                      view.upcoming.version,
                      kstDate(view.upcoming.effectiveFrom),
                    ),
                  },
                ]),
            ...view.previousVersions.map((period) => ({
              href: `${path}/${period.version}`,
              text: text.previousLink(
                period.version,
                kstDate(period.effectiveFrom),
                kstDate(period.effectiveTo),
              ),
            })),
          ],
        },
        initialData: [{ url, data }],
      };
    }
    const version = request.params['version'] ?? '';
    if (!/^[0-9]{1,9}$/.test(version)) return null;
    if (request.pattern.endsWith('/comparison')) {
      const comparisonUrl = request.apiUrl(`${apiPath}/versions/${Number(version)}/comparison`);
      const view = (await request.fetchApi(comparisonUrl)) as PolicyComparisonView | null;
      if (view === null) return null;
      const { previous, target } = view;
      const title = text.comparison(target.version, previous.version);
      return {
        title,
        body: {
          title,
          texts: [request.locale === 'en' ? COMPARISON_TEXT.en : COMPARISON_TEXT.ko],
          links: [
            { href: `${path}/${previous.version}`, text: text.version(previous.version) },
            {
              href: `${path}/${target.version}`,
              text: (target.status === 'SCHEDULED' ? text.upcoming : text.version)(target.version),
            },
            { href: path, text: text.title },
          ],
        },
        initialData: [{ url: comparisonUrl, data: view }],
      };
    }
    const url = request.apiUrl(`${apiPath}/versions/${Number(version)}`);
    const view = (await request.fetchApi(url)) as PolicyVersionView | null;
    if (view === null) return null;
    const title =
      view.status === 'SCHEDULED' ? text.upcoming(view.version) : text.version(view.version);
    return {
      title,
      body: {
        title,
        date: view.effectiveFrom,
        html: view.renderedHtml,
        links: [{ href: path, text: text.title }],
      },
      initialData: [{ url, data: view }],
    };
  },
});

/** 코어의 처리방침 제공자 (`PolicyPublicPages`) */
const privacy = versionedPolicy(
  '/privacy',
  '/api/public/privacy-policy',
  POLICY,
  (data) => data as PolicyView | null,
);

/** 코어의 이용약관 제공자 (`TermsPublicPages`). 응답은 시행 중인 버전을 `current`에 담는다 */
const terms = versionedPolicy(
  '/terms',
  '/api/public/terms',
  TERMS,
  (data) => (data as { current: PolicyView | null } | null)?.current ?? null,
);

/**
 * 코어의 아동용 개인정보 안내 제공자 (`ChildPrivacyPublicPages`). 만 14세 미만 가입을 켜지 않았으면(가짜 API의 404) 404,
 * 켰지만 시행한 버전이 없으면 "준비 중"과 처리방침 링크다.
 */
const childPrivacy: FakePageProvider = {
  patterns: ['/privacy/children'],
  async page(request): Promise<FakePage | null> {
    const en = request.locale === 'en';
    const title = en ? 'Privacy Notice for Children' : '아동용 개인정보 안내';
    const policy = en ? POLICY.en.title : POLICY.ko.title;
    const url = request.apiUrl('/api/public/child-privacy');
    const view = (await request.fetchApi(url)) as {
      current: { version: number; effectiveFrom: string; renderedHtml: string } | null;
    } | null;
    if (view === null) return null;
    const links = [{ href: '/privacy', text: policy }];
    return {
      title,
      body:
        view.current === null
          ? {
              title,
              texts: [
                en
                  ? 'The privacy notice for children is being prepared. Please see the privacy policy for now.'
                  : '아동용 개인정보 안내를 준비하고 있습니다. 지금은 개인정보 처리방침을 보세요.',
              ],
              links,
            }
          : { title, date: view.current.effectiveFrom, html: view.current.renderedHtml, links },
      initialData: [{ url, data: view }],
    };
  },
};

/** `kasl-moderation.properties`의 `kasl.copyright.public.*` */
const COPYRIGHT = {
  ko: {
    title: '저작권 보호 안내',
    intro:
      '이 홈페이지에 올라온 글이 자신의 저작권 등을 침해한다고 생각하면, 아래 수령인에게 복제·전송의 중단을 요청할 수 있습니다(저작권법 제103조 제1항).',
    agent: '복제·전송의 중단·재개 요청을 받는 사람(수령인, 저작권법 제103조 제4항)',
    name: '성명·소속: ',
    phone: '전화번호: ',
    fax: '팩스번호: ',
    faxNone: (reason: string) => `팩스번호: 없음(${reason})`,
    email: '이메일: ',
    address: '우편물을 받을 주소: ',
    preparing: '수령인 정보를 준비하고 있습니다.',
    takedown:
      '중단을 요청하려면 복제·전송 중단 요청서(저작권법 시행규칙 별지 제40호서식)에 권리자임을 소명하는 자료와 본인임을 확인할 수 있는 자료를 붙여 수령인에게 보내 주세요(저작권법 시행령 제40조). 요청을 받으면 바로 중단하고 요청하신 분과 글을 등록한 분에게 알립니다(저작권법 제103조 제2항).',
    resume: (days: number) =>
      `글을 등록한 분은 중단 통보를 받은 날부터 ${days}일 안에 복제·전송 재개 요청서(「저작권법 시행규칙」 별지 제43호서식)에 정당한 권리가 있음을 소명하는 자료를 붙여 재개를 요청할 수 있습니다(저작권법 제103조 제3항, 같은 법 시행령 제42조).`,
    warning:
      '정당한 권리 없이 복제·전송의 중단이나 재개를 요구하면 그로 인한 손해를 배상해야 합니다(저작권법 제103조 제6항).',
  },
  en: {
    title: 'Copyright protection',
    intro:
      'If you believe a post on this website infringes your copyright or other rights, you can ask the agent below to stop its reproduction and transmission (Copyright Act Art. 103(1)).',
    agent: 'Agent who receives takedown and resume requests (Copyright Act Art. 103(4))',
    name: 'Name and department: ',
    phone: 'Phone: ',
    fax: 'Fax: ',
    faxNone: (reason: string) => `Fax: none (${reason})`,
    email: 'Email: ',
    address: 'Postal address: ',
    preparing: 'The agent information is being prepared.',
    takedown:
      'To request a takedown, send the takedown request form (Copyright Act Enforcement Rule Form 40) to the agent with materials showing your rights and your identity (Enforcement Decree Art. 40). We stop it at once and notify you and the poster (Copyright Act Art. 103(2)).',
    resume: (days: number) =>
      `The poster may ask to resume within ${days} days of the notice with the resume request form (Form 43) and materials showing a legitimate right (Copyright Act Art. 103(3), Enforcement Decree Art. 42).`,
    warning:
      'Anyone who requests a takedown or resumption without a legitimate right must compensate for the resulting damage (Copyright Act Art. 103(6)).',
  },
};

/**
 * 신고 모듈의 저작권 보호 안내 제공자 (`CopyrightPublicPages`). 수령인을 다 적지 않았으면 "준비 중"이다
 * (가짜 서버는 noindex를 따라 하지 않는다)
 */
const copyright: FakePageProvider = {
  patterns: ['/copyright'],
  async page(request): Promise<FakePage | null> {
    const text = request.locale === 'en' ? COPYRIGHT.en : COPYRIGHT.ko;
    const url = request.apiUrl('/api/public/copyright-agent');
    const agent = (await request.fetchApi(url)) as Schemas['CopyrightAgentView'] | null;
    if (agent === null) return null;
    const value = (shown: string | null) => shown ?? '';
    const agentTexts = agent.configured
      ? [
          text.agent,
          text.name +
            value(agent.name) +
            (agent.department === null ? '' : ` (${agent.department})`),
          text.phone + value(agent.phone),
          agent.fax === null ? text.faxNone(value(agent.faxNoneReason)) : text.fax + agent.fax,
          text.email + value(agent.email),
          text.address + value(agent.address),
        ]
      : [text.preparing];
    return {
      title: text.title,
      body: {
        title: text.title,
        texts: [
          text.intro,
          ...agentTexts,
          text.takedown,
          text.resume(agent.resumeRequestDays),
          text.warning,
        ],
      },
      initialData: [{ url, data: agent }],
    };
  },
};

type BoardInfo = Schemas['BoardView'];
type BoardPost = Schemas['BoardPostDetail'];

/** 기본 게시판의 제공자 (`BoardPublicPages`). 없는 게시판·없는 글·다른 게시판의 주소는 404다 */
const boards: FakePageProvider = {
  patterns: ['/boards/:slug', '/boards/:slug/:id'],
  async page(request): Promise<FakePage | null> {
    const slug = request.params['slug'] ?? '';
    if (request.pattern === '/boards/:slug') {
      const boardUrl = request.apiUrl(`/api/public/boards/${slug}`);
      const board = (await request.fetchApi(boardUrl)) as BoardInfo | null;
      if (board === null) return null;
      const category = request.query.get('category') ?? '';
      const q = request.query.get('q');
      const query: Record<string, string> = { board: slug, page: String(request.pageNumber) };
      if (/^[0-9]{1,18}$/.test(category)) query['category'] = String(Number(category));
      if (q !== null && q.trim() !== '') query['q'] = q;
      const postsUrl = request.apiUrl('/api/public/board-posts', query);
      const found = (await request.fetchApi(postsUrl)) as { items: BoardPost[] } | null;
      if (found === null) return null;
      return {
        title: board.name,
        search: q,
        paged: true,
        body: {
          title: board.name,
          titleLang: board.nameLocale,
          texts: board.description === '' ? [] : [board.description],
          links: found.items.map((post) => ({
            href: `/boards/${slug}/${post.id}`,
            text: post.title,
          })),
        },
        initialData: [
          { url: postsUrl, data: found },
          { url: boardUrl, data: board },
        ],
      };
    }
    const id = request.params['id'] ?? '';
    if (!/^[0-9]{1,18}$/.test(id)) return null;
    const url = request.apiUrl(`/api/public/board-posts/${Number(id)}`);
    const post = (await request.fetchApi(url)) as BoardPost | null;
    if (post === null || post.board.slug !== slug) return null;
    return {
      title: post.title,
      body: { title: post.title, date: post.publishedAt, html: post.renderedHtml },
      initialData: [{ url, data: post }],
    };
  },
};

/** 조치에 대한 의견 제출(`ReportObjectionPages`). 관리자가 의견을 받는 방법을 설정하지 않은 기본 상태와 같이 늘 404다 */
const reportObjection: FakePageProvider = {
  patterns: ['/report-objection'],
  page: () => Promise.resolve(null),
};

/** 비회원에게 공개하는 회원 글의 견본. 화면의 조회와 같은 주소로 빈 목록을 넣는다 */
const openPosts: FakePageProvider = {
  patterns: ['/open-posts', '/open-posts/:id'],
  page: (request) => {
    if (request.pattern !== '/open-posts') return Promise.resolve(null);
    const empty: Schemas['PageResponseOpenPostItem'] = {
      items: [],
      page: request.pageNumber,
      size: 20,
      totalItems: 0,
      totalPages: 0,
    };
    const url = request.apiUrl('/api/public/open-posts', { page: String(request.pageNumber) });
    return Promise.resolve({ initialData: [{ url, data: empty }] });
  },
};

/**
 * 회원만 보는 화면 (`MemberOnlyPages`): 내용도 초기 데이터도 없는 HTML 템플릿이다.
 * 글이 있는지 없는지도 여기서는 답하지 않는다(없는 글의 주소도 같은 HTML 템플릿). 제목은 라우트 목록의 것을 쓴다.
 */
const memberOnly: FakePageProvider = {
  patterns: [
    '/member-posts',
    '/member-posts/new',
    '/member-posts/:id',
    '/member-posts/:id/edit',
    '/open-posts/new',
    '/open-posts/mine',
    '/open-posts/mine/:id',
    '/open-posts/mine/:id/edit',
  ],
  page: () => Promise.resolve({}),
};

/**
 * 소셜 제공자가 돌려보내는 화면 (회원 모듈의 `MemberSocialCallbackPages`).
 * 등록된 제공자의 이름이면 내용 없는 HTML 템플릿, 아니면 404다. 실제 데모 백엔드에는 제공자가 없어 언제나 404이고,
 * 가짜 서버는 가짜 API의 테스트용 제공자(`fake`, `fake-member-more.ts`의 `FAKE_SOCIAL`)만 등록된 것으로 본다.
 */
const socialCallback: FakePageProvider = {
  patterns: ['/member/social/callback/:provider'],
  page: (request) => Promise.resolve(request.params['provider'] === 'fake' ? {} : null),
};

export const demoPageProviders: FakePageProvider[] = [
  home,
  memberOnly,
  openPosts,
  socialCallback,
  contact,
  seminar,
  privacyRequest,
  privacy,
  childPrivacy,
  terms,
  copyright,
  reportObjection,
  boards,
  examplePosts,
  exampleOrdered,
  examplePage,
];

/**
 * 모든 공개 페이지의 첫 HTML에 싣는 초기 데이터 (`LayoutDataProvider`): 방문자 AI의 상태 (`AiVisitorLayoutData`).
 * 실제 서버는 사이트가 방문자 AI를 켠 경우에만 싣는다(끄기 스위치로 멈춘 동안에도 `available: false`로 싣는다).
 * 가짜 서버는 설정을 따로 알 수 없어 지금 쓸 수 있을 때만 싣는다: 화면에 보이는 것은 같다(버튼 없음, API 호출 없음).
 */
export const demoLayoutData: NonNullable<FakeFirstHtmlOptions['layoutData']> = async (request) => {
  const url = request.apiUrl('/api/public/ai/status');
  const status = (await request.fetchApi(url)) as Schemas['VisitorStatus'] | null;
  return status?.available === true ? [{ url, data: status }] : [];
};
