---
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. Drishti API. Proprietary: see LICENSE.
name: Drishti API
summary: >-
  How to extend Drishti, one API 1.0 with one version: the module API (drishti-kernel-api) and the plugin/connector SPI (drishti-api) a module or
  connector compiles against, the Module SDK (parent and archetype), the engine API with its kit (TCK) and reference host, and the Python SDK client.
status: 1.0 (within 1.x the promised surfaces only grow)
coordinates:
  groupId: "com.ash.drishtiplatform.framework (drishti-api, drishti-kernel-api), com.ash.drishtiplatform.api.engine (engine-*)"
  bom: com.ash.drishtiplatform.api.engine:drishti-api-bom
java: 25
modules: [drishti-plugin-api, drishti-kernel-api, drishti-analytics-api, drishti-plugin-kit, drishti-module-parent, drishti-module-archetype, engine-api, engine-host, engine-host-arrow, engine-math, engine-processor, engine-inputs-files, engine-tck, engine-cli, engine-sample, engine-guards, drishti-api-bom]
commands: {build: "cd java && ./mvnw clean install", python: "cd python && python3 -m pytest tests"}
consumers: [Drishti (the framework), Drishti Risk, drishti-platform-engines, Banking, Genomics, every module project]
licence: proprietary (LICENSE)
---

# Drishti API

