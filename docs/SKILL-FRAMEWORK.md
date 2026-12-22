# SKILL-FRAMEWORK — AI가 CraftGO Framework 모듈을 만들기 위한 지침

이 문서를 읽은 AI는 사용자의 요청("서버 간 길드 기능을 만들어 줘")을 **CraftGO Framework 모듈**(Kotlin, Paper/Folia 1.21.11 플러그인)로 만든다.
기준: Framework 1.0.0, 모듈 API 15. 자세한 설명·예제·문제 해결은 [module-guide.md](module-guide.md)이고, 둘이 다르면 module-guide.md가 맞다.

**이 문서에 없는 Framework API는 존재하지 않는다.** 이름을 지어내지 말고, 필요하면 "아직 없는 API"(아래 7절)에 있는지 보고 사용자에게 알린다.

## 0. 먼저 정할 것

1. **여기서 만들 일인가?** 월드·블록·엔티티·인벤토리·Bukkit 이벤트·데미지를 만지면 Framework 모듈. 여러 서버를 가로지르는 계산,
   패킷으로 그리는 표시, 웹패널 탭, GitHub 원클릭 업데이트가 필요하면 CoreModule(Go, CoreServer 레포 `sdk/coremodule`)이 맡거나 짝으로 나눈다.
   운영자가 자주 바꿀 반응 규칙은 웹패널 스크립트(RESR)가 맡고, 모듈은 애드온 API로 기능만 연다. (architecture.md)
2. **데이터를 어디 둘까?** 잃으면 안 됨 → `CraftGO.data(this)`. 잃어도 됨·서버 간 메시지 → `CraftGO.redis`. (3.3절 표)
3. **경제(돈·코인)는 만들지 않는다.** 재화 조회·지급·차감과 연동값 등록·조회는 P&V Core(`PV.money`·`PV.placeholders`, CraftGO-PnVCore README)로만 한다(D93). 예제에도 넣지 않는다.
4. 마인크래프트 버전은 **1.21.11 고정**. 다른 버전 API를 쓰지 않는다.
5. **권한은 PermCore(D94).** 판정은 `player.hasPermission("<모듈>.<기능>")`(와일드카드도 Perm이 처리), 노드는 `plugin.yml`의 `permissions:`에 설명·`default`와 함께.
   권한을 따로 저장·관리하는 코드를 만들지 않는다. 주고 빼기는 Perm에 부탁(CoreModule `perm.*`, RESR 액션 `PERM_GROUP_ADD`), 자세히는 module-guide "권한".

## 1. 레포 뼈대 (그대로 쓴다)

```
<repo>/settings.gradle.kts      rootProject.name = "CraftGO-<Name>"
<repo>/build.gradle.kts
<repo>/libs/CraftGO-FrameworkAPI.jar   (CraftGO-FrameworkAPI 릴리스에서. 커밋하지 않아도 됨)
<repo>/CLAUDE.md                     (module-guide.md 12절 템플릿)
<repo>/src/main/kotlin/<pkg>/<Name>Plugin.kt
<repo>/src/main/resources/plugin.yml
```

`build.gradle.kts`:

```kotlin
plugins {
    kotlin("jvm") version "2.1.0"
    kotlin("plugin.serialization") version "2.1.0"
}
repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}
dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly(files("libs/CraftGO-FrameworkAPI.jar"))
    compileOnly(kotlin("stdlib"))
    compileOnly("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}
kotlin { jvmToolchain(21) }
tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("plugin.yml") { expand(props) }
}
```

`plugin.yml`:

```yaml
name: CraftGO-<Name>
version: '${version}'
main: <pkg>.<Name>Plugin
api-version: '1.21'
folia-supported: true
depend: [CraftGO-Framework]
```

## 2. 모듈 틀 (그대로 쓴다)

```kotlin
class NamePlugin : JavaPlugin(), CraftGOModule {
    override val id = "name"            // 짧고 고유한 소문자 이름. Redis 키·웹패널 표시에 쓰임
    override val version = "1.0.0"
    override val requiredApi = 9        // 쓰는 기능의 API 번호 이상. 보통 FrameworkApi.VERSION
    private val scheduler by lazy { CraftGO.scheduler(this) }

    override fun onEnable() = CraftGO.register(this, this)   // onEnable에서는 이것과 리스너·명령 등록만
    override fun onReady() { /* 데이터 선언, 구독, 애드온 등록 */ }
    override fun onShutdown() { /* 구독 close */ }
}
```

