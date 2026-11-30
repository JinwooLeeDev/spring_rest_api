---
name: git-branch
description: Use when the user requests creating a Git branch for this project, including 브랜치 생성, 작업 브랜치 만들기, or 이슈 기반 브랜치 생성.
---

# Git 브랜치 생성

사용자 요청과 저장소 상태를 확인해 로컬 작업 브랜치를 생성한다. 설명·진행 안내·최종 응답은 한글로 작성한다. 브랜치 생성 요청은 기본적으로 생성 후 전환을 의미하며, 생성만 요청하면 전환하지 않는다. 스킬 생성·설치만 요청받았을 때는 실제 브랜치를 만들지 않는다. push, 커밋, PR 생성은 별도 요청이 있을 때만 수행한다.

## 상태와 기준 확인

적용되는 `AGENTS.md`를 읽고 다음을 확인한다.

```powershell
git rev-parse --show-toplevel
git status --short --branch
git symbolic-ref --quiet --short HEAD
git branch --list
git worktree list --porcelain
git remote -v
```

- 충돌 및 merge/rebase/cherry-pick/revert 진행 여부를 `git status`와 `git rev-parse --git-path <상태 경로>`로 확인한다. `.git`이 디렉터리라고 가정하지 않는다. 진행 중인 작업은 임의로 완료하거나 중단하지 않는다.
- 사용자가 기준 브랜치나 커밋을 지정하면 우선한다. 지정이 없으면 현재 `HEAD`를 기준으로 하며, 미푸시 커밋도 포함됨을 설명한다. `main`이나 원격 최신 상태로 임의 변경하지 않는다.
- detached HEAD 또는 커밋이 없는 저장소에서는 사용자가 의도한 기준을 확인한다. 미커밋 변경은 커밋이 아니므로 새 브랜치의 기준 커밋에 포함된다고 표현하지 않는다.
- `git rev-parse --verify --end-of-options '<기준>^{commit}'`으로 기준을 확인하고 해시를 기록한다. 모호한 단축 이름 대신 `refs/heads/...`, `refs/remotes/...` 등 정확한 참조를 사용한다. 검증 후 생성에는 확정한 해시를 사용한다.
- 최신 원격 기준을 요청받으면 관련 remote와 브랜치를 확인하고 `git fetch <remote>` 후 해당 참조를 검증한다. fetch가 실패하면 오래된 참조로 대신 생성하지 않는다. 최신화 요청이 없으면 불필요한 fetch나 pull을 하지 않고 원격 추적 참조가 최신이라고 단정하지 않는다.

## 이름 결정

- 사용자가 이름을 지정하면 유효한 한 그대로 사용한다. 이름을 임의로 번역하거나 접두사를 덧붙이지 않는다.
- 작업 설명만 주면 기존 브랜치 관례를 먼저 확인한다. 관례가 없으면 소문자 영문과 하이픈으로 `feat/<작업>`, `fix/<작업>`, `refactor/<작업>`, `docs/<작업>`, `chore/<작업>` 중 목적에 맞는 이름을 만든다.
- 이슈 번호가 명시되면 `feat/1-basic-jpa-setup`처럼 포함할 수 있다. 이슈 번호·내용은 추측하지 않는다. 이슈 확인이 필요하면 사용자가 지정한 저장소 또는 현재 remote를 대상으로 `gh issue view <번호> --repo <대상> --json number,title,state,url`을 사용한다. 이슈를 생성하거나 수정하지 않는다.
- 이전 대화에 이슈가 있었다는 이유만으로 현재 요청에 연결하지 않는다. 작업 목적도 이름도 알 수 없으면 필요한 정보만 질문한다.
- `git check-ref-format --branch <이름>`으로 검증한다. `@{-1}` 등 이전 체크아웃 확장 표현, 옵션처럼 시작하는 입력, 줄바꿈·제어 문자는 받지 않는다. 셸 코드로 조립하지 말고 인자로 전달한다.
- `git show-ref --verify --quiet refs/heads/<이름>`으로 로컬 중복을 확인한다. 존재하는 브랜치를 덮어쓰거나 임의 번호를 붙여 생성하지 않는다. 같은 브랜치가 있으면 상태를 알리고 생성 작업을 중단한다. 기존 브랜치 전환은 사용자 요청이 있을 때만 한다.
- 로컬 원격 추적 참조에도 동일 이름이 있으면 새 작업인지 기존 원격 브랜치를 이어갈 것인지 확인한다. 조회하지 않은 원격 브랜치가 없다고 단정하지 않는다. 원격 브랜치를 이어가라는 요청이면 fetch 후 명시적으로 추적 브랜치를 생성한다.

