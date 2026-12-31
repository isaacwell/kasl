# 데모 사이트

KASL의 코어와 선택 모듈을 얹은 데모 사이트입니다. 새 사이트 생성기로 만든 사이트와 같은 모양(백엔드 `backend/`, 프론트 `frontend/`)에, 기능 유형마다 견본을 하나씩 두었습니다. 코어를 고치면 이 사이트로 화면과 동작을 확인하고, 사이트 개발자는 견본을 보고 자기 기능을 만듭니다.

| 견본 | 유형 | 백엔드 패키지 |
| --- | --- | --- |
| 게시물형(목록과 상세가 있는 글, 화면 이름은 "행사 안내") | `post` | `examplepost` |
| 정렬 목록형(순서를 정하는 목록) | `ordered` | `exampleordered` |
| 단일 페이지형(한 쪽짜리 내용) | `page` | `examplepage` |
| 문의 폼 | 공개 폼 | `contact` |
| 견적 요청서 만들기(비회원의 답으로 파일을 만들어 돌려주기) | 비회원 쓰기, 저장하지 않음 | `estimatesheet` |
| "이 페이지가 도움이 됐나요?"(비회원의 투표) | 비회원 쓰기, 개인정보 없음 | `helpfulvote` |
| 세미나 참가 신청(날짜·인원 항목, 정원 확인. 사이트 소개에서 연결) | 공개 폼 | `seminar` |
| 회원 글(화면의 이름은 "동호회 게시판") | 회원 모듈 | `member`, `memberpost` |
| 비회원에게 공개하는 회원 글(화면의 이름은 "회원 이야기". 사이트 소개에서 연결) | 회원 모듈, 신고 모듈 | `openpost` |
| 주문의 거래 기록 연결(화면 없음) | 판매하는 사이트 | `sampleorder` |
| 제휴사의 방문 접수(화면 없음. 다른 회사의 서버가 서명해 보내는 요청 받기) | 외부 서버가 호출하는 주소 | `partnervisit` |
| 모임방 출입 번호(화면 없음. 사이트 설정의 값, 공개 준비 단계, 예약 작업, 암호화한 열, AI 도구) | 설정으로 활성화하는 기능. `demo.club-room.enabled: true`일 때만 동작 | `clubroom` |
| 첫 화면의 최근 공지사항 | 게시판 모듈의 글 | `home` |
| 테스트용 소셜 로그인 제공자 | 테스트 소스에만 있음 | `sociallogin` |

"동호회 게시판"은 **회원이 글을 쓰는 기능**의 견본입니다. 로그인한 회원만 글을 읽고 쓰며, 목록·글 하나·글 쓰기·글 수정이 저마다 다른 화면입니다. 공지사항처럼 관리자가 관리자 화면에서 글을 쓰는 게시판은 게시판 모듈(`kasl-board`)이 맡고 이 견본과 관계가 없습니다.