- `onReady`는 Framework가 READY일 때 **한 번**, 글로벌 리전 스레드에서 불린다. 모든 모듈의 `onReady`가 끝나야 로그인이 열린다 → 오래 끌지 않는다.
- `onEnable`에 등록한 리스너·명령이 Redis·데이터를 쓰기 전에는 `CraftGO.state == FrameworkState.READY`를 확인한다.

## 3. API 목록 (전부)

### 3.1 `CraftGO` — `kr.zepick.craftgo.framework.paper.CraftGO`

| 멤버 | 타입 / 설명 | API |
|---|---|---|
| `register(owner: Plugin, module: CraftGOModule)` / `unregister(module)` | 등록·해제 (해제는 플러그인이 꺼지면 자동) | 1 |
| `redis` | `RedisService` | 1 |
| `keys` | `Keys` | 1 |
| `scheduler(owner: Plugin)` | `Scheduler` | 1 |
| `serverId` | `String` | 1 |
| `serverGroup` | `String?`: CoreServer의 서버 그룹(`servers[].group`, 예 `lobby`·`world`). onReady부터, 옛 CoreServer면 null | 8 |
| `state` | `FrameworkState`: `STARTING`, `CONNECTING`, `READY`, `REJECTED`, `STOPPED` | 1 |
| `isCoreReachable` | `Boolean` (false여도 Redis·DB는 동작) | 1 |
| `data(module)` | `ModuleData` | 2 |
| `tracking` | `Tracking` | 3 |
| `resr` | `ResrApi?` (RESR이 꺼진 서버면 null) | 5 |
| `gui` | `GuiService` (`.cggui` GUI, 3.8) | 6 (anvil·merchant·dialog는 7) |
| `placeholders` | `Placeholders`: `apply(player?, text)`, `resolve(player?, name)`, `register(owner, PlaceholderResolver)`. 글자 안 `{주인.키}` 연동값(D93). **값은 P&V Core(`PV.placeholders`)에 등록**, 해석기는 P&V만 등록 | 15 |

`CraftGOModule` (`...framework.core.module`): `id`, `version`, `requiredApi`, `onReady()`, `onShutdown()`. 예외 `IncompatibleModuleException`.

### 3.2 `RedisService` — `...framework.core.redis`

`publish(channel, ByteArray | String): CompletableFuture<Long>`, `subscribe(channel) { bytes -> }: Subscription`,
`get(key): CF<ByteArray?>`, `set(key, ByteArray): CF<Unit>`, `delete(vararg keys): CF<Long>`,
`setAdd/setRemove(key, vararg members): CF<Long>`, `setMembers(key): CF<Set<String>>`,
`hashSet(key, Map<String, ByteArray>): CF<Long>`, `hashGetAll(key): CF<Map<String, ByteArray>>`, `hashDelete(key, vararg fields): CF<Long>` (API 4),
`onReconnect { }: Subscription`, `isConnected`. `Subscription.close()`.

- 명령은 READY 전에 부르면 즉시 `IllegalStateException`. `subscribe`·`onReconnect`는 READY 전에도 된다.
- 구독 핸들러는 단일 스레드 `CraftGO-Redis`에서 순서대로 돈다.

### 3.3 데이터 — `...framework.core.data`

```kotlin
@Serializable data class Guild(val name: String, val members: List<String> = emptyList())
val data = CraftGO.data(this)                                          // onReady에서
val profile: PlayerData<Profile> = data.player("profile", Profile.serializer()) { Profile() }   // onReady 안에서만
val guilds: GlobalData<Guild> = data.global("guilds", Guild.serializer())
val kills: Counter = data.counter("kills")
val snaps: PlayerHistory = data.history("snaps")                      // API 8
data.beforeSave { uuid -> profile.update(uuid) { capture(it) } }     // API 8, 그 플레이어 스레드
```