## 작업 중인 변경 보호

- 생성 전 tracked diff, staged diff, 미추적 파일 목록을 확인한다. 민감한 파일 내용을 출력하지 않는다. 필요하면 저장소 밖 임시 위치에 상태·패치·파일 해시를 기록해 전후 상태를 비교한다.
- 현재 `HEAD`와 같은 커밋에서 생성·전환하면 변경사항과 stage 상태를 유지한다. 해당 변경이 새 브랜치 작업 트리에 그대로 남는다는 점을 알린다.
- 다른 커밋을 기준으로 전환해야 하고 작업 트리에 변경이 있으면 먼저 멈추고 처리 의도를 확인한다. 사용자가 생성만 요청했다면 작업 트리를 전환하지 않고 지정 기준에서 생성할 수 있다.
- 자동 stash, commit, reset, clean을 하지 않는다. 강제 전환, `git switch -C`, `--discard-changes`, `--merge`, `--ignore-other-worktrees`로 보호 장치를 우회하지 않는다. 다른 worktree의 브랜치를 임의로 전환하거나 삭제하지 않는다.
- 브랜치 생성 과정에서 소스·테스트를 수정하지 않는다. 프로젝트의 자동 서명·공동 작성자 표기 금지는 커밋 메시지에 관한 규칙이며 자바 어노테이션 금지가 아니다.

## 생성과 검증

생성 직전에 이름, 확정한 기준, 전환 여부를 짧게 알린다. 범위가 명확하고 생성 요청을 이미 받았다면 재승인 없이 실행한다.

```powershell
# $branchName과 $baseCommit은 앞 단계에서 검증한 값이다.
$branchArguments = @('switch', '--no-track', '-c', $branchName, $baseCommit)
& git @branchArguments
$branchExitCode = $LASTEXITCODE
```

생성만 요청하면 `git branch --no-track <이름> <기준 해시>`를 사용한다. 원격 브랜치를 이어가는 요청은 확인한 원격 참조로 `git switch --track -c <이름> <원격 참조>`를 사용한다. 기본 브랜치를 upstream으로 잘못 지정하지 않는다.

- 종료 코드가 0인지 확인하고 `git show-ref --verify refs/heads/<이름>`으로 생성된 참조가 확정한 기준 해시와 일치하는지 확인한다.
- 전환 요청이면 `git branch --show-current`로 현재 브랜치를 확인한다. 생성만 요청이면 원래 브랜치 또는 HEAD가 유지되는지 확인한다.
- `git status --short --branch`와 필요한 diff·해시 비교로 기존 변경 및 stage 상태가 유지되는지 확인한다. 작업 트리에 변경이 남으면 clean이라고 보고하지 않는다.
- 실패 시 상태부터 재확인한다. 일부 생성된 브랜치를 임의로 삭제하거나 같은 명령을 강제로 재시도하지 않는다.
- 최종 응답에 브랜치 이름, 기준의 짧은 해시, 전환 여부와 남은 변경 여부를 간단히 보고한다. 실제로 실행하지 않은 push나 커밋을 완료했다고 표현하지 않는다.