"회원 이야기"는 **회원이 작성한 글을 누구나 열람하는 기능**의 견본입니다. 신고나 개인정보 노출로 숨긴 글이 공개 화면, 첫 HTML, 이미지 주소에서 모두 차단되고, 작성자는 "내가 작성한 이야기"에서 조치를 확인하고 의견을 제출합니다. 만드는 방법은 [member-writing.md](../../docs/recipes/member-writing.md#비회원에게-공개하는-회원-글)에 있습니다.

공지사항·자료실·보도자료는 게시판 모듈의 설정(`application.yaml`의 `kasl.board.boards`)만으로 만든 게시판이고 코드가 없습니다. "행사 안내"는 게시판에 없는 항목(행사 날짜, 장소)이 필요해 직접 만든 기능입니다. 제목·본문·첨부로 충분하면 게시판을 추가하고, 자기 항목이 필요하면 기능을 만듭니다.

사이트 프로젝트에서는 `./kasl new feature <기능> --type post|ordered|page`가 이 견본을 복사해 이름을 바꿉니다. 방법은 [docs/recipes/](../../docs/recipes/README.md)에 있습니다.

## 실행해 보기

KASL 저장소 루트에서 실행합니다(개발 환경 준비는 [docs/dev-setup/](../../docs/dev-setup/README.md)).

| 하려는 일 | 명령 |
| --- | --- |
| 데모를 실행해 두고 화면 보기 | `./kasl-repo demo start`, 주소는 `./kasl-repo demo status`, 멈추기 `./kasl-repo demo stop`, 데이터까지 삭제 `./kasl-repo demo reset` |
| 고치면서 보기(Ctrl+C로 끝냅니다) | `./kasl-repo demo dev` |
| 실제로 띄워 브라우저 테스트 | `./kasl-repo test e2e demo` |

데모는 개발용 실행입니다. 공개 서버에 띄우지 않습니다.

### AI 기능을 켜 보기

데모에는 AI 모듈(`kasl-ai`)이 들어 있지만 기본은 꺼 두었습니다. 꺼진 동안에는 사이트 설정의 "AI" 탭, "AI 번역 용어집"과 "AI 사용량" 메뉴, 글 작성 화면의 AI 도움, 방문자 화면의 물어보기 버튼이 모두 보이지 않습니다. 환경 변수 `KASL_AI_ENABLED`를 주고 실행하면 모두 켜집니다. 이미 실행 중이면 먼저 멈춥니다.

```bash
KASL_AI_ENABLED=true ./kasl-repo demo dev
```

Windows PowerShell에서는 `$env:KASL_AI_ENABLED = 'true'`를 먼저 실행한 뒤 `.\kasl-repo.cmd demo dev`를 실행합니다.

데모의 AI는 가짜 공급자(`fake`)입니다. 입력한 내용을 외부로 보내지 않고 정해진 답을 돌려주므로 API 키가 필요 없습니다. 방문자 화면의 물어보기는 AI를 켠 상태에서 관리자 화면의 개인정보 처리방침을 시행해야 질문을 받습니다. AI를 켜기 전에 이미 시행했으면 새 버전을 만들어 시행합니다. 처리방침 초안에 들어가는 AI 업체의 이름과 국가는 `application.yaml`의 `kasl.ai.transfer`에 적어 둔 예시이며 실제 업체가 아닙니다. 대체 텍스트 제안은 켠 뒤에도 최고관리자가 사이트 설정의 "AI" 탭에서 이미지 전송을 허용해야 사용할 수 있습니다. 실제 공급자를 연결하는 방법은 [docs/recipes/modules.md](../../docs/recipes/modules.md)의 "AI"에 있습니다.

### 판매하는 사이트로 실행해 보기

데모는 물건이나 유료 서비스를 판매하지 않는 사이트입니다. 환경 변수 `SPRING_PROFILES_ACTIVE`에 `selling`을 주고 실행하면 물건과 디지털 콘텐츠를 판매하는 사이트가 됩니다(설정은 `backend/src/main/resources/application-selling.yaml`). 이미 실행 중이면 먼저 멈춥니다.

```bash
SPRING_PROFILES_ACTIVE=selling ./kasl-repo demo dev
```

Windows PowerShell에서는 `$env:SPRING_PROFILES_ACTIVE = 'selling'`을 먼저 실행한 뒤 `.\kasl-repo.cmd demo dev`를 실행합니다.

관리자 화면에 "사업자 정보"와 "분리 보관한 거래 기록" 메뉴가 생기고, 사이트 공개 준비에 사업자 정보 단계와, 견본이 연결하지 않은 불만·분쟁 기록을 보관하라는 단계가 추가됩니다. 이용약관·개인정보 처리방침·내부 관리계획의 초안 작성 도우미도 판매에 관한 내용을 넣습니다. 사업자 정보를 저장하면 공개 화면의 푸터에 표시됩니다. 주문과 결제 기능은 없으므로 `sampleorder`의 주문 테이블과 표시·광고 기록 테이블은 비어 있습니다. 실제 사이트는 프로필로 나누지 않고 `application.yaml`에 적습니다: 판매 여부는 프론트 빌드에도 들어갑니다. 할 일은 [물건이나 유료 서비스를 판매하는 사이트](../../docs/site-guide/selling.md)에 있습니다.