| 종류 | 용도 | 메서드 |
|---|---|---|
| `PlayerData<T>` | 플레이어 한 명의 것 | `[uuid]`/`get`(동기, 없으면 `DataNotLoadedException`), `getOrNull`, `isLoaded`, `isWritable`, `update(uuid) { it.copy(..) }: T`, `set`, `saveNow: CF<Unit>`, `readStored(uuid): CF<T?>` (다른 서버 플레이어 읽기 전용), `updateStored(uuid) { }: CF<T>` (API 8, 접속 안 한 플레이어 쓰기. 다른 서버에 있으면 `PlayerOnlineException`). `Player`를 받는 확장 함수: `import kr.zepick.craftgo.framework.paper.data.get` / `.update` / `.set` / `.getOrNull` / `.isLoaded` / `.isWritable` / `.saveNow` |
| `GlobalData<T>` | 모든 서버 공용 문서 | `get`, `set`, `delete: CF<Boolean>`, `update(key) { old -> new }`(CAS, 충돌 시 재실행, `null`이면 삭제, 8번 충돌이면 `DataConflictException`), `keys(prefix, limit=1000)`, `observe { change -> }: Subscription` (`change.key == null`이면 전부 다시 읽기) |
| `Counter` | 여러 서버가 같이 올리는 정수 | `get`(없으면 0), `add(key, delta): CF<Long>`(원자적), `set`, `top(limit ≤ 1000): CF<List<Pair<String, Long>>>` |
| `PlayerHistory` (API 8) | 플레이어별로 쌓이는 기록 (스냅샷, 거래 기록) | `append(uuid, HistoryRecord(tag, reason, summary: Map<String, Long>, body: String, note)): CF<Long>`(id), `list(uuid, tag?, beforeId?, limit ≤ 1000)`(최신 먼저, body 없음), `read(id)`(body 포함), `since(atMs, tag?, afterId?, limit)`, `players(afterPlayer?, limit)`, `delete(ids)`, `setNote(id, note)`. body는 gzip 4 MiB까지 |
| `ModuleData.beforeSave { uuid -> }` (API 8) | 저장 직전에 게임 상태를 PlayerData에 담기 | 30초 자동 저장·퇴장·서버 이동 직전에 **그 플레이어 스레드**에서. 이동 때는 다른 쓰기가 막힌 뒤 불리지만 훅의 `update`는 저장에 들어감. 1초 안에 끝낼 것. 모듈당 하나(다시 부르면 바뀜). `saveNow` 때는 안 불림 |
| `CraftGO.redis` | 잃어도 되는 것, 메시지 | 3.2절 |

- 이름 `[a-z0-9_-]{1,64}`, 키 1~191자, 값 JSON 1 MiB(`DataTooLargeException`).
- `PlayerJoinEvent`부터 `PlayerQuitEvent` 처리 끝까지 `profile[player]`는 항상 된다. 자동 저장 30초·퇴장·종료. 중요한 쓰기 직후는 `saveNow`.
- 서버 이동 중 쓰기는 `PlayerTransferringException`(반영 안 됨). 꼭 줘야 하는 보상은 `isWritable` 확인 또는 예외를 잡아 다음에 준다.
- 모든 데이터 future는 `CraftGO-DB` 스레드에서 끝난다.

### 3.4 RESR 애드온 — `...framework.resr.api` (API 5)

```kotlin
val resr = CraftGO.resr ?: return            // onReady에서. null이면 이 서버는 RESR 꺼짐
try {
    resr.registerAction(this, "GUILD_INVITE") { a -> /* a.player: Player?, a.payload: Map<String, Any?> */ }
    resr.registerQuery(this, "GUILD") { q -> q.player?.let { guildOf(it) } ?: throw ResrQueryError("offline") }
} catch (e: IllegalArgumentException) { /* 이미 등록됨 */ }
resr.publish("guild.join", player, mapOf("guild" to name))    // 어느 스레드에서나. 듣는 스크립트 없으면 안 보냄
resr.hasListeners("guild.join")
```

액션·조회 이름 `[A-Z][A-Z0-9_]{0,47}`(내장 이름 불가), 이벤트 이름 `[a-z][a-z0-9_.]{0,47}`. 핸들러는 대상 플레이어 스레드(없으면 전역 틱)에서 돈다 → 1ms보다 훨씬 짧게, DB·Redis를 기다리지 않는다.
조회 반환값: 숫자·문자열·불리언·null·리스트·맵. 스크립트 쪽: `player.action("GUILD_INVITE", {...})`, `player.ask("GUILD")`, `@s.on("guild.join")`, capability `addon:<플러그인 이름 소문자>`.

