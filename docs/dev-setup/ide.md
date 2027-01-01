# IDE 설정

STS(이클립스)와 VS Code가 빌드와 같은 규칙을 사용하도록 맞추는 방법입니다. OS 문서([linux.md](linux.md), [macos.md](macos.md), [windows.md](windows.md))로 개발 환경 준비(첫 빌드와 프론트 의존성 설치까지)를 마친 뒤에 확인합니다. OS와 관계없습니다(Windows에서 주의할 것은 끝 절).

포맷의 기준은 저장소의 설정 파일이고, IDE는 그것을 따르게 하는 도구일 뿐입니다. 최종 확인은 빌드의 `spotlessCheck`와 프론트의 `prettier --check`가 합니다. 커밋 전에는 `./kasl-repo format`(백엔드 `./gradlew spotlessApply`, 프론트 `npm run format`)으로 맞춥니다([daily-work.md](daily-work.md#커밋하기-전에)).

> 저장소가 IDE에 주는 설정은 셋입니다: 루트의 `.editorconfig`(줄 끝, 들여쓰기, 줄 길이), VS Code의 권장 확장(`.vscode/extensions.json`)과 포맷 설정(`.vscode/settings.json`). 이클립스의 프로젝트 파일(`.project`, `.settings/`)은 커밋하지 않습니다. 아래의 메뉴 경로와 설정은 이클립스와 각 확장의 일반적인 경로·공개 설정을 저장소 설정 파일에 맞춰 선택한 것이며, **이 저장소로 직접 확인하지 않았습니다.**

IntelliJ IDEA는 직접 열어 확인하지 않았습니다(IntelliJ가 받는 Gradle 소스 압축 파일은 의존성 검증에서 제외했습니다). 쓴다면 포맷은 `./kasl-repo format`으로 맞추고, Error Prone·NullAway가 IDE에서 실행되지 않으므로 `./kasl-repo build backend`로 확인합니다.

데모 백엔드를 IDE에서 실행하거나 디버그하는 법은 [build-and-run.md](build-and-run.md#ide에서-백엔드를-실행할-때)에 있습니다.

## STS(이클립스)

### 저장소를 Gradle 프로젝트로 가져오기

1. Java 25를 다루는 버전의 STS(또는 Eclipse IDE for Java Developers)를 설치합니다. 2025-09(4.37) 뒤에 출시된 이클립스 버전(2025-12 이후)과 그 위의 STS는 Java 25를 기본으로 다룰 것으로 보지만 확인하지 않았습니다. 사용하는 버전의 릴리스 노트로 확인합니다. 이클립스 2025-09(4.37)는 Java 25 출시 직전에 나와 Marketplace의 "Java 25 Support" 추가 기능을 추가해야 Java 25를 다룹니다.
2. Window › Preferences › Java › Installed JREs에서 JDK 25를 추가하고 기본으로 선택합니다.
3. File › Import › Gradle › Existing Gradle Project에서 저장소 루트를 선택합니다. Buildship(STS에 든 Gradle 연동 기능)이 `settings.gradle.kts`를 읽어 모듈들을 엽니다. 이때 받는 소스와, Gradle에 든 Groovy 모듈의 설명 파일(`groovy-*.module`·`.pom`)은 빌드에 사용하지 않으므로 의존성 검증(`gradle/verification-metadata.xml`의 `trusted-artifacts`)에서 제외했습니다. `groovy-bom`은 빌드도 받으므로 제외하지 않고 체크섬으로 검증합니다. Gradle을 올린 뒤 가져오기가 `groovy-bom-<버전>`에서 "Dependency verification failed"로 중단되면 [그 두 파일의 체크섬을 넣습니다](daily-work.md#gradle을-올릴-때-groovy-bom의-체크섬). 다른 파일에서 중단되면 그 파일이 빌드에 사용되는지 먼저 확인합니다. 사용되면 체크섬을 넣고, 사용되지 않을 때만 `trusted-artifacts`에 추가합니다.
4. 빌드와 포맷은 Gradle Tasks 보기나 터미널에서 `./gradlew build`, `./gradlew spotlessApply`로 실행합니다.

> **팁: Project Explorer로 확인합니다.** 이클립스는 Gradle 모듈마다 프로젝트를 하나씩 만들어, 가져오면 `kasl`(저장소 루트)과 모듈이 나란히 늘어섭니다. Window › Show View › Project Explorer를 열고 보기 메뉴(⋮)에서 Projects Presentation › Hierarchical을 선택하면 `kasl` 아래에 폴더 구조대로 묶입니다. Package Explorer에는 이 계층 보기가 없습니다. `kasl` 하나만 표시되면 가져오기가 중간에 실패한 것이니 Problems 보기나 Gradle 오류를 확인합니다.

> **팁: 명령은 Terminal 뷰에서 실행합니다.** Project Explorer에서 `kasl`을 오른쪽 클릭하고 Show in Local Terminal › Terminal을 선택하면 저장소 루트에서 터미널이 열려 `./kasl-repo help`를 바로 사용할 수 있습니다(Window › Show View › Other… › Terminal › Terminal로도 엽니다). macOS에서 `java`나 `node`를 찾지 못하면 셸 설정을 읽지 않은 것일 수 있으니 `zsh -l`을 입력한 뒤 다시 합니다. `./kasl-repo demo start`나 전체 빌드처럼 오래 걸리는 명령은 OS의 터미널에서 실행하면 STS를 다시 시작해도 끊기지 않습니다.
>
> Gradle Tasks 뷰는 모듈 하나의 테스트만 실행할 때 편합니다(예: `kasl-core` › `verification` › `test`). 이 뷰에서 `demo-site`, `kasl-core` 등은 모듈이고, `application`, `build`, `verification` 등은 폴더가 아니라 작업을 종류별로 묶은 이름입니다. `kasl-gradle-plugin`은 별도의 빌드(포함 빌드)라 `kasl` 밖에 표시됩니다.

`gradle.properties`에서 JDK 자동 다운로드를 비활성화해 두었으므로 IDE가 사용하는 Gradle도 PC에 설치된 JDK 25를 찾아야 합니다. Gradle 데몬의 JVM은 `gradle/gradle-daemon-jvm.properties`(`toolchainVersion=25`)가 정하고 이 파일이 IDE의 Gradle JVM 설정보다 우선합니다. 시작할 때 "Cannot find a Java installation on your machine (…) matching: {languageVersion=25, …}. Toolchain auto-provisioning is not enabled."로 중단되면 `JAVA_HOME`을 JDK 25로 두거나 `~/.gradle/gradle.properties`에 `org.gradle.java.installations.paths=<JDK 25 폴더>`를 지정합니다.

출처: [eclipse-dev: Java 25 지원 안내](https://www.eclipse.org/lists/eclipse-dev/msg12441.html), [Marketplace: Java 25 Support for Eclipse 2025-09](https://marketplace.eclipse.org/content/java-25-support-eclipse-2025-09-437)

### 포맷 프로필

빌드(Spotless)가 사용하는 이클립스 포매터 프로필을 STS에서도 사용합니다.

```
backend/gradle-plugin/src/main/resources/kasl/eclipse-formatter.xml
```

빌드할 때 같은 파일을 루트의 `build/kasl/eclipse-formatter.xml`로도 꺼내 둡니다.

Window › Preferences › Java › Code Style › Formatter에서 Import…로 위 파일을 선택하면 프로필 `kasl`이 생깁니다. 이것을 선택하고 Apply합니다.

| 프로필의 값 | 설정 |
| --- | --- |
| 들여쓰기 | 공백 4칸 |
| 줄 길이(코드, 주석) | 120자 |
| 빌드가 더 하는 일 | 사용하지 않는 import 삭제, 줄 끝 공백 삭제, 끝 줄바꿈 |

- 원하면 Java › Editor › Save Actions에서 저장할 때 포맷하기와 import 정리를 활성화합니다(선택).
- `*.gradle.kts` 파일의 포맷은 빌드에서 ktlint가 보며(루트 `.editorconfig`를 읽습니다), 이클립스 프로필과는 관계가 없습니다.
- 이클립스는 `.editorconfig`를 기본으로 읽지 않습니다. 줄 끝과 끝 줄바꿈은 빌드의 포맷 검사가 맞추므로 플러그인 없이 사용해도 됩니다.
- 포매터 버전 차이로 IDE와 Spotless의 결과가 조금 다를 수 있습니다(실제 차이를 확인한 것은 아닙니다). 커밋 전에는 `./kasl-repo format`으로 맞춥니다.

### 문구 사전(.properties)의 인코딩

백엔드 문구 사전(`src/main/resources/messages/*.properties`)은 한글을 글자 그대로 작성한 UTF-8 파일이고 코어가 UTF-8로 읽습니다. 이클립스는 `.properties`를 ISO-8859-1로 여는 것이 기본이라, 그대로 두면 한글이 깨져 보이고 저장할 때 깨진 바이트나 `\uXXXX` 이스케이프로 변경됩니다.

1. Window › Preferences › General › Content Types에서 Text › Java Properties File을 선택합니다.
2. 아래의 Default encoding에 `UTF-8`을 입력하고 Update를 누른 뒤 Apply합니다.
3. 같은 곳의 General › Workspace에서 Text file encoding도 `UTF-8`로 둡니다(다른 파일의 기본값).

이미 열어 둔 편집기는 닫았다가 다시 엽니다. 잘못 저장된 파일은 빌드의 `checkKaslMessages`가 파일과 줄 번호로 알리며 실패합니다(올바르지 않은 UTF-8, BOM, `\uXXXX` 이스케이프).

### IDE에서 깨끗해도 빌드는 실패할 수 있습니다

STS는 자체 컴파일러(ECJ)를 사용합니다. Error Prone과 NullAway는 javac 플러그인이라 **ECJ에서 실행되지 않습니다.** javac의 `-Xlint:all -Werror` 기준 경고도 ECJ의 경고와 같지 않습니다. 그래서 IDE에 오류 표시가 없어도 `./gradlew build`가 실패할 수 있습니다. 커밋 전에 `./kasl-repo build`로 확인합니다.

이클립스에도 자체 null 분석 기능이 있어 Preferences › Java › Compiler › Errors/Warnings의 Null analysis에서 JSpecify 애너테이션을 지정할 수 있지만, 이 저장소에 맞춰 설정해 본 적은 없습니다.

### null 규칙과 코드 규칙

- **null**: 모든 패키지의 `package-info.java`에 `@NullMarked`를 둡니다. null일 수 있는 곳에만 `@Nullable`(JSpecify)을 붙입니다. NullAway는 `@NullMarked`가 붙은 패키지만 검사하므로, 새 패키지를 만들면 `package-info.java`를 함께 만듭니다.

  ```java
  @NullMarked
  package dev.isaacwell.kasl.files;

  import org.jspecify.annotations.NullMarked;
  ```

- **Lombok을 사용하지 않습니다.** DTO는 record로, 엔티티의 getter와 생성자는 직접 작성합니다. IDE에 Lombok 플러그인을 설치할 필요가 없습니다.
- **패키지**: `dev.isaacwell.kasl.<영역>`이 공개 API, `dev.isaacwell.kasl.<영역>.internal`은 내부입니다. 사이트 코드는 내부 패키지를 사용하지 않습니다(ArchUnit 테스트가 검사합니다).
- **경고**: 경고도 오류입니다. 억누르지 않고 없앱니다.

## VS Code

### 확장

저장소 루트를 VS Code로 엽니다. 저장소의 `.vscode/extensions.json`에 권장 확장이 기재되어 있어, 처음 열면 VS Code가 설치할지 묻습니다(확장 보기에서 "@recommended"로도 확인합니다).

| 확장 (ID) | 쓰임 | 읽는 저장소 설정 |
| --- | --- | --- |
| EditorConfig (`editorconfig.editorconfig`) | 줄 끝, 들여쓰기 | 루트 `.editorconfig`, `frontend/.editorconfig` |
| Prettier (`esbenp.prettier-vscode`) | 포맷 | `frontend/prettier.config.js` |
| ESLint (`dbaeumer.vscode-eslint`) | 코드 규칙 | `frontend/eslint.config.js` |
| Stylelint (`stylelint.vscode-stylelint`) | CSS 검사 | `frontend/stylelint.config.js` |
| Tailwind CSS IntelliSense (`bradlc.vscode-tailwindcss`) | 클래스 자동 완성 | 없음 |
| Playwright Test (`ms-playwright.playwright`) | E2E 실행과 디버그 | 각 패키지의 `playwright.config.ts` |

- 확장은 `frontend/node_modules`에 설치된 eslint, prettier, stylelint를 사용하므로 `./kasl-repo build frontend`를 한 번 실행해 프론트 의존성을 먼저 설치해 둡니다.
- 설정의 원본은 `@isaacwell/kasl-config` 패키지(`frontend/packages/kasl-config`)의 `config/eslint.js`, `config/prettier.js`, `config/stylelint.js`, `tsconfig.base.json`이고, 코어와 사이트가 이 파일을 함께 사용합니다.

| 설정 파일 | 값 |
| --- | --- |
| Prettier (`config/prettier.js`) | 공백 2칸, 줄 길이 100, 작은따옴표, 세미콜론, 끝 쉼표 `all`, Tailwind 클래스 정렬(`prettier-plugin-tailwindcss`) |
| `frontend/.editorconfig` | UTF-8, LF, 끝 줄바꿈, 줄 끝 공백 삭제, 공백 2칸, 줄 길이 100 |
| 루트 `.editorconfig` (`frontend/` 밖) | UTF-8, LF, 끝 줄바꿈, 줄 끝 공백 삭제. Java는 공백 4칸·120자, Kotlin(`*.gradle.kts`)은 공백 4칸, TS·JS·JSON·CSS는 공백 2칸·100자, YAML은 공백 2칸. 배치 파일(`.cmd`, `.bat`)은 CRLF |

### 백엔드도 VS Code에서 볼 때 (선택)

Extension Pack for Java(`vscjava.vscode-java-pack`)는 권장 확장에 추가하지 않았습니다. 설치하면 JDK를 찾고, 저장소의 Gradle 프로젝트를 가져와 코드를 수정할 때마다 스스로 컴파일하기 때문입니다. 프론트만 수정하면 필요하지 않습니다.

백엔드를 확인하려면 직접 설치합니다. 저장소를 처음 열 때 Java 프로젝트를 가져올지 물으면 허용합니다.

- **Java(JDK)를 설치하라는 안내가 표시될 때**: OS 문서의 2절에서 JDK 25를 이미 설치했으면 다시 설치하지 않습니다. VS Code가 그 JDK를 찾지 못한 것입니다.
  1. VS Code를 완전히 종료하고, `java -version`이 25를 찍는 새 터미널에서 저장소 루트로 가 `code .`로 엽니다. SDKMAN!으로 설치한 JDK는 셸의 `JAVA_HOME`과 `PATH`로 찾는데, 아이콘으로 연 VS Code에는 그 값이 없을 수 있습니다(macOS에서 `code` 명령이 없으면 명령 팔레트의 "Shell Command: Install 'code' command in PATH"로 먼저 만듭니다).
  2. 그래도 표시되면 사용자 설정(저장소의 `.vscode/settings.json`이 아닙니다)의 `java.jdt.ls.java.home`에 JDK 폴더의 전체 경로를 지정합니다. SDKMAN!이면 `<홈 폴더>/.sdkman/candidates/java/current`입니다.
- **수정할 때마다 컴파일하지 않게 하려면**: 사용자 설정에 `"java.autobuild.enabled": false`를 둡니다. 그 대신 IDE의 오류 표시가 늦을 수 있습니다.

### 저장소의 포맷 설정

`.vscode/settings.json`에는 포맷에 필요한 값과, Java 확장이 묻지 않고 프로젝트를 가져오지 않게 하는 값만 있습니다.

| 값 | 뜻 |
| --- | --- |
| `files.eol` | 새 파일의 줄 끝을 LF로 |
| TS·JS·JSON·CSS의 `editor.defaultFormatter` | 포맷 명령이 Prettier 확장을 사용하게 |
| `eslint.workingDirectories` (`auto`) | 열린 파일에서 가장 가까운 설정 파일이 있는 폴더를 ESLint의 작업 폴더로 |
| `java.project.importOnFirstTimeStartup`, `java.configuration.updateBuildConfiguration` (`interactive`) | Java 확장이 처음 열 때와 빌드 파일이 변경될 때 프로젝트를 가져올지 먼저 묻게 |
| `java.format.settings.url`, `java.format.settings.profile` | Red Hat의 Java 확장이 이클립스 포매터 프로필(`kasl`)을 읽게. 이 경우에도 Error Prone·NullAway는 IDE에서 실행되지 않으므로 `./kasl-repo build backend`로 확인합니다 |

저장할 때 포맷하기(`editor.formatOnSave`)와 ESLint 자동 수정(`source.fixAll.eslint`)은 개인의 선택이라 저장소에 두지 않습니다. 활성화하려면 사용자 설정이나 작업 공간 밖의 설정에 둡니다. 저장소의 `.vscode/settings.json`을 수정하면 커밋에 들어가므로 개인 설정은 추가하지 않습니다.

## Windows에서

- 저장소를 Windows 쪽 폴더에 받으므로([windows.md](windows.md)) STS와 VS Code는 Windows용을 그대로 사용합니다. 둘 다 Windows에서 확인하지 않았습니다.
- 줄 끝은 저장소의 `.gitattributes`가 LF로 고정합니다(배치 파일만 CRLF). 편집기가 새 파일을 CRLF로 만들지 않게 줄 끝을 LF로 둡니다(루트와 `frontend/`의 `.editorconfig`, VS Code는 `.vscode/settings.json`의 `files.eol`이 LF를 정하고, 이클립스는 작업 공간의 "New text file line delimiter"를 Unix로).
- 개발용 명령(`./kasl-repo`, Windows `kasl-repo.cmd`)을 디버거로 실행하려면 `tools/kasl-repo-tools`의 `dev.isaacwell.kasl.repotools.KaslDev`를 실행하고 작업 폴더를 저장소 루트로 둡니다(모든 OS 같습니다, [tools/kasl-devtools/README.md](../../tools/kasl-devtools/README.md)).
