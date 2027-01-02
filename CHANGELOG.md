<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. Drishti API. Proprietary: see LICENSE. -->
# Changelog

## Unreleased

- **Scheduled jobs (preview).** `preview.Jobs` and `JobDefinition`: a module's job has an id `<module>/<job>`, a schedule (a cron text or
  an interval, in a zone), events that also start it, a target (never a shell command), where it runs, overlap rules, a time limit, retries,
  misfire handling and health marks. In this release the door is for the server alone: a module's `Jobs.of` is empty, and module
  schedules go through the manifest's triggers and feed refresh.

- **The kit's "no case" line says what to do.** `gates / cases` now names the case file to add (`engine: <id>`) and, for a released package,
  `module kit --id <engine>`; the README's kit section says the same. The rule is unchanged.

- **The server's schedule reader (preview).** `preview.ScheduleTexts`: a module asks the server whether a schedule text reads in the
  dialect of its place (`REPORT`, `SUBSCRIPTION`, `REFRESH`, `JOB`) and gets that place's words when it does not; `ScheduleTexts.server()`
  finds the server's one implementation. A module keeps no schedule parser of its own.

- **HTTP surface: jobs and live lookup routes (preview).** `spec/http/surface-1.0.txt` lists the Drishti Jobs administration routes
  (`GET /api/v1/admin/jobs`, `GET /api/v1/admin/jobs/{module}/{name}`, `POST` `run`, `pause`, `resume`, `skip-next` and
  `POST /api/v1/admin/jobs/runs/{runId}/cancel`) and the live lookup (`GET /api/v1/lookup`, `GET /api/v1/lookup/offer`,
  `POST /api/v1/lookup/{kind}/{id}`), each `preview`.