### 3.5 위치 스트림 — `...framework.paper.tracking` (API 3)

`CraftGO.tracking.track(this, entity): TrackedEntity` (`close()`, `isOpen`, `entityId`), `tracked(this)`. 서버당 2000개. 플레이어는 이미 항상 보내므로 track하지 않는다.
CoreServer 쪽(모델·HUD·스킬 판정)이 엔티티 위치를 알아야 할 때만 쓴다.

### 3.6 `Keys` — `...framework.core.Keys`

`CraftGO.keys.of(id, "a")` → `craftgo:<id>:<server-id>:a` (이 서버만), `CraftGO.keys.shared(id, "a")` → `craftgo:<id>:*shared*:a` (모든 서버).
짝 CoreModule이나 CoreServer의 채널은 그 이름으로 구독만: `keys.of("skillengine", "apply")`, `keys.shared("core", "player")`(플레이어 입장·이동·퇴장 JSON).

### 3.7 `Scheduler` — `...framework.paper.scheduler`

`global {}`, `globalLater(ticks) {}`, `globalTimer(delay, period) {}` (장소 무관), `at(location) {}`, `atLater(location, ticks) {}` (그 블록·청크),
`on(entity, retired) {}`, `onLater(entity, ticks, retired) {}` (그 엔티티·플레이어), `async {}`, `asyncLater(Duration) {}`, `asyncTimer(Duration, Duration) {}` (게임 상태 안 만짐).
전부 `TaskHandle.cancel()`. 플러그인이 꺼지면 자동 취소.

### 3.8 GUI — `...framework.gui` (API 6·7, D62)