> Part of **Drishti 2027.1**, limited availability (internal and partner sites): [release page](https://github.com/drishti-platform/drishti-platform/releases) · [known limitations](https://github.com/drishti-platform/drishti/blob/main/docs/KNOWN_LIMITATIONS.md).

How to extend Drishti. Everything here is a contract or a kit; the framework implements it and lives in the `drishti` repository.

| Folder | What | Coordinates |
|---|---|---|
| `java/drishti-analytics-api` | the Analytics API: the aggregation function, the model query and its port (frozen at 1.0); the pivot view, plan and provider SPI (package `preview`, outside the promise) | `com.ash.drishtiplatform.api:drishti-analytics-api` |
| `java/drishti-kernel-api` | the module API: what a module codes against (packages `api.kernel.module`, `services`, `home`, `explain`, `function`, `data`, `view`, `health`, `security`, `quality` (data quality state and findings) and more) | `com.ash.drishtiplatform.framework:drishti-kernel-api` |
| `java/drishti-module-parent`, `java/drishti-module-archetype` | the Module SDK: the parent POM a module project inherits and the archetype that starts one | `com.ash.drishtiplatform.framework:*` |
| `java/drishti-api` (artefact `drishti-plugin-api`) | the plugin and connector SPI and the shared types it uses (`SourcePlugin`, `EntityRef`, errors, lifecycle, resolution, pools); also `Extensions` and `NumberText`, the two helpers the module API needs | `com.ash.drishtiplatform.framework:drishti-api` |
| `java/engine-*` | the engine API, its kit (TCK), the reference host the kit runs on, the command line and the sample | `com.ash.drishtiplatform.api.engine:*` |
| `python/` | the Python client: `drishti_client.py` (REST) and `drishti_flight.py` (Arrow Flight), one file each; the Python SDK `drishti_sdk/` (settings, version; frozen names in `surface.txt`); package metadata in `pyproject.toml` (`drishti-client`) | |
| `spec/` | the engine specification (`spec/1`), the published HTTP surface (`spec/http/surface-1.0.txt`) and the module manifest's `actions:`, `reads:` and `apps:` schemas (`spec/module/actions.schema.json`, `spec/module/reads.schema.json`, `spec/module/apps.schema.json`) | |

Install the Python client only if you want it: `pip install ./python` (add `[flight]` for Arrow Flight, `[pandas]` for `to_pandas`). Drishti never installs it.

Every artefact carries one version (within 1.x the promised surfaces only grow; [spec/http/README.md](spec/http/README.md) says it for the routes). The engine API contract version that descriptors name (`api:`) is a separate number (`engine.api.contract.version` in `java/pom.xml`).
Not here: the Lake storage API, the Rachana Sutra and Data Protocol, Elements and Drishti AI (each stays with its product), and the implementation of the
module runtime, the data engine and the engine binding (they stay in the framework).

The pins of Drishti Tools, Rachana, Lake, Arrow and Apache POI are in `java/pom.xml`; the versions that go together are in the index repository's [COMPATIBILITY.md](https://github.com/drishti-platform/drishti-platform/blob/main/COMPATIBILITY.md). What changed when: [CHANGELOG.md](CHANGELOG.md).

Build order: tools, Rachana, Lake, **drishti-api**, then the framework (`mvnw` in `java/` installs every artefact).

## Where to start

| You want to | Start with |
|---|---|
| write a module (a pack, pages, functions, a connector) | the Module SDK: generate a project from `java/drishti-module-archetype`, which inherits `drishti-module-parent` and carries its own `docs/guide.md` and `docs/tutorial.md` |
| write a source plugin or connector | `drishti-plugin-api` (and, for the type-ahead and day index, `drishti-plugin-kit`) |
| write a compute engine | [Engine API and kit](#engine-api-and-kit) below and [spec/1/SPEC.md](spec/1/SPEC.md) |
| call a running Drishti from a script or notebook | the Python client below |


## Version 1.4.0

Drishti API 1.4.0 is the API of Drishti s16 (framework 2.9.11.i16), built with Rachana 1.13.0, Drishti Math 0.4.0 and Drishti Tools 1.3.1. For a module author
(all previews, outside the 1.x promise):

- **Scheduled jobs** (`preview.Jobs`, `JobDefinition`) and the server's one schedule reader (`preview.ScheduleTexts`).
- **Service actions and published reads**, **job, upload and notice contracts** (level 1.13) and `once:` on an action contract; `preview.Notices`
  raises a notice kind the manifest declares.
- The HTTP surface lists the Drishti Jobs administration routes and the live lookup routes.
- A new module from the archetype is built for Drishti Elements 5.3 (`elements: ">=5.3 <6"`).

## API 1.0: what is promised

API 1.0 is three surfaces, each pinned by a file a test keeps equal to the code:

| Surface | Pin | Kept by |
|---|---|---|
| Java: the plugin SPI, the module API, the Analytics API and the engine API | `drishti-api-surface.txt`, `kernel-api-surface.txt` (and `-1.0`), `analytics-api-surface.txt`, each engine module's `api-surface.txt` | `ApiSurfaceTest` of each module |
| Python: the distribution `drishti-client` (one wheel), `drishti_sdk.settings`, `drishti_sdk.version`, and `DrishtiError` and `entity_path` of `drishti_sdk.client` | `python/drishti_sdk/surface.txt` | `python/tests/test_sdk_surface.py` |
| HTTP: every route under `/api/v1` with its stability | `spec/http/surface-1.0.txt` ([spec/http/README.md](spec/http/README.md)) | the framework's `HttpSurfaceGuardTest` |
| a module's action contracts (`actions:` in `module.yaml`; `form:` or `handler:` targets) | `spec/module/actions.schema.json`, read by `preview.ActionContract`, `preview.ActionInput`; handlers implement `preview.ActionHandler` (preview) | `ActionContractTest`, `ActionInputTest` |
| a module's published reads (`reads:` in `module.yaml`) | `spec/module/reads.schema.json`, read by `preview.ReadContract`; providers implement `preview.ReadProvider` (preview) | `ReadContractTest` |
| a module's promoted applications (`apps:` in `module.yaml`) | `spec/module/apps.schema.json` (names only; the server reads the folders) | the server's module verifier tests |

Within 1.x a name or route of the promise is never removed or changed; a minor release only adds. **Outside the promise:** the `…preview`
packages (`SqlAggFunction`, the pivot SPI), the kernel API's package `preview` (`Freshness`), HTTP routes marked `preview` (the declared-table endpoints among them) or `console`, the
rest of `drishti_sdk.client` (a transport for the console), `drishti_sdk._launcher` (the framework's two launchers only), and the engine contract level (`api:` in a descriptor), which keeps its own
number.

## Engine API and kit

**Engines by contract, proven with a JDK only.**

An engine is a JAR made somewhere else. It compiles against `engine-api` (no dependency but the JDK) and, if it wants them, the
family libraries; its kit runs on a laptop with a JDK; a host built before it loads it from its lib folder by `ServiceLoader`, checks
the versions it was built against, refuses in one sentence what does not fit, and binds it by configuration. No engine is compiled
into a host, and adding or upgrading one needs no host build. The normative text is [spec/1/SPEC.md](spec/1/SPEC.md) (draft 4); the
reasoning and the Drishti side are in Drishti's `docs/plans/ENGINE_INTEGRATION_DESIGN.md`.

## Modules

| Module | Package | What it holds | Depends on |
|---|---|---|---|
| `engine-api` | `com.ash.drishtiplatform.api.engine`, `com.ash.drishtiplatform.api.engine.text` | `Engine` and `Session` (two interfaces, eight methods); the capabilities `Explaining`, `Incremental`, `Partitioned`, `Assembling`; `EngineBase` (the shared lifecycle, health and stats); what a host provides: `EngineContext` (with `peer` and `stamp`), `Inputs` (open tables, the grouped scan), `InputTable`, `Batch` (column arrays by reference), `VectorSink`, `Control` (with `interim`), `MemoryBudget`, `Supplier`; worker processes (`Workers`, `Worker`, `WorkerSpec`); the host's table files (`TableFiles`); the kept image and its build (`Kept`, `ImageWriter`, with `scratch(name, width)` giving `Scratch`: float64 rows for one build, held in the host's memory and read in place); declared functions (`Functions`, the host's catalogue of the functions a pack declares, with `FunctionInfo` and `FunctionResult`; a call may hand a `MappedInput` and answer columns that are mapped); frames (`Frames` with `EngineContext.frames()`: a plan as text, run by the host over a table or a mapped Arrow file, answering `FrameResult`); values (`Request`, `Visibility`, `Filter`, `Answer`, `Missing`, `Stamp`, `Explanation`, `Step`, `Changes`, `Shard`, `Partial`); `Table` and `Tables`; `EngineException` with `ENG-` codes; the descriptor model and its strict reader (`Descriptor`, `Descriptors`, `StrictYaml`, `Canonical`) | the JDK only |
| `engine-host` | `com.ash.drishtiplatform.api.engine.host` | what every host shares: `EngineJarLoader` (one loader per JAR, platform packages parent-first, everything else child-only), `EngineJar` (registrations matched to descriptors, built-against checks), `PythonEngines` (a module's Python engines with no JAR: its files checked, hashed into one digest and pinned like a JAR), `EngineLib` (a lib folder read at start: `running`, `off`, `not configured`, `not installed`, `blocked`, each with its words), `Versions` and `Provided` (the one compatibility rule), `Params` (normalisation, `ENG-3001` to `ENG-3003`), `Budget`, `HostControl`, `HostContext`, `Stamping`; the host runtime's generic parts: `EngineFile` (the engine file of section 9, read strictly and held against the descriptor), `StartChecks` (section 9.4: pin, trust, certificate, isolation), `Certificate`, `EngineInstance` (the lifecycle), `Sessions` (one per key, hot, least recently used, stale), `Admission` (`ENG-5001`), `AnswerCache` (by stamp), `Coalescer` (quiet, max-wait), `EngineTemplate`; the kept images and their build queue: `KeptImages` (one build per key, followers wait at most their bound), `KeptDisk` (the kept files bounded by bytes on disk and by dates, least recently used first), `ScratchFile` and `BuildQueue` (builds at once by cores, by each engine's learned memory fit and by a cap; first in, first out; a caller that must wait is told `ENG-5025` with its place) | `engine-api` |
| `engine-host-arrow` | `com.ash.drishtiplatform.api.engine.host.arrow` | the host's table files (`TableFiles`): `ArrowTableFiles`, a thin wrapper over the official Arrow Java IPC writer and reader; one child allocator a call under one capped parent, the limit held on the instance's budget; reads land in the answer image format as in-place tables. Host side only: an engine never links Arrow | `engine-api`, `engine-host`, Arrow |
| `engine-math` | `com.ash.drishtiplatform.api.engine.math` | the engine-kit adapter to Drishti Math: `MathViews` reads host vectors and columns as Drishti Math views, zero copy, following the engine lease. Host provided | `engine-api`, `math-core` (provided) |
| `engine-processor` | `com.ash.drishtiplatform.api.engine.processor` | the annotation processor of declared functions: writes `META-INF/drishti-engine/functions.idx`, refuses a malformed declaration at compile time. JDK only; named in `annotationProcessorPaths` | none |
| `engine-inputs-files` | `com.ash.drishtiplatform.api.engine.inputs` | inputs with no host, for tests, the kit and the command line (never inside a host): `RowInputs` (rows in memory delivered as a host would: batch size, order, the viewer's rows, grouped scans through a given evaluator, reused and poisoned arrays) and `JsonlFiles` (a folder of `<input>.jsonl[.gz]`, with a column map) | `engine-api` |
| `engine-tck` | `com.ash.drishtiplatform.api.engine.tck` | the kit: case files (`Cases`), the kit's host and in-memory inputs, the delivery group and static scan (`Delivery`, `ClassFiles`), the descriptor, contracts and lifecycle groups (`Checks`), the sixteen laws (`Laws`) and the laws of declared functions (`FunctionLaws`: the merge law over contiguous parts and the no-copy rule), explanations recomputed by Rachana's evaluator and workbooks recalculated by Apache POI (`ExplainCheck`), the gates (`Gates`), the run and its files (`KitRun`: `results.jsonl`, `report.md`, the certificate), the benchmark run (`Bench`), the command (`Main`), and the JUnit harness (`EngineHarness`). Also built as `engine-tck-<v>-cli.jar`, runnable with a JDK only | `engine-host`, drishti-tools, Rachana core, Apache POI |
| `engine-cli` | `com.ash.drishtiplatform.api.engine.cli` | `engine run`: any engine JAR over a folder of JSONL files with no host; tables as JSONL, the answer and its stamp, an explanation and the workbook out. Also built as `engine-cli-<v>-cli.jar` | `engine-host`, `engine-inputs-files`, `tools-xlsx` |
| `engine-sample` | `com.ash.drishtiplatform.api.sample.engines` | one JAR, two example engines built the way any engine is: `wmean` (the specification's worked example: explain, workbook, incremental, partition, what-if, progressive) and `group-totals` (read as the caller, grouped at the source, `force-fixed-order`); its kit cases under `tck/cases`; its kit and the drop-in tests run on the packaged JAR in this build | `engine-api`, `tools-xlsx` (both provided) |
| `engine-guards` | | the repository's rules, as tests (below), and the two architecture scans the framework calls too (`OneHealthShapeScan`, `EngineTablesReadInPlaceScan`: one scan, called from both repositories) | |
| `java/drishti-plugin-kit` (artefact `drishti-plugin-kit`) | **implementation kit, outside the 1.0 promise**: the helpers a plugin author needs without the framework: `HitIndex`, `DatedHitIndex`, `DaySegment`, `DayIndexSettings` (the type-ahead and day index), the helpers they need (`Roots`, `DataDir`, `ChannelIo`, `FileReplace`) and `DrishtiTools` (the settings file, TLS, outbound proxy and load guard, on Drishti Tools). Depends on the plugin API and Drishti Tools only; package `api.pluginkit` | |
| `engine-bom` (artefact `drishti-api-bom`) | | the versions of every module, `engine-api` included: the artefact version, and Arrow for the host side (the engine API contract version is `engine.api.contract.version`) | |

## The kit

```text
java -jar engine-tck-<version>-cli.jar tck run   --engine engine-sample-<version>.jar --cases java/engine-sample/tck/cases --out target/kit
java -jar engine-tck-<version>-cli.jar tck bench --engine engine-sample-<version>.jar --cases java/engine-sample/tck/cases --out target/bench.jsonl
```

It needs a JDK 25 and nothing else: no host, no network, no Drishti artifact. It opens the JAR through the same `EngineJarLoader` a host
uses, so what passes here loads there. A run writes, per engine, `results.jsonl` (one line per case, law and check; no timing, so two
runs give the same bytes), `report.md`, and, when everything held, `<jar>.certificate.json`.

| Group | What it proves |
|---|---|
| delivery | the JAR loads through `EngineJarLoader`; registrations and descriptors agree; no platform class bundled; every class reference resolves in the JAR, the platform packages or the JDK; the descriptor states the API and family versions the JAR references; no host type named |
| scan | no network, process, exit, thread or executor, clock, environment, unseeded random or reflection call; no mutable static state (a lint, not a sandbox) |
| descriptor | the schema's rules (at read) and those it cannot say (section 6.4); `Engine.descriptor()` equals the file; capabilities equal the interfaces |
| contracts | a recording `Inputs` refuses undeclared columns; tables in the order asked, each exactly its output's schema, no NaN in a non-null number |
| cases | each case's `expect`, doubles by raw bits |
| laws | repeat, threads, batching, order, filter-equivalence, interleaving, incremental, additivity, absence, seed, explain, overlay, pushdown, interim, isolation (binding: an engine that lists `process` fails this kit) |
| explain | every measure cell explained; every formula recomputed by Rachana's evaluator; the workbook's defined names recalculated by Apache POI and equal to the cells; cached values equal; the same bytes twice |
| lifecycle | init, start, suspend, resume and shutdown: every legal transition, illegal ones `ENG-5020`, a suspended engine `ENG-5023` and suspend then resume keep answers bit-identical and cheap; shutdown is harmless twice and leaves no thread or file; a closed session holds nothing; two instances apart; cancel and deadline within the declared latency; a one-byte budget is `ENG-5002` in words and the engine stays usable |
| gates | cases (at least one case names the engine: a run that matches none fails); coverage (outputs, enumerated values, every declared column read, own codes, `NOT_FOUND` per required input); additive only (`--previous`); oracles (every case has a `source`); stable (the run twice, one set of lines) |

The **harness** is for an author's own unit tests: `EngineHarness.of(MyEngine.class).snapshot(..).rows(input, rows).open()` gives a
session to ask, explain and apply changes to, with no JAR and no case file. `EngineHarness.kit(MyEngine.class, cases, out)` runs every
group but delivery on the class path.

**An engine with no case fails the kit** (`gates / cases`): a run that matches no case proves nothing, and there is no third verdict. Add a
case file under the cases folder (`<engine>/<suite>.yaml`) whose `engine:` is the descriptor's id. A package released before this rule may carry
engines with no case: check the ones that have cases one at a time with Drishti's `module kit --id <engine>`, and add the missing cases at the
package's next release.

## Writing an engine

1. Write the descriptor at `src/main/resources/META-INF/drishti-engine/<id>.engine.yaml` (`product:` the product id a licence grants; `api:` the engine API version it is built against (`engine.api.contract.version`); `platform:` for each family
   library the JAR references).
2. Implement `Engine` and `Session` (and a capability per need); register the class in
   `META-INF/services/com.ash.drishtiplatform.api.engine.Engine`. The constructor does no work; `descriptor()` is `Descriptors.of(MyEngine.class, "<id>")`.
3. Build with `engine-api` (and any family library) in scope `provided`, private libraries merged into the JAR, and the manifest entry
   `Engine-Api:` the same version. `engine-sample/pom.xml` is the template.
4. Unit-test on the harness; write cases under `tck/cases/<id>/`; run the kit on the packaged JAR (`engine-sample` does it with
   failsafe: `SampleKitIT`).

## The rules (engine-guards)

| Guard | Rule |
|---|---|
| `EngineApiHasNoDependencyTest` | engine-api's POM names no dependency and its sources import the JDK and `com.ash.drishtiplatform.api.engine` only; engine-host adds engine-api and nothing else |
| `NamesNoHostTest` | no source, resource or case names `com.ash.drishtiplatform.framework`, a `drishti.` setting, Spring or a servlet type (the kit's list of host types it refuses is the one exemption) |
| `ApiSurfaceTest` | `java/<module>/api-surface.txt` is the module's public surface; it only grows within a major (`-Dengine.api.surface.write=true` rewrites it in the same commit) |
| `OneHealthShapeGuardTest`, `EngineTablesReadInPlaceGuardTest` | one health shape (`Health`, always through `HealthCalls`); no whole-column array read of a table outside the engine library. The scans (`guards.scan`) are the framework's too |
| `NoMutableStaticsTest` | no static field that is not final, and no static final array or mutable collection, in any module |
| `LicenceHeaderAndLineCapTest` | the copyright header on every source; 2,500 lines at most (the family's one constant, from the tools guard kit) |
| `LaunchersTest` | the IDE launchers follow the platform launcher standard and the workspace mirrors them |

The reactor also bans, in any scope, `com.ash.drishtiplatform.framework*`, Spring and servlet artifacts (enforcer).

## Install and build

The family installs in this order: **Drishti Tools (tag) -> Rachana (tag) -> Drishti Lake (tag) -> Drishti API -> Drishti**. A
consumer builds against a released tag installed into `~/.m2/repository/com/ash/drishtiplatform/api/engine/`, never against a branch.

```text
cd java && ./mvnw clean verify                          # JDK 25: every module, the kit on the sample JAR, the drop-in tests, the guards
git checkout vX.Y.Z && cd java && ./mvnw clean install -DskipTests     # install a release (tag only)
```

## Build and run in the IDE

Launchers live in `run-configs/` (IntelliJ IDEA: open the repository root and link `java/pom.xml`, JDK 25 as the project SDK; VS Code: open `drishti-api.code-workspace`, which carries the same names as tasks and launch configurations; PyCharm: open the repository root and mark `python/` as sources for the Python client, which needs no dependency). The two kit launchers read the sample JAR that `Engine: build all` packages under `java/engine-sample/target/`.

| Launcher | What it does |
|---|---|
| `Engine: build all` | every module, no tests |
| `Engine: test` | the full build with every test, the sample's kit and the guards |
| `Engine: check guards` | the guards only |
| `Engine: maintain API surface (rewrite)` | rewrites the `api-surface.txt` files (additions) |
| `Engine: install release (tag only)` | the jars into the local repository, on a release tag only |
| `Engine: run kit (sample)` | the kit's command on the sample JAR (Debug works on it) |
| `Engine: bench kit (sample)` | the benchmark run on the sample's reference asks |

## Engine obligations

Every engine, and every pack and connector the host runs, implements the five lifecycle methods (`init`, `start`, `suspend`, `resume`,
`shutdown`; specification 7.1) and two observability methods: `health()` (UP, DEGRADED, DOWN or SUSPENDED, in agreement with the lifecycle,
reasons in words; 7.4) and `stats()` (typed counters: requests by outcome, latency p50/p95/p99, rows, bytes, caches, sessions, queue,
last activity; 7.5). Both are cheap, never block and never do I/O; `EngineMeter` records the counters. The kit's observability law
proves them. Every engine in drishti-platform-engines and in drishti-risk implements both.

## Python client

`python/drishti_client.py` reads a running Drishti over REST with the standard library only; `python/drishti_flight.py` reads over Arrow Flight and needs `pyarrow` (the `flight` extra); `Drishti.to_pandas` needs `pandas` (the `pandas` extra). Python 3.10 or later; install into the interpreter you choose, Drishti never makes an environment.

```text
cd python && python3 -m pytest tests     # the REST and Arrow Flight clients, the SDK and its frozen surface
```

### Python SDK

`python/drishti_sdk/` is what the framework's console and tools and an application written on Drishti import: `drishti_sdk.settings`
(the settings files' format, profiles, the server's address, and the layers of one install: `base.ini`, `<app>.ini`, `secrets.ini` from
`DRISHTI_ENVS`) and `drishti_sdk.version` (the product version from `.mvn/maven.config`). Both are standard library only. What only the
framework's launchers read (`--settings`, `--profile`, the retired names of the server's address, the trust rule of the launch roots) is
`drishti_sdk._launcher`, outside the promise. The framework takes the package as a pinned wheel (`lib/api-wheel.pin`, `lib/wheels`), as it
takes Drishti Lake's: build it with `uv build --wheel --offline python` (hatchling 1.32.3; two builds give the same bytes). `drishti_sdk.client` holds `DrishtiError` and `entity_path`, which `drishti_client.py`
imports (keep `drishti_sdk/` beside it when you copy the client). The frozen names and signatures are listed in `python/drishti_sdk/surface.txt`;
`tests/test_sdk_surface.py` keeps the two equal (`--write` adds a new name; a removed or changed name is a break).

## Licence

See [LICENSE](LICENSE).