- **Desktop data sources (preview).** `preview.DesktopSource`: a module names columns a person may analyse in their own browser (`id`, `title`,
  `kinds`, `attributeKinds` (kinds whose columns ride beside the source's own: their `desktop: never`, masks and row rules apply too), `columns(viewer)` with `masked` and `never`, `estimate(viewer, ask, atMost)` that counts no further than one past the cap,
  `write` returning `Written(asOf, dataVersion)` read before its first batch, into a `Sink` of typed column batches of at most 65 536 rows and ~32 MB:
  float64, int64, boolean, text, fixed-width float64 vectors). The kernel applies the site's switch, the steward's list, `desktop: never`, the
  masks, the caps and the audit line, and sends one Arrow stream per grant. Outside the 1.0 promise (package `preview`): no minor raised.

- **Notices for Java modules, a value shown once (preview).** `preview.Notices` raises a notice kind the module's manifest declares
  (`raise(kind, to, fields)`, the notice's number or empty when the person turned the kind off; refused with `ACT-403`, `ACT-404`, `ACT-422`,
  `ACT-429` or `ACT-503`); the host gives each started module its own, bound to its id, as a bean of its context; `Notices.NONE` refuses.
  `ActionHandler.Outcome` carries `once`, a value shown to the person once (`Outcome.shownOnce(words, value)`: a new API token's text), never
  in its words, its output or `toString()`. The surface file now lists the whole preview package.
- **`once:` on an action contract; input names are snake_case.** A contract declares the value it shows once (`once: <label>`, 1 to 80
  characters), only on a write with a `handler`, `approval: none` and no `records` input; anything else is refused at load. An input's
  name is `^[a-z][a-z0-9_]{0,31}$` (no hyphen: a Sutra's `with:` and a form field id take none); `actions.schema.json` says the same.
- **Job, upload and notice contracts (preview, level 1.13).** `mode: job` is a handler action that takes long: it declares `timeout`
  (refused without one), may say `changes`, `cancel` and `watch` (roles), `output` (a typed record; undeclared keys dropped), `result` and
  `resources`, takes no `secret` and is never repeated; its handler reports through `preview.RunContext` (`runId`, `runAs`, `cancelled`,
  `progress`, `step`, `log`), which `ActionHandler.Run` now extends. `mode: upload` has no target: `accept` (1 to 16 endings or media types,
  each checked by content on the server: `ActionContract.SNIFFED`; "accept anything" does not exist), `max-bytes`, `max-files`, `scan`
  (`none` or `required`) and `keep`. A `file` input takes the handle (or handles) an upload answered. `notices:` in `module.yaml` declares the
  notice kinds a module may raise (`preview.NoticeContract`: id, title, typed fields, requires; JSON Schema `spec/module/notices.schema.json`).
  `preview.UploadScan` is the scan hook a site may install.
- **Service actions and published reads (preview).** An action contract has exactly one target: `form:` (a record edit, as before) or
  `handler:` (a service action: `preview.ActionHandler`, a bean of a capability or a Java module, with `check`, `summary`, `apply`). A handler
  action types its inputs (`input: {name: {type, required?, values?, values-from?, min?, max?, max-length?, of?, from?, doc?}}`,
  `preview.ActionInput`): `text`, `integer`, `number`, `boolean`, `date`, `list`, `record`, and `secret` (never logged, audited, shown, kept or
  given to a model; an action with one asks for no approval), `file` (level 1.13) and `records` (at most 200 per confirmation). New keys: `mode`
  (`write`, `compute`; `job` and `upload` are refused until level 1.13), `approve-requires`. `reads:` in `module.yaml` declares tables whose rows
  come from a service (`preview.ReadContract`, `preview.ReadProvider`), answered as the person; JSON Schema `spec/module/reads.schema.json`.
  Form actions read exactly as before.

## 1.3.0 (2027-01-01)

- **A new module is built for Drishti Elements 5.1.** The module archetype writes `elements: ">=5.1 <6"`, the range of the Elements
  Drishti vendors.
- **The review rules of a browser function in the SDK.** `drishti_sdk._browser_python` (standard library only; internal to the framework's
  console and tools, outside the API 1.0 promise) holds the rules a module's `browser.python` declaration and its `.py` file must meet before a
  page runs it in the browser (Drishti Elements' `drishti-python`, preview): `problems(folder, manifest)`, `source_problems` and
  `declaration_problems`. The console serves only the functions they accept, and `drishti.py module check|verify` says what a module folder
  breaks, both from this one home. The wheel's version is 1.3.0.
- **Action contracts in a module manifest.** `actions:` in `module.yaml` declares the named changes a module offers to screens and generated
  applications: `{id, title, about, kind, form: <sutra>#<panel>, input: [field ids], requires: [roles], confirm, approval: none|one|two, audit}`.
  The JSON Schema is `spec/module/actions.schema.json`; the kernel API reads it with `preview.ActionContract.listOf` (a preview type: outside the
  1.x promise until the applications level is released), refusing an unknown key, a malformed id, form or field, a missing `confirm`, an
  approval other than none, one or two, and a repeated id.
- **Promoted applications in a module manifest.** `apps:` in `module.yaml` names the approved applications a module ships, each a folder
  `apps/<name>/` (the application document, its pages and scenarios, `app.lock`, `review.json`, and the bundles of its code panels by hash). The
  JSON Schema is `spec/module/apps.schema.json`; the server's module verifier refuses a named folder that is missing and a folder that is not
  named.
- **A person's ticket for Drishti Events.** The published HTTP surface lists `POST /api/v1/events/ticket` (console): the signed-in person's short ticket
  for the Events server, asked by the console for its Events button; off (404) until the server joins Drishti Events. `GET /api/v1/admin/events`
  (console, administrators): the Events line of Admin, Health (off, connected or unreachable).

## 1.2.0 (2026-12-30)

- **The SDK archetype declares Elements `>=5.0 <6`** (the Elements 5.0.0 pin: grid options with their clearer names).
- Documentation checked against the code: the specification's status and file table, and the module map of the README.
- **Engines read the caller's node grants.** `Visibility` gains a fourth member, `grants` (`Visibility.Grants`: every node, or each granted node
  with its level, `aggregate` or `positions`); the three-argument constructor stays and gives none. A host builds the grants from the caller's own
  roles when the engine's settings file names where they live (`access.grants: {from, unlisted, levels}`, `EngineFile.GrantsFrom`), and puts them
  into the visibility's signature. An engine that reads grants refuses a request without them (`ENG-4001`). Specification 8.6 rule 8: filter
  equivalence covers grants, so no answer varies with a row outside them. Engine API 0.1.12.
- **An engine declares that it reads grants.** The capability `grants` in its descriptor: the kit gives such an engine every node unless a case's
  `visibility` names `grants` (`all`, or node to level), and the engine's command line gives every node.
- **A module asks as the server itself.** `Engines.askAsServer(module, engine, outputs, params, snapshot)`: every row and every node, for the structure a
  module shares between people and cuts for each before showing it, and for the official records; never for a person's figures.
- **One home for a person's grants.** `Engines.grants(engine, principal)` gives a module the grants the host builds for that engine
  (`Engines.Grants`), so what a module shows from its own structure is cut by the same rule. Kernel API level 1.2.
- **A leased file names its columns and can be held.** `MappedInput` gains `fields` (contract column to the file's field name), `constants` (a column the host supplies as one value), `release` with
  `close()`, `held(..)` and the kind `MATRIX_FLOAT32`; the eight-argument constructor stays.
  An input of several dates is one `MappedInput` with `more` (`several(..)`).
- **Readiness without a build.** `SourcePlugin.hotReady(kind, asOf)` (false by default) says whether a date's file is built; and
  `MappedInput.closeAll` closes every input, then rethrows the first failure.
- **One route to a hot date's file.** `SourcePlugin.hotFile(request)` (empty by default) answers a `HotFile`: the file, what it holds, its
  rows and date, held until closed.
- **An input as a host file (signature).** `InputTable.mapped(columns)` (engine API 0.1.12): empty by default; a host that may hand the input's
  file itself answers it for a worker that asks for mapped inputs.
- **Data quality for modules: kernel API level 1.2.** `Kernel.quality()` (a default method; a server without data quality answers
  `Quality.NONE`) gives `Quality`: `state(kind, date)` (passed, warned, failed, held, checking, not-checked), `report(Finding)` (what a
  module's intake found wrong, by reason, with counts and at most 20 sample keys) and `requirePublishable(inputKinds, date)` (refuses with
  `DRS-4091` while an input kind of the date is under a data hold). Additive: modules that say `kernel: '>=1.1 <2.0'` keep working.
- **Engines report what their intake found (engine API 0.1.12).** `Answer` gains an optional `findings` list of `Finding` (kind, date,
  rule, warn or hold, rows checked and failing, words, sample keys); `Answers.withFindings` adds them and `Answers.withNotes` keeps them.
  The five-argument `Answer` constructor stays, so earlier engines and hosts are unaffected. The kit's new law `findings` proves each
  finding well formed. Specification 19.10.
- **Four error codes for data quality.** `DRS-4091` (an official result not published under a data hold), `DRS-4092` (a data hold cannot
  be placed or released as asked), `DRS-4093` (an issue cannot move to the state asked), `DRS-4094` (a check cannot run as asked).

## 1.1.0 (2026-12-29)

- **Python engines without a JAR.** A module can declare its Python engines in its manifest and ship no JAR (specification 17.9). `EngineJar.python(...)` reads
  the module's code, descriptors and manifest sections as one source with one SHA-384 digest, through the same states, pins, certificates and
  switches as a JAR's engines; `PythonEngines` holds the rules. The engine kit runs on such a source with `KitRun.source(...)` and writes one certificate an engine,
  `<id>.certificate.json`. `EngineLib.JarLine` gains `kind` (`jar`, `class-path`, `python`); every earlier member stays.
- **Kernel API level 1.1.** The kernel API's surface is unchanged; the level says a server reads a module's `engines.python`. A module that names its
  Python engines that way says `kernel: '>=1.1 <2.0'`, so an older server refuses it in words instead of loading it without its engines.
- **One live stream adds and drops its subscriptions while it stays open.** The published HTTP surface lists `POST /api/v1/bi/mq/stream/{stream}` (preview):
  the stream opened with `GET /api/v1/bi/mq/stream` names itself in its first `status`, and this route adds and removes subscriptions on it.
- **The hot memory's window, date by date.** The published HTTP surface lists `GET /api/v1/admin/hot/window?target=` (preview, administrators): each date of a
  target's window with its state (built, building, failed with why and the next try, waiting, on request).

## 1.0.0 (2026-12-20): API 1.0, i12

- **An answer says why an older version still answers (i12).** The note of a stale session's answer starts with a fixed word: `PREVIOUS_VERSION since
  <time>` while the newer version is being prepared, `NEWER_VERSION_FAILED since <time>: <code>` once it could not be opened (specification 7.2
  rule 4). `Sessions.Lease.older()` gives it as data (`Sessions.Older`), `Sessions.newerFailed(key)` tells a host to try the next load.
- **`access.direct` in the engine file (i12).** `all` (the default) or `admin`: with `admin` a host's own engine routes answer administrators only
  (specification 9.1). `EngineFile.Access` gains `direct()`, `directAdminOnly()` and a four-argument constructor; the three-argument one stays. Any other
  value refuses the file.
- **Build plugins (i12).** maven-compiler-plugin 3.16.0, shade 3.6.2, module parent: surefire 3.7.0, jar 3.5.1, spotless 3.12.0, exec 3.8.0, flatten 1.10.1, resources 3.5.0.
- **JUnit 6.1.3 (i12).** Jupiter and Platform share one number (6.1.3) in every build; test sources changed only where the compiler or a test said so.

API 1.0 in one paragraph (i12, C5): the Java surfaces (plugin SPI, module API, Analytics API, engine API), the Python SDK
`drishti_sdk` (settings, version, and `DrishtiError` and `entity_path` of the client) and the published HTTP surface
(`spec/http/surface-1.0.txt`) are the promise; within 1.x they only grow. Two earlier changes a plug-in author must still read are in the
0.10.0 notes below: the SQL form of an aggregate function moved to `api.analytics.preview.SqlAggFunction` (the agg split), and `top` with
`having` ranks among the groups that pass the `having`. Outside the promise (D4): `…preview` packages (`Freshness` among them), routes marked
`preview` or `console`. The kernel API level is 1.0: a module's manifest says `kernel: '>=1.0 <2.0'` and names its start page (`landing:`).

- **Arrow 20.0.0 (i12).** `arrow.version` 19.0.0 to 20.0.0 (engine-host-arrow, engine-tck, engine-bom): one Arrow version across the platform libraries.
- **Apache POI 5.4.1 to 6.0.1 (i12)**: used by the engine kit (`engine-tck`) to read workbooks; kit results unchanged.
- **Java 25 (i12).** The build level, the enforcer rule and the compiler plugin move to Java 25 (`[25,26)`, plugin 3.14.1); Java 21 is retired. `sealed` now appears in the committed API-surface baselines (JDK 25 prints it; nothing in the API changed).
- **The surface lists the hot memory and hand-over routes (preview).** `spec/http/surface-1.0.txt` gains the eight `/api/v1/admin/hot` routes and `POST /api/v1/sources/{kind}/handover` the framework serves since its i12 memory work, each `preview` (written by the framework's `tools/api_surface.py --write`).

- **The Python SDK, `drishti_sdk` (i12 API 1.0, C1).** `python/drishti_sdk/`: `drishti_sdk.settings` (the settings files' format, profiles,
  the server's address, the trust rule of the launch roots, the layers of one install `base.ini` / `<app>.ini` / `secrets.ini` from
  `DRISHTI_ENVS` with `layered(app)`, `write_app`) and `drishti_sdk.version` (`current(start)`, `root`, `tag_of`, `CONFIG`), standard
  library only: taken from the framework's `drishti-console/core/settings_ini.py` and
  `tools/settings_layers.py`. The frozen names and signatures are `python/drishti_sdk/surface.txt`, kept equal by
  `tests/test_sdk_surface.py`. `pyproject.toml` ships the package.
- **`drishti_sdk.client`, the frozen part (C2).** `DrishtiError` (status, code, detail) and `entity_path(kind, id)` (the one rule for a
  `{kind}/{id}` path: an id with `/`, `\`, or `.`, `..`, `~` goes in the query as `id`). `drishti_client` imports both (one error type,
  one entity-path rule; `drishti_client.DrishtiError` and `_entity` are the same objects), so `drishti_client.py` now needs the
  `drishti_sdk/` folder beside it. No `httpx` on the import path (a test blocks it). Of `drishti_sdk.client` only these two names are in 1.0.
- **The published HTTP surface (C4).** `spec/http/surface-1.0.txt`: every route the server serves under `/api/v1`, one line each with
  its stability: `stable` (the 1.0 promise), `preview` (may change in a minor release) or `console` (serves the console only);
  `spec/http/README.md` says what each means. The `drishti-plugin-api` artefact carries the file as
  `com/ash/drishtiplatform/api/http/surface-1.0.txt`, where the framework's `HttpSurfaceGuardTest` reads it. Written by the framework's
  `tools/api_surface.py --write` from the server's OpenAPI document: 14 stable, 695 preview, 6 console. Stable: `/api/v1/version` and the
  entity, view, search, BI query and export routes the reference lists and a Java test calls (`GET /history/{kind}/~` with its `{id}`
  twin), except the four that i12/i13 work still moves (review ruling 3a-b): `POST /views/{kind}/{id}/ask`, `GET /views/{kind}/{id}/explain`,
  `GET /search/compare` and `POST /bi/mq/subscribe` are `preview`.
- **Breaking: `Freshness` moves to the package `api.kernel.preview` (review ruling 2, 2026-12-19).** `Kernel.freshness()` is removed from the
  frozen `services.Kernel`; a module reads `Freshness.of(kernel).staleSince(kind)` (a kernel that says how fresh its data is implements
  `preview.FreshnessSource`, else nothing is stale). The frozen packages never import `preview` (`ApiSurfaceTest`), and the 1.0 record is
  the live pin without the `preview` lines. `kernel-api-surface.txt` rewritten with `-Dsurface.write=true`: the `services.Freshness` and
  `Kernel.freshness()` lines go (sanctioned by the ruling), the `preview.*` lines come. Drishti Rūpaka's `i12/api-1-0` branch makes the same
  switch and merges with this one.
- **Removed: `ErrorCode.SIMM_NOT_INSTALLED` (`DRS-5333`) (item ap).** Retired with ISDA SIMM (owner decision 2026-12-17) and raised by
  nothing since; API 1.0 drops it rather than freeze it. `drishti-api-surface.txt` loses that one line (regenerated with
  `-Dsurface.write=true`). Breaking for a caller that names the constant.
- **One reproducible wheel; the launchers' names leave the frozen surface (review rulings 1 and 3d, 2026-12-19).** `python/pyproject.toml`
  builds with `hatchling==1.32.3` (as Drishti Lake): `uv build --wheel --offline python` gives the same bytes every time, the wheel the
  framework pins by SHA-256 (`lib/api-wheel.pin`). One wheel, three top-level names (`drishti_client`, `drishti_flight`, `drishti_sdk` with
  `surface.txt`); the distribution name `drishti-client` is part of the 1.0 promise (`tests/test_sdk_wheel.py`). `pop_option`, `pop_profile`,
  `drop_foreign_vars`, `foreign_vars`, `retired_env`, `names_home`, `inside`, `RETIRED_ENV`, `ROOT_VARS`, `HOME_PLACEHOLDER` and
  `NO_DEFAULT_TARGET` move from `drishti_sdk.settings` to `drishti_sdk._launcher` (the framework's two launchers only, outside the
  promise); `drishti_sdk.version.CONFIG` becomes private and `tag_of` (the framework's tag spelling) leaves the SDK. `surface.txt`: 13
  lines fewer, rewritten with `--write`.

- **Timing tests fixed at the cause (i12 kit).** `SessionsTest` (the stale-successor case): the engine's successor open is held by a latch until the stale session has answered, so the host thread can no longer finish the open before the lease and drop the "being prepared" note under load. `HitIndexTest` (a million entities): asserts the work (`HitIndex.examined()`: a prefix or empty search looks at no more than the hits it returns, an inner search scans each entry at most once per rank) instead of 800 ms of wall clock; a generous clock bound stays as a sanity check.

- **A kit run that matches no case fails (P2).** `engine-tck` `KitRun`: when no case names the descriptor's id under the cases folder, the run has the line `gates / cases` ("no kit case names engine <id> under <folder>: a case file's engine: must be the descriptor's id"); before, such a run passed. Test: `KitNoCasesTest` (in `engine-sample`, which holds the fixture engine). No API type change.

- **`HotMemory.root()` and `api.hot.HotUnavailable` (i12 ruling A1).** `api.kernel.hot.HotMemory` gains `Path root()` (the node's hot folder; a module's build scratch goes in its `building` folder) so a module never casts the injected service to the host's class. `HotUnavailable` (a hot file could not be built: serve the date cold) MOVES from the host's `framework.server.hot` to `api.hot` beside `HotLease`; the class stays a final `IOException`. Not yet released, so no major break; both surfaces regenerated.

- **`api.hot.HotScope` and the readers in `HotStatus.Entry` (i12 H8-4).** An ambient reader scope per unit of work: `open(name)` (a nested
  open joins), `hold(key, site, take)` (once per key per scope; the release runs at `close()`), `carry(...)` onto a worker, `bind()` around a
  stream's batch, `detach()` to an asynchronous end, `readers(key)` for status. A hold with no scope is refused when
  `drishti.hot.strict-scopes` is on, else counted (`unscopedReads()`) and reported once per call site. `HotStatus.Entry` gains `readers`,
  `oldestReader` and `oldestReaderMillis` (the 12-argument constructor stays). Additive; surfaces regenerated.

- **`HotView.coldNotes()` (i12 H7).** What a view cannot serve from its mapped file, in words (a column over one mapping is read cold); default empty. The hot memory shows it in status and health.

- **`ErrorCode.FLIGHT_TICKET_RELEASED` (`DRS-5611`) and `Handover.releaseCode` (i12 S7).** The normal end of a mapped hand-over has its own code, and the `Handover` of a mapped file names it (the 5-argument constructor stays; `releaseCode` is null there).

- **`HotView.closeThen(Runnable)` (i12 H8).** Closes the view, then runs the hook once nothing reads it (default: at once after `close()`); a view that defers its unmap while a reader is inside overrides it. The API surface baseline is regenerated (it also lists the hand-over types).

- **`HotStatus.residentNote` (i12).** Why the resident mode in force is not the first choice (`auto` using touch because the page lock cannot be used);
  empty otherwise. `api.kernel.hot` is PREVIEW; the constructor without it stays.
- **`HotAccess.problems()` (i12 H12).** What is wrong with the hot memory now, in words (default empty); a plugin adds it to its own health as DEGRADED.

- **Bulk door over the engine API's views (i12 H7, review A2).** `SourcePlugin.bulk(BulkRequest)` returns `BulkRead` (`Columns`, `DoubleVectors`/`FloatVectors`, ids, mixed side field, hot stamp; closed with the lease); the default is built from `columns`/`vectors` so every connector answers it unchanged; `ColumnSet.view()` is the no-copy `Columns` over its arrays; `BulkRequest.mappedOnly` asks for a mapped answer only; `api.hot.HotStamping` lets a source entry builder name its day stamps. Additive.

- **Hot types move to the plugin API (review A1).** `api.hot` (drishti-plugin-api): HotBuilder, HotInputs, HotView, HotMapper, HotMapping, HotLease, HotStamp, HotSpec, HotTarget, Tier and the new HotAccess (register, lease, warm); `SourceContext.hot()` (default empty). `api.kernel.hot` keeps the admin side; `HotMemory extends HotAccess`. Never released under 0.11.0.

- **Hot memory API (i12 H2).** `drishti-kernel-api`: package `api.kernel.hot` (PREVIEW): `HotMemory` (register, lease, warm, status, pin, unpin, schedule, delete, health), `HotSpec`, `HotBuilder`, `HotInputs`, `HotLease`, `HotView`, `HotStamp`, `HotFilter`, `HotStatus`, `Tier`, `HotMapper`, `HotMapping`, `ScheduleId`, `DeleteResult`, `HotHealth`. The entry key is (target, date, variant): a variant is a currency or a shard (`[a-z0-9-]{1,32}`, `""` the base book); `lease`/`warm` take a variant, `HotFilter.variant`, `HotBuilder.variants(date)` says what warm-up builds, window, roll, pins and tier are per date. The development version is 0.12.0-SNAPSHOT (additive over 0.11.0; 0.12.0 also carries the S7 hand-over API). A query leases a (target, date) and never sees the tier; the implementation is the server's.

## 0.11.0 (2026-12-15): i11, pre-1.0

1.0.0 is declared with the Python SDK and the closed published surface.

- **The SDK archetype declares Elements `>=4.1 <5`** (the 4.1.0 pin).
- **Frames for engines (engine API 0.1.11; i11 M10 F5a).** `engine-api`: `Frames` (`EngineContext.frames()`, default `Frames.NONE`: every call `ENG-7012`), `Frames.Run` (`source` as a `Table` or an Arrow `MappedInput`, `deadline`, `forRequest`, `run`) and `FrameResult` (`table()` read in place, `mapped()`, `engine()`, `close()`). The plan goes in as plan JSON v1 text; no frame type crosses the API. New codes `ENG-3009` (a plan refused before any data moves) and `ENG-7012` (no frames on this host). `engine-host`: `HostContext.frames(Frames)`. Additive; part of the 1.0 surface. SPEC 19.9.
- **Scratch rows for kept-image builds (engine API 0.1.10; i11 V2).** `engine-api`: `ImageWriter.scratch(name, width)` (default: heap rows) and `Scratch` (`add`, `finish`, `close`, `onHeap`): float64 rows for one build, in the host's memory, read in place, ended with the builder. `engine-host`: `ScratchFile` (a file `<image>.<k>.rows.part` beside the part file on the kept disk, 4 MB write buffer, mapped in pieces of whole rows), `KeptImages.Room` (the host's disk guard, asked every 64 MB: `ENG-5003`; default the folder's free space) and `KeptImages.room(Room)`, `ImageFile.write` overloads that close every scratch before the part file is deleted, `describe()` gains `scratchBytes`. SPEC 18 rule 8 and 11 (`ENG-5003` words). Additive; an engine that does not call `scratch` is unchanged. The engine API level skips 0.1.8 and 0.1.9, which the M9 and M10 plans hold.
- **Build queue and kept-image disk hygiene (i11 V1; host only, no contract level).** `engine-host`: `BuildQueue` (one queue per host: builds at once by cores, by each engine's learned memory fit and by a cap or a forced count; first in, first out with one bounded skip; interactive waiters told `ENG-5025` with the queue's words and their place held; a nested build takes no slot), `KeptDisk` (the kept files of an engine on disk, mapped or not: the least recently used first, the bytes on disk and `limits.disk-dates` (default 60) as limits, the start scan of part files, other versions and unreadable files, empty folders removed), `ImageFile.readHeader`, `Budget.room` and the build tally, `KeptImages` builds one image per key with followers that wait at most their bound, and supersession is by snapshot, name and visibility (an image's header gains `visibility`). SPEC 9.1 (`recent-<n>`, `limits.disk-dates`), 9.2 and 18 rule 8. No engine API change.
- **Mapped inputs and results for pack functions (engine API 0.1.7; i11 M8 phase 2).** `engine-api`: `Functions.Call.mapped(name, MappedInput)` (default `ENG-3007` "this host takes no mapped inputs"), `FunctionResult.columns(table)` and `input(table)` (default null: a mapped answer as `Columns` views, and as the next call's lease). SPEC 5.4 and 19.8 say how the request carries leases and how the worker checks them again before it answers.

- **A function's log lines are logged by pack (i11 M9 P5).** `engine-host` `Channel`: a standard-error line `fn|<logger>|<function>|<request>|<message>` is logged under the logger it names (dotted lower-case words only; the Python engine names `drishti.fn.<pack>`, so the API names no host) as `<request> <function>: <message>`; any other line is logged as before. No contract change.

- **Resident memory limit, leases opened before the sandbox, mapped columns (engine API 0.1.7; i11 M8 phase 1).** `engine-host` `guard.py`: the memory limit of a worker is resident private memory (mapped files no longer count: looser than before); `ChildWatch` kills a fork child from its parent without a thread or added latency; `RLIMIT_AS` is a backstop only; `open_leases` / `check_leases`; every Landlock file rule is read-only; the module path may not contain the scratch folder; the child's `oom_score_adj` is 1000. `engine-api`: `MappedInput`, `Columns.listValues`. `engine-host-arrow`: `MappedColumns` (a mapped Arrow file as `Columns`, in place; needs Drishti Math's `math-arrow`, host-provided). SPEC 5.4 rules 8 and 9.

- **The function catalogue API and host calls on the worker wire (engine API 0.1.6; i11 M7).** `engine-api`: `Functions` (`list`, `function(ref)` giving a `Call` with `input`, `param`, `deadline`, `forRequest`, `call`), `FunctionInfo`, `FunctionResult` (an interface: tables or one value), `EngineContext.functions()` (default `Functions.NONE`, `ENG-7011`); `Worker.HostCalls` and the call form that takes it. `engine-host`: wire frame types 9 HOSTCALL and 10 HOSTANSWER (wire version unchanged, additive; `channel.py` gains `host_call`, `host_call_fd`, `relay_answers`, `fileno`), `WorkerSet` answers a worker's host calls on the calling engine thread inside the call's deadline, `HostContext.functions`. New code `ENG-3008`; SPEC 5.4 rule 7, 11.2, 17.5 and the new 19.8. Tests: `FunctionsApiTest`, `HostCallWireTest` (a real Python worker, fork and warm).

- **Kit rules 4 and 5 for declared functions (i11 M5, SPEC 19.7).** `engine-tck`: new `FunctionLaws` (group `functions`): the merge law (the merge of four contiguous parts equals the whole, `1e-12 * 4 * max(...)` for `double` and per element for `double[]`, exact for `int`, `long`, `boolean`, `String`) and the no-copy rule (the least of five calls' allocated bytes below a quarter of the input). `KitHost.withSession` opens the engine through a host-side `EngineInstance` for them; `KitRun` runs them after the lifecycle case is found. A `Columns` or `Table` function, or one that refuses the kit's arguments, is reported as not exercised, in words. No API type changes, so no contract bump. Tests: `FunctionLawsKitTest` (a right sum, a merge that drops a partial, a function that copies, a `Columns` parameter); guard `noModuleNamesDrishtiQuant`.
- **Drishti Math access (engine API 0.1.5; i11 M3).** New module `engine-math`: `MathViews` (`row`, `rows`, `numbers`, `lease`) reads host vectors and columns as Drishti Math views without a copy, following the engine lease
  (`ENG-5024` for a new view, a Drishti Math exception in words for a span made before the close). New module `engine-processor`: the annotation processor of declared functions (SPEC 19.7), which writes
  `META-INF/drishti-engine/functions.idx` and refuses a malformed declaration at compile time. `engine-host`: `DeclaredFunctions` (`read` loads no class; `bind` to the session class; `call` and `merge` as one request of the
  instance), `DeclaredFunction`, `EngineJar.functionIndex()`, `ClassFiles.annotatedMethods`; new codes `ENG-1019`, `ENG-3006`, `ENG-3007`. `engine-tck`: the group `functions` (index matches annotations, every function
  available, session class declared). Tests: `MathViewsTest`, `FunctionIndexProcessorTest`, `DeclaredFunctionsTest`, `FunctionsKitTest`, `VectorStatsKitIT` (the fixture engine vector-stats), the guard for the adapter's imports.
- **Drishti Math is the host's fourth family library (engine API 0.1.4).** `Platform` gains the prefix `com.ash.drishtiplatform.math.` (family library `math`: shared, parent-first, a JAR that carries a class of it is refused); `Provided` gains the `math` version (`Provided.of(tools, lake, rachana, math)`; the three-argument forms keep meaning "no Drishti Math"); a descriptor's `platform` may state `math: "<major.minor>"` (the kit proves it is stated exactly when a class references Drishti Math, and that `api` is 0.1.4 or later); a host that provides none or an older one blocks the engine, `ENG-1005`, naming Drishti Math. The kit (`engine-tck`) and the command line (`engine-cli`) depend on `math-core` and `math-native-openblas`, so their runnable JARs carry Drishti Math and its natives (`org.bytedeco`, still no descriptor entry and no version check) and an engine runs stand-alone as under a host. The engine API contract version a descriptor names (`api:`) is 0.1.4. A Java worker's class path (engine code, engine API, host) is unchanged: like the tools, Lake and Rachana libraries, Drishti Math is the host process's.

## 0.10.0 (2026-12-12): i10b, pre-1.0

Every artefact and the Python SDK are at 0.10.0 (pre-1.0). API 1.0.0 follows the i11a breaking release: the published HTTP surface and the preview types (`Freshness`, `SqlAggFunction`, the declared-table endpoints) settle there, and 1.0.0 is a promise of no further break. The engine API contract version a descriptor names (`api:`) stays 0.1.3 in 0.10.0. The pins move with the release: Rachana 1.8.0, Lake 0.9.6.

**Release notes: the two changes a plug-in author must read.**

- **A break: the SQL form of an aggregate function.** A plug-in jar built on 0.9.0 whose `AggFunction` has a SQL form (`sqlState`, `fromSql`, `sqlStateMergeable`) must implement `api.analytics.preview.SqlAggFunction` (see below) and be rebuilt against 0.10.0; without it the SQL form is not used.
- **`top` with `having` (model queries, a change of meaning in the server's query compiler).** A `top` combined with `having` now ranks the top N among the groups that pass the `having`; before, `top` picked first and `having` was applied after, which gave fewer than N rows, or none. No wire change.

- **`TableScope` (kernel-api `data`, for the 1.0 freeze).** The owner scope of a table: shared (`<domain>.<name>`) or personal (`personal:<name>`, one owner's, resolved per viewer). `personal:` is reserved; `of(tableId, viewer)` and `of(tableIds, viewer)` give a request's scope (a join of personal and shared data is personal); `visibleTo(viewer)`; `key()` is the part every cache of table data or catalogue answers puts in its key (`shared` or `personal:<length>:<owner>`, unambiguous). `TableScope` is a final class with factories (`SHARED`, `personal(owner)`), no public constructor, so a later kind of scope is not a break; `owner` is the host's stable, opaque principal id. Additive: the kernel-api surface pin gains the type.

- **`SqlAggFunction` split (preview).** `sqlState`, `fromSql` and `sqlStateMergeable` leave the frozen `AggFunction` for the new preview sub-interface `api.analytics.preview.SqlAggFunction extends AggFunction`. A function with a SQL form implements it; a caller that needs the SQL form checks `instanceof SqlAggFunction`. No behaviour change.

## 0.9.0 (2026-12-11): the extension API, first release (pre-1.0)

- **W7: the Module SDK moves here.** `drishti-module-parent` and `drishti-module-archetype` (from the framework's `drishti-sdk/`; coordinates `com.ash.drishtiplatform.framework:...` unchanged). The parent's version is the property `revision` (1.0.0-SNAPSHOT, flipped to 1.0.0 with the freeze); the server jar and the test kit a module is packed and tested with come from `drishti.server.version` and `drishti.testkit.version` (default `drishti.framework.version`, written by the framework's `build sdk`).

The repository is Drishti API: the former `drishti-engine` repository (engine API, host, kit, command line, sample, guards; history below, last
commit 8640cea), the framework's `kernel/drishti-api` and `kernel/drishti-kernel-api` modules, `Extensions` and `NumberText` of
`drishti-common`, and the Python SDK client (`clients/python`) with its tests. One version, 0.9.0, for every artefact (API 1.0.0 is the final i10 release; until then names may still move); the engine API
contract version a descriptor names (`api:`) stays 0.1.3 (`engine.api.contract.version`).

**i10 W5 step 11: a class-path source in `engine-host` (implementation, outside the 1.0 promise; no frozen type changes).** `EngineJar.classPath(host, provided)` reads the engines registered by `META-INF/services/...Engine` files on the host's own class path as files (no class loaded), each matched to the descriptor its class file names, with the same codes and API/platform checks as a JAR; `EngineLib.scan(..., classPath)` puts them through the same states. An engine id registered both on the class path and by a JAR of the lib folder is blocked, `ENG-1006`, both sources named. `EngineJar.classLoader()` is the loader that runs the engine classes (the JAR's own, or the host's); `ClassPathSourceTest`.

**i10 W7: `drishti-plugin-kit`, and `DrishtiTools` out of the contract.** New artefact `drishti-plugin-kit` (package `api.pluginkit`, in `drishti-api-bom`; implementation kit, outside the 1.0 promise) holds `HitIndex`, `DatedHitIndex`, `DaySegment`, `DayIndexSettings` and the helpers they need, `Roots`, `DataDir`, `ChannelIo`, `FileReplace` (moved from the framework's drishti-common with their tests, no behaviour change) and `DrishtiTools` (moved from `drishti-plugin-api`, package `api` to `api.pluginkit`). `drishti-plugin-api` drops `tools-net` and `tools-time` (compile dependencies now: rachana-api, engine-api, tools-settings); the enforcer rule, `ContractIsLightTest` and the surface baseline follow.

**i10 W4a: `drishti-analytics-api`.** The kernel-api `pivot` package is deleted (no shim). Frozen, in `api.analytics`: `AggFunction`, `Kind`, `Batch`, `ModelQuery`
(the former framework `QueryRequest`, word for word; its JSON reader stays in the framework as `ModelQueryJson`), `ModelQueryPort`, `SecuredContext`. Preview, in
`api.analytics.preview`: `CellKey`, `CellSet`, `Partials`, `AggregationPlan`, `Dim`, `PivotView`, `PivotProvider`, `PivotSourceProvider`, `FigureSource`, `Viewer`, `Windows`.

**i10 W3: `drishti-plugin-api` is the contract only.** Its helpers (FileReplace, FileMaps, MappedIdFile, IdMapFolder, DatedHitIndex, HitIndex, DaySegment, ChannelIo, Roots, KernelMemory and the rest of the root helpers; the pool, the lifecycle machine and the resolution implementations) moved to the framework's `drishti-common` with their tests. `SourcePlugin.typeAheadIndex()` answers the new `TypeAheadIndex` (the admin's reload surface). `ComponentStats` carries the window constants. Compile dependencies: rachana-api, engine-api, tools-settings, tools-net, tools-time (before: also tools-codec, tools-concurrent, Jackson databind and YAML); an enforcer rule and `ContractIsLightTest` hold it.

**Part of Drishti i10a, the structure release (2026-12-11).** The extension API, Drishti AI, the platform engines and Rūpaka are products of their own, the server is carved into capability jars, and every Maven coordinate is `com.ash.drishtiplatform.<product>`. The versions that go together (the index repository's `COMPATIBILITY.md`, row `i10a`):

| Product | Version | Tag |
|---|---|---|
| Drishti (framework) | i10a | `v2.9.11.i_10a` |
| Drishti API | 0.9.0 | `v0.9.0` |
| Drishti AI | 0.9.0 | `v0.9.0` |
| Drishti Platform Engines | 0.2.0 | `v0.2.0` |
| Rachana | 1.7.0 | `v1.7.0` |
| Drishti Elements | 3.8.1 | `v3.8.1` |
| Drishti Lake | 0.9.5 | `v0.9.5` |
| Drishti Tools | 1.2.0 | `v1.2.0` |
| GenUI sample | 1.2.2 | `v1.2.2` |
| Drishti Rūpaka | 0.9.0 | `v0.9.0` |
| Drishti Banking | 1.1.0 | `v1.1.0` |
| Drishti Risk | 0.2.5 | `v0.2.5` |
| Drishti Genomics | 0.1.2 | `v0.1.2` |

Known items of i10a (all products): some Python tools tests that start a JVM are load-sensitive (they pass alone); the Rūpaka standalone host is not in i10a (Rūpaka 0.9.0 is the `rupaka` module);
twelve framework mechanisms are covered only through Banking's tests; the Analytics engine is off by default until measured; the cluster Net tests are parked for Drill B (the final i10).

Upgrade: take the i10a tags with `python clone_all.py --release i10a` and `build_all.py` of the index repository (the install order is Tools, Rachana, Lake, Drishti API, Drishti AI, Drishti Platform Engines, then the framework); the steps are in the framework's [Deployment and QA guide](https://github.com/drishti-platform/drishti/blob/v2.9.11.i_10a/docs/DEPLOYMENT_AND_QA_GUIDE.md) (section 4.1) and, on Windows, [WINDOWS_DEPLOYMENT_i10a.md](https://github.com/drishti-platform/drishti/blob/v2.9.11.i_10a/docs/WINDOWS_DEPLOYMENT_i10a.md).

## 0.1.3 (2026-12-03)

Table files and worker progress (i9c, plan i9c-engine-013-arrow). Additive; a 0.1.3 host runs engines built for 0.1.0, 0.1.1 and
0.1.2 unchanged (proved: `engine-sample` built at v0.1.2.1 passes the 0.1.3 kit, 0 failures, loaded through `EngineJarLoader`). Every
artefact is 0.1.3, `engine-api` included: the 0.1.2.1 / 0.1.2 split ends; import `engine-bom` 0.1.3 alone.
What changes for an engine author: the kit gains the check `table files`, only for an engine whose descriptor says `api` 0.1.3 or later,
and the Observability law boots its instance on the kit's sibling context; an engine that passed kit 0.1.2.1 passes kit 0.1.3. An engine
that wants Arrow files asks the host (`context.tableFiles()`); it never links Arrow.

- `engine-api`: `TableFiles` (`write`, `read`, `Written`, `NONE` = `ENG-7006`) and `EngineContext.tableFiles()` (default `NONE`);
  `Worker.call(requestId, op, body, class, control, Progress)` and `Worker.Progress` (default: the call without progress).
- `engine-host`: `Channel` keeps the latest PROGRESS frame of a call and `WorkerSet` hands it to the callback on the calling engine thread
  (the channel used to drop it); `JavaWorker.Reporting` / `Reporter` let a Java worker send PROGRESS; `HostContext.tableFiles(...)`.
- New module `engine-host-arrow` (`com.ash.drishtiplatform.api.engine.host.arrow`): `ArrowTableFiles`, a thin wrapper over the official Arrow Java IPC writer
  and reader (Arrow 19.0.0, Drishti's; one property in `engine-bom`). One child allocator a call under one capped parent
  (`ArrowTableFiles.Root`, or the host's own via `Allocators`), the limit held on the instance's budget; reads land in the 0.1.2 answer
  image format as in-place tables (spill files beside the file, removed at the end; nothing grows with the rows on the heap). New codes
  `ENG-7006` to `ENG-7010` (specification 11.2). `engine-host` stays JDK-only.
- Kit: every instance has table files over one 256 MB Arrow parent made on first use (a JVM without `--add-opens java.base/java.nio` answers
  `ENG-7006` in words; the CLI jar's manifest carries `Add-Opens`); the check `table files`; `links closed` says "Arrow is the host's ...
  `EngineContext.tableFiles()`" for an `org.apache.arrow.` reference; the Observability law uses `o.siblingContext()` (removes the
  PythonKitIT set-aside). Scan rules and `Platform.PREFIXES` are unchanged.
- Guards: only `engine-host-arrow` may name Arrow; its surface baseline; `api-since.txt` gains `TableFiles`, `EngineContext.tableFiles`,
  `Worker$Progress` at 0.1.3.
- Specification 5.4 rule 6, 5.5 (new), 11.2 (`ENG-7006` to `ENG-7010`), 17.5 rule 1.
- Compatibility, final build (by hand, 2026-12-03): `java -jar engine-tck-0.1.3-cli.jar tck run --engine engine-sample-0.1.2.1.jar --cases engine-sample/tck/cases --out <dir>`
  (the JAR built at v0.1.2.1) -> `Passed. 9 cases.`, 0 failed in every group and law.
- Gate fixes: two reads of one file at once no longer share a spill folder or image (a number in each name); a record batch (read) or one
  row (write) over a call's limit is `ENG-7008` LIMIT in words, not `ENG-7007` "ask again" (a write first halves its batch); the
  table-file reservation is documented as direct memory on the budget the host names (not a heap slice).
- Deferred to 0.1.4: E8c (demote small answers evicted for bytes into the spill) and the bounds the review listed (E-L1 to E-L6).
- Not in this lane: compressed table files (refused in words), list columns; a read result is counted when an answer that carries it is
  kept; one that is not kept is not bounded (0.1.4).

## 0.1.2.1 (2026-12-03)

The ask pool and the watchdog (i9c MK-2, plan i9c-kernel-specs 2.1). Additive; `engine-api` is unchanged. The artefacts are 0.1.2.1 except `engine-api`, which stays 0.1.2 (the engine API version); import `engine-bom` 0.1.2.1 or pin the two separately.
There is no separate v0.1.2 tag: 0.1.2.1 is the first release that carries the 0.1.2 content below.
What changes for an engine author: the kit gains the law `interrupt`, so an engine that passed kit 0.1.2 can fail kit 0.1.2.1.

- `engine-host`: `AskPool` (two executors an instance, platform daemon threads `drishti-engine-<id>-ask-N` and `-open-N`, no queue: a full
  pool is `ENG-5001`); `EngineInstance` takes a pool and `request(call, control, onEnd, onLate)`: the call runs on an ask thread, the count
  falls in the task's `finally`, `onEnd` runs once (on the ask thread before the caller returns, or on the caller's when the call never
  started), the caller leaves at the control's deadline (`ENG-5011`) or when interrupted (`ENG-5010`), a late answer reaches `onLate`; a
  request made on an ask thread of the same instance runs inline; without a pool the call runs on the caller's thread as before.
  `EngineInstance.quarantine(code, words)` is `contain`'s quarantine with a code; `admit` answers the stored code. `Watchdog` (no thread of
  its own; the host ticks it): interrupt once at the deadline plus the cancel latency, stuck at the larger of three latencies and 5 s (stack
  logged, instance DEGRADED), quarantine `ENG-5026` at `limits.stuck-requests` (default 2) stuck or one stuck for 60 s. `Sessions` opens on
  the instance's open threads when it has a pool. New file key `limits.stuck-requests`.
- Kit: the lifecycle law gives every instance it boots its own id (`<id>-<n>`) and its own context and worker seat, so an engine that names worker
  sets after its id (the Python engine on the supervisor) no longer gets `ENG-5020` for the second instance.
- Specification 5.3 (an interrupt is a cancellation), 11.2 (`ENG-5026`). Kit law `interrupt` (lifecycle group): an engine that swallows an
  interrupt fails with its own finding.

## 0.1.2 (2026-12-03; not tagged on its own, shipped inside 0.1.2.1)

Answers off the heap (i9c, plan i9c-kernel-specs 1.4). Additive; a 0.1.2 host runs engines built for 0.1.1 and 0.1 unchanged.

- `engine-api`: `Table.inPlace()` (true when the host reads the table's cells from mapped memory; the five array accessors of such a table
  copy the column), `Table.columns()` (the table as `Columns`, a view over the arrays for a heap table), `Columns.list(column, row)` (a list
  cell as a read-only `DoubleBuffer`, null for a null cell).
- `engine-host`: `AnswerFiles` writes an answer's tables to one file in the image format and reads them back in place; `AnswerSpill` spills
  an answer whose heap weight passes a threshold and deletes the file when the cache lets the entry go (the mapping is left to the
  collector, never unmapped by a call); `AnswerCache` weighs an in-place table by its handles, bounds the mapped bytes and the mapped
  entries (`MAX_MAPPED_ENTRIES` 16,384), and reports every entry that leaves through `onEvict`; `ImageFile.openWhole` maps a file once and
  `ImageFile.write(..., durable)` can skip the final force.
- Specification 13 rule 6 and 18 rule 9.
- Hosts must give `AnswerSpill` `KeptImages.Mapper.JDK`, never `HostedEngine::map` (its shared arena is released only by `closeArena`, so no answer mapping would ever be unmapped); the mapper's region must be released by the garbage collector.

## 0.1.1 (2026-12-02)

The artefact version is the engine API version (`EngineApi.VERSION` is read from a filtered resource); engines declaring `api: "0.1.1"` need a 0.1.1 host.

Kit laws (2026-12-01, i9b, plan kit-laws-0.1.1; what changes for an engine author):

- The workbook names its row by key. Besides `OUT_<OUTPUT>_<COLUMN>` per measure (now `Cell.outName(output, column)`, the one place that
  builds the string) it defines `KEY_<OUTPUT>_<KEYCOLUMN>` (`Cell.keyName`) per key column on a cell holding the named row's key value as text
  (`Cell.keyText`). The kit finds the answer row by that key and compares each `OUT_` name with it; there is no fallback to row 0, and a named
  row without a figure while another row has one is refused (specification 8.3 rules 5 and 6). An output without a key has one row and no
  `KEY_` name. The `descriptor` group gains `names` (two pairs that give one name fail).
- An output declares `optional: [ input, ... ]`: the inputs it reads when given and is answered without (`Descriptor.Output.optional`;
  specification 6.2.2, 6.4 rules 1, 10, 11). The absence law answers it (not missing), and the coverage gate requires a case that shows each
  declared input changing the output. The `descriptor` group gains `optional inputs` (an input that is not required and that no output names fails).
- An answer given without a declared optional input says so: `Answers.withoutNote` and `Answers.withoutOptional(answer, descriptor, absent)`
  add `answered without <input>: <output>, <output>` (specification 8.2 rule 5); the kit requires it.
- Migrating an engine: add the `KEY_` names to every workbook (call `Cell.outName` / `Cell.keyName`, no string literal); declare `optional`
  for each input that is not required and is not in `needs` / `needs-any`; wrap the session's answer in `Answers.withoutOptional`.
  Engine kit ITs are red until migrated, by design.

Session grace (2026-12-01, i9b P1): `Sessions` keeps a snapshot used within a grace (`snapshot.grace-seconds`, default 120, 0 none; `Sessions.grace`)
past `hot`: two people on two dates with `hot: 1` no longer close each other's session at every ask. The snapshot leaves at the first use
after the grace; the bytes (`target`, `yieldWarm`, `yieldPinned`, i.e. the memory budget) ignore the grace and close it at once.

Versions and the API floor (i9b M2, M3): `engine-api` 0.1.1, additive: `Session.trim(bytes)`, `EngineBase`, `Columns` and
`InputTable.columns`, `DoubleVectors`/`FloatVectors.length`, `VectorViews.indexed`, `Workers`/`Worker`/`WorkerSpec` and
`EngineContext.workers()`, `Health.with`/`livePaused`/`livePausedOnly`, `Health.State.severity`/`worst`. A descriptor admits
`major.minor.patch`; a 0.1 descriptor keeps loading, a 0.1.1 one is refused by a 0.1 host in words (`ENG-1002`).
`META-INF/drishti-engine/api-since.txt` names the version that added each type or member; the kit proves a descriptor's api is not
below what the JAR's classes use.

Scan and exemptions (i9b M7): the kit's scan is split into contained, deterministic and static state; an exemption file in the JAR
(`META-INF/drishti-engine/scan-exemptions.txt`: class member : reason) only shrinks, and a stale exemption fails. The static rules
(FORBIDDEN) now refuse `Runtime.maxMemory/totalMemory/freeMemory` and the temp-file creators (`File.createTempFile`,
`Files.createTemp*`): engines take their budgets and a work folder from the host.

Host: Java workers and jobs start with `-Djava.io.tmpdir=<their work tmp>`. A JAR that references `System.exit`, `Runtime.exit` or
`Runtime.halt` is refused at discovery (`ENG-1018`; nothing of it runs). Discovery reads services, descriptors and class-file string
constants only; no class is loaded before first creation (`ENG-1003`, `ENG-1004`). `Lifecycles` frees its gate before the waiter
wakes (a transition right after another completed was refused `ENG-5020`). `ENG-5002` says what happened and points to the budget
figures on the engine card. `Budget` is a floor with a loan inside an engines pool; `limits.memory-share`, `snapshot.pinned`,
`limits.start-timeout`; `ENG-1016` for explicit `memory-mb` slices that sum over the pool; `ENG-2010` for a kept image released
while leased or unreadable.

Breaking, host and kit surface (engines are not affected; hosts and kit users are): `EngineJar.Registered` is a class (it was a
record) and loads its engine class lazily; `com.ash.drishtiplatform.api.engine.tck.ClassFiles` moved to `engine-host` (one reader of class files);
`EngineInstance` lifecycle methods are no longer `synchronized`. The api-surface baselines are regenerated.

Rachana pin: 1.3.0 (`kit.provides.rachana` 1.3; `rachana-core` for the kit's EL oracle).

## 0.1.0 (2026-11-30)

i9a lane O (2026-11-29): `Platform.PREFIXES` gains `org.bytedeco.` (JavaCPP and OpenBLAS provided by the host, one copy per JVM, parent-first;
specification 17.1 rule 2, 17.2 rule 4); `EngineJarTest` covers it. The api-surface baseline is unchanged (the constant's type is).

R2 speed (2026-11-28, Drishti lane S2; R2 engine speed design steps 2, 7 and 9):

- `Tables.Builder` checks rows already in the schema's order in one pass and never sorts them (the order columns' arrays resolved once);
  `descriptor()` a constant at constant cost (specification 4.1).
- Kept images (specification 18 rule 8): `EngineContext.kept()`, `Kept`, `Image`, `ImageWriter` (`Kept.NONE`: an image of its own on the
  heap); `engine-host` `KeptImages` (files under the host's folder, written once by plain I/O, mapped part by part through the host's
  `Mapper`, keyed by the host, one builder per key, leased to sessions, released when superseded or over `limits.disk-gb`);
  `VectorViews.doubles`, views that refuse after their lease (`ENG-5024`); the kit's `image` law.
- Prepared dates (specification 7.2 rules 4 to 6, 9.1, 9.3 rules 4 and 5, 11.2): trigger `on: start`, `asks.<name>.prepare`,
  `limits.open-wait-seconds`; `Sessions` opens on a host thread, a caller waits at most its open wait then gets `ENG-5025` with the stage
  (`Control.progress` words, `HostControl.words`), a stale session answers with a note until its successor is ready, `Sessions.states`
  for a host's card.

R2 speed (2026-11-28, Drishti lane S2b):

- A parameter or option of type `int` or `number` may declare `words` (`words: { all: 0 }`): the host replaces a word by its value
  before normalising, so a word and its value are one request and one stamp (specification 3.2). `Descriptor.Typed.words`.
- A trigger's `ask` may be a list of named asks, run in order (`EngineFile.Trigger.asks`; 9.1, 9.3 rule 4): a prepare ask fills the cache
  only for the request it is, so a host prepares each request its pages make.
- An output may declare `needs-any`, optional inputs that supply the same thing two ways (`[ pnl-vector, scenario-pv ]`): the kit's
  `absence` law counts the output as needing an input when it is the last of its alternatives the case gives, and accepts a missing line
  that names any of them (6.2.2, 6.3 rule 1, 12.4). `Descriptor.Output.needsAny`. `descriptor.schema.json` carries both keys.
- An input's stamp names the version read (5.2 rule 8): one form read or not; every read of one version; a read that finds a newer
  version than the session's stamp makes it stale and is refused as `ENG-5025`. The data-version look runs for every running engine,
  trigger or not (9.3 rule 5). A preparation of a stale snapshot runs on its successor, held back from other callers (who keep the
  stale answers, noted) until it ends (7.2 rule 4; `Sessions.lease(.., preparing)`, `Sessions.prepared`).

The repository, milestone E0/E1 of combined i8 (ENGINE_INTEGRATION_DESIGN section 14), built on the accepted decisions EN-1 to EN-55
and the specification's draft 3 (`spec/1/SPEC.md`).

- `engine-api` 0.1, JDK only: `Engine`, `Session`, the capabilities, the host-side interfaces with the EN-46 additions
  (`Inputs.table(input, table)`, `InputTable.offers` and `groups`, `Control.interim`, `EngineContext.peer`), `Batch` as column arrays
  by reference, the values, `Table` and `Tables`, `EngineException`, the descriptor model and its strict YAML reader.
- `engine-host`: `EngineJarLoader`, `EngineJar`, `EngineLib` (lib folder states and words), the compatibility rule and its sentences,
  parameter normalisation, budget, control, context, stamps.
- `engine-tck`: cases, the kit's host, delivery and static scan, descriptor, contracts, sixteen laws, explain and workbook oracles
  (Rachana core, Apache POI), lifecycle, gates, results, report, certificate, `tck run` and `tck bench`, the JUnit harness, and the
  runnable `-cli` JAR.
- `engine-sample`: `wmean` and `group-totals` in one JAR with their cases; the kit and the drop-in tests on the packaged JAR.
- `engine-host` runtime parts (E3, the generic ones): the engine file and its start checks, the certificate, the instance lifecycle, the
  session pool, admission, the answer cache, coalescing, the engine-file template.
- `engine-inputs-files` (rows in memory as a host delivers them; JSONL folders) and `engine-cli` (`engine run`, E5); the kit's inputs
  moved there (one way).
- Rachana 1.0.0 (level 1.2) is the kit's EL oracle. Descriptors name their `product`; a host's `Licence` blocks an engine whose product
  it does not grant (`ENG-1014`, one sentence), beside the version check; the format of the licence file stays pluggable. The exact-path
  option is declared (`forces: exact-path`), and the kit's pushdown law reads the declaration. The specification copy here is amended.
- Engine lifecycle (owner requirement): `Engine` has `init`, `start`, `suspend`, `resume` and `shutdown` (replacing `open` and `close`);
  `LifecycleState` (`NEW`, `INITIALISED`, `RUNNING`, `SUSPENDED`, `FAILED`, `SHUTDOWN`); `EngineInstance` runs the sequence, gates requests
  and sessions to `RUNNING`, drains or cancels calls in flight at suspend (`ENG-5023` "suspended" for new ones), shutdown in any state;
  the kit's lifecycle law (`Lifecycle`) proves it; both sample engines implement it; specification 7.1 rewritten, `ENG-5023` added.
- Engine health and stats (owner requirement): `Engine.health()` (`Health`: `UP`, `DEGRADED`, `DOWN`, `SUSPENDED`, consistent with the lifecycle
  state, reasons in words, `checkedAt`) and `Engine.stats()` (`EngineStats`: requests asked, answered, refused, failed, cancelled; latency
  p50, p95, p99; rows and bytes in and out; cache hits and misses; sessions open; queue depth; last activity; since start and a five-minute
  window); `EngineMeter` records them lock-free; `EngineInstance.health()` and `stats()` correct and guard the engine's answers;
  `HealthBoard` polls, keeps the last answer, aggregates, and reports a pack DEGRADED while an engine it depends on is DOWN or SUSPENDED;
  the kit's observability law (agreement with the lifecycle, bounded time, monotonic counters equal to the kit's requests); both sample
  engines implement both; specification 7.4 to 7.6.
- Guards, launchers per the platform launcher standard, README, LICENSE.