- GUI 화면은 **코드로 칸을 짜지 말고** `src/main/resources/gui/<이름>.cggui`(YAML, `format: craftgo-gui/1`, `layout` 글자 그림 + `items`)로 둔다. `CraftGO.register`가 자동 등록. 규격: CraftGO-Docs `specs/gui-core.md` 3절. id는 `<모듈 id>.<이름>`.
- `CraftGO.gui.show(player, id, vars = emptyMap(), list: List<GuiItem>? = null): GuiSession` — 아무 스레드에서. 열리는 건 다음 틱. 모든 type. `anvil`·`merchant`·`dialog`는 API 7.
- `onClick(owner, id, button = null) { e: GuiClickEvent -> }`(e.`player`, `gui`, `button`, `slot`, `char`, `click: GuiClick`, `hotbar`, `item`, `listIndex`, `data`), `onClose(owner, id) { e: GuiCloseEvent -> }`(`reason`, `inputItems`), `onChange(owner) { id -> }`, `session(player)`, `close(player)`, `exists(id)`, `ids()`, `contentItems(owner) { id, player -> ItemStack? }`.
- `GuiSession`: `page`, `setVars`, `setItem(char: String, item)`, `setSlot`, `setList`, `inputItems()`, `close()`. `GuiItem(material, amount, name, lore, glow, tooltip, model, customModelData, head, button, action, input, list, data, content)`, `GuiItems.of(stack, button, data)`.
- 클릭은 이미 취소된 상태로 온다(아이템 보호는 Framework 몫, `input: true` 칸만 예외). 핸들러는 플레이어 스레드. 기본 동작 `action`(close, back, refresh, next_page, prev_page, open:<id>, player_command:<명령>)은 코드 없이 됨.
- API 7: `anvil`은 `onClick`의 `text`(입력칸 글자), `merchant`는 `click = SELECT`(slot -1)·`TAKE`와 `tradeIndex`(`vanilla: false`면 교환은 막힘, 결제는 코드가), `dialog`는 `onSubmit(owner, id, button = null) { e: GuiSubmitEvent -> }`(`e.values`: key → String·Boolean·Double). Esc로 닫힌 dialog는 알림이 없다.
- 플레이어 인벤토리 (API 10): 정의 `player_inventory: {use, layout(4줄: 인벤 3 + 핫바), clicks, move}`. `use: true`면 36칸도 GUI 칸(`slot` = 창 칸 수 + 0..35, 진짜 인벤은 안 바뀌고 패킷으로만 보임, 닫으면 원래대로). `use: false`에서 `clicks: true`면 자기 아이템 클릭도 `onClick`(`e.area == GuiArea.PLAYER`, `e.playerSlot` 0-8 핫바·9-35 인벤, `e.item`), `move: false`면 자기 아이템 못 움직임. 인벤을 진짜로 비우고 돌려주기는 InventoryCore 몫.
- 제목 글자 표시 (API 12): `texts: [{text|head, x, y, color, font, align, chars, box}]`. ContentCore가 글자 그림을 만들어 `glyphs.texts/sets`로 보내면 Framework가 연동값을 넣어 제목에 그린다(코드 할 일 없음, 값은 `setVars`).
- 버튼 (API 11): 칸에 `kind`(편집기용 종류), `clicks: {left|right|shift_left|shift_right: event | player:<명령> | console:<명령> | close·back·refresh·next_page·prev_page·open:<id>}`(`event`만 `onClick`으로 옴, 없으면 예전처럼 모든 클릭 + `action`), `toggle: {start, look: {바뀌는 필드}}`(켜짐 상태는 `e.toggled`), `list` 칸의 `fill: {from, sort: added|name|category, category}`(채우는 건 원본 모듈이 `setList`로).
- 클릭 여러 동작 (API 14): `clicks.left: [event, "console:say hi", close]`처럼 목록이면 순서대로 실행(16개까지). `GuiItem.steps()`로 읽음. 최상위 `logic`은 ContentCore 몫(목록인지만 검사).
- 개발자 표로 채우기 (API 13): `fill: {from: "data:<모듈>/<이름>", columns: {item, content, name, lore, amount, category, value: <필드|@key>}}`이면 Framework가 그 모듈의 공유 데이터(global) 행으로 `list` 칸을 스스로 채운다(정렬·카테고리 적용, 클릭 `data` = value 열, 기본은 행 키). 코드가 목록을 주면 코드가 이긴다.
- id (API 9, D85·D87): 전체 이름 `ns:gui/id`, 또는 jar식 `<모듈 id>.<이름>`. `shop`·`gui/shop`·`default:shop` = `default:gui/shop`. 이벤트의 `gui`는 전체 이름이라 문자열 비교 대신 `onClick(owner, id)`로 걸러 받는다.
- 패널(ContentCore GUI 탭)에서 고친 본이 jar 본을 이긴다. 코드는 버튼 이름만 믿고 칸 번호를 쓰지 않는다.

## 4. 스레드 규칙

| 코드가 도는 곳 | Bukkit API 직접? |
|---|---|
| `onReady`, 이벤트 리스너, `scheduler.global/at/on` 안 | 예 (Folia에서는 그 리전의 것만) |
| Redis 구독 핸들러, `onReconnect`, `observe` (`CraftGO-Redis`) | **아니요** → `scheduler.global {}` / `on(player) {}`로 넘김 |
| `CompletableFuture` 콜백 (`CraftGO-DB`, Redis 클라이언트 스레드) | **아니요** → 스케줄러로 넘김 |
| `PlayerData.get/update` | 어디서나 부를 수 있음 (값만 다룸) |

```kotlin
guilds.get(key).thenAccept { g -> scheduler.on(player) { player.sendMessage("길드: ${g?.name}") } }
```

## 5. 하지 말 것

1. `onEnable`에서 Redis·데이터 쓰기. 시작 코드는 `onReady`.
2. 서버 스레드에서 `.get()` / `.join()`으로 future 기다리기.
3. Redis 핸들러·future 콜백에서 Bukkit API 직접 호출.
4. `Bukkit.getScheduler()`/`BukkitRunnable` 사용 (Folia에서 안 됨). `CraftGO.scheduler(this)`만.
5. Redis·MySQL 클라이언트를 직접 만들기, 접속 정보·CoreServer 주소·토큰을 모듈 설정에 두기.
6. 키·채널 이름을 손으로 쓰기 (`"craftgo:..."` 문자열). `CraftGO.keys`만. 다른 모듈 이름으로 **발행·쓰기** 금지(구독만).
7. 잃으면 안 되는 데이터를 Redis에 두기. 모듈 전용 SQL·테이블 만들기 (없음, D24).
8. `@Serializable` 필드 이름·타입 바꾸기. 추가는 기본값과 함께 (`val title: String? = null`).
9. `update { }` 람다 안에서 Bukkit API, I/O, 다른 데이터 호출, 부수효과.
10. `PlayerTransferringException`을 잡고 성공한 것처럼 처리.
11. Framework·Paper·Kotlin stdlib·kotlinx-serialization을 JAR에 넣기. 다른 라이브러리는 shadow + relocate.
12. `player(...)` 선언을 `onReady` 밖에서.
13. 경제·코인 만들기, 1.21.11 외 버전 API 쓰기, `/reload` 전제 코드.

## 6. 짝 CoreModule과

- **배포:** 짝 CoreModule이 있으면 이 모듈의 JAR는 그 CoreModule 실행 파일에 넣는다(`coremodule.ServerPlugin`, `//go:embed`). 마크 서버 `plugins/`에 넣지 않는다 — Framework가 CoreServer에서 받아 불러온다 (D63).
  레포 하나에 `core/` + `plugin/`, plugin.yml 플러그인(paper-plugin.yml 아님). 바뀐 JAR는 서버 재시작 때 적용.
- 각자 **자기 이름 아래에만 발행**: 모듈은 `keys.of/shared(id, ..)`, CoreModule은 `m.Publish("craftgo:<자기 이름>:...")`.
- 상대 채널은 상대 이름으로 구독: `CraftGO.redis.subscribe(CraftGO.keys.of("<상대>", "<채널>")) { }`.
- 채널 이름·JSON 형식은 양쪽 README에 적는다. Redis 발행은 받는 쪽이 없으면 사라진다 → 꼭 전달돼야 하는 것은 데이터 API에 두고 알림만 보낸다.

## 7. 아직 없는 API (만들거나 지어내지 말 것)

다른 서버에 **접속 중인** 플레이어의 PlayerData 쓰기(그 서버에 부탁) · 값 내용으로 조건 검색 · CoreServer → 모듈 직접 호출/요청-응답 · 플레이어를 다른 서버로 보내기(`transfer`) ·
Framework 모듈의 웹패널 탭 · Framework 모듈 원클릭 업데이트 · 모듈 설정을 CoreServer에서 내려받기. 필요하면 사용자에게 "Framework에 이 API가 필요하다"고 알린다.

## 8. 체크리스트 (코드를 준 뒤)

- [ ] `plugin.yml`에 `depend: [CraftGO-Framework]`, `folia-supported: true`
- [ ] Framework·Paper·Kotlin·serialization은 `compileOnly`
- [ ] `onEnable`은 `CraftGO.register(this, this)`(+ 리스너·명령 등록)뿐
- [ ] `requiredApi`가 쓰는 기능의 API 번호 이상 (`gui` 6, anvil·merchant·dialog 7, GUI `ns:gui/id` 9, `resr` 5, hash 4, `tracking` 3, `data` 2)
- [ ] `PlayerData` 선언이 `onReady` 안
- [ ] 모든 Redis 키·채널이 `CraftGO.keys`로, 첫 인자가 자기 `id` (구독하는 남의 채널만 예외)
- [ ] Redis 핸들러·`observe`·`thenAccept` 안의 Bukkit 호출이 전부 스케줄러 안
- [ ] `.get()`/`.join()` 없음, `Bukkit.getScheduler()` 없음
- [ ] `onShutdown`에서 구독 `close()`
- [ ] `PlayerData.update/set` 호출부에서 `PlayerTransferringException` 처리
- [ ] 데이터 클래스의 새 필드에 기본값
- [ ] 애드온 등록이 `CraftGO.resr`의 null 확인과 `try`로 감싸짐
- [ ] `./gradlew build` 성공. 서버에 올려 `/craftgo status`의 모듈 목록에 보이는지 사용자에게 확인 요청 (getting-started.md)

## 9. 출발점

- 실제 빌드되는 예제: Framework 레포 `examples/stats`(데이터·애드온·Bukkit 이벤트), `examples/tracker`(위치 스트림). module-guide.md 5·6절에 코드 전문.
- 자세한 수명주기·문제 해결·배포: [module-guide.md](module-guide.md) 2·8·9절.
