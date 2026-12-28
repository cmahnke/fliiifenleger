# Fliiifenleger

![Logo](./Fliiifenleger.svg)

`fliiifenleger` is a Java-based command-line tool for generating and validating static IIIF (International Image Interoperability Framework) images. It can process local image files, create IIIF-compliant tile structures, and validate existing IIIF endpoints.

> **This software comes without any warranty of any kind.** `fliiifenleger` is a platform for experiments — most notably the `ultrahdr` and `c2pa` modules, which explore HDR imaging and digital provenance (background articles are linked in the respective sections below).

## Table of Contents

- [Quick Start](#quick-start)
- [Architecture](#architecture)
- [Prerequisites](#prerequisites)
- [Building from Source](#building-from-source)
- [Installation](#installation)
- [Bootstrap wrapper (bin/fliiifenleger)](#bootstrap-wrapper-binfliiifenleger)
- [Maven Artifacts](#maven-artifacts)
- [Usage](#usage)
- [Commands and Options](#commands-and-options)
- [UltraHDR (gain map) tiling](#ultrahdr-gain-map-tiling)
- [C2PA Content Credentials](#c2pa-content-credentials)
- [Advanced Usage](#advanced-usage)
- [Deployment](#deployment)
- [License](#license)

## Quick Start

```sh
# Clone the repo (https://github.com/cmahnke/fliiifenleger).
git clone https://github.com/cmahnke/fliiifenleger.git
cd fliiifenleger

# Bootstrap wrapper: checks Java/Rust (warn-only), downloads Maven if
# missing, builds the CLI jar on first run, then runs the CLI (IIIF Image
# API 2 by default, info.json validated).
bin/fliiifenleger generate --validate-info \
  -o ./my-iiif-images /path/to/image.jpg

# Inspect the generated Image API description.
cat ./my-iiif-images/info.json
```

Prefer the plain toolchain? Manual build (needs JDK 23+, Maven 3.x and a
Rust toolchain for the WASM codecs; use `-DskipTests` for a faster build
without tests):

```sh
mvn clean package -DskipTests
java -jar cli/target/fliiifenleger-cli.jar generate --validate-info \
  -o ./my-iiif-images /path/to/image.jpg
```

Next steps: try `--iiif-version V3`, the `ultrahdr` / `c2pa` sinks below
(one command each via the wrapper: `bin/fliiifenleger ultrahdr` /
`bin/fliiifenleger c2pa`), or point `validate` at a served endpoint (see
Commands and Options).

## Architecture

The project is a multi-module Maven project (`core`, `wasm-runtime`,
`cli`, `jc2pa`, `ultrahdr`).

1.  **Core Module (`core`)**: This module contains the main business logic for IIIF processing.
    *   `ImageSource`: An interface for reading different source image formats (e.g., `DefaultImageSource`, `JxlImageSource`).
    *   `TileSink`: An interface for writing image tiles to different destinations (e.g., `DefaultTileSink` for the local filesystem).
    *   `ServiceExtension`: A pluggable `info.json` service description (profile/context URIs plus a schema fragment) so schema composition stays extension-agnostic; implemented by the `jc2pa` (C2PA) and `ultrahdr` (HDR) modules.
    *   `Validator`: A pluggable `info.json` semantic check (like `ImageSource` / `TileSink`, discovered via `ServiceLoader`); core ships the generic IIIF rules (`core-context`, `core-v2`), the `jc2pa` (`c2pa`) and `ultrahdr` (`hdr`) modules own their service semantics. The `InfoJsonValidator` facade composes JSON Schema validation with every discovered validator.
    *   `Tiler`: The central class that orchestrates the process of reading a source image, calculating tile layouts, and writing the tiles and `info.json` using a `TileSink`.
    *   `IiifImageReassembler`: A debug/validation utility to reconstruct a full image from a remote IIIF endpoint.
    *   `InfoJsonValidator`: Validates generated or remote `info.json` documents against the bundled JSON Schemas (Image API 2 and 3, plus the HDR/C2PA extensions).

2.  **CLI Module (`cli`)**: This module provides the command-line interface.
    *   It uses the **picocli** library to define commands, subcommands, and options.
    *   The `Main.java` class is the entry point, defining the main `fliiifenleger` command and its subcommands: `generate`, `validate`, and `info`.
    *   Each subcommand is implemented as a `Callable` class that parses its specific options and calls the appropriate logic in the `core` module.

3.  **Codec Modules (`jc2pa`, `ultrahdr`, `wasm-runtime`)**: The C2PA signer and the UltraHDR gain-map codec are pure-Rust libraries compiled to WebAssembly (`wasm32-wasip1`) and executed through the shared `wasm-runtime` layer (pure-JVM Chicory by default, optional GraalWasm). The compiled `.wasm` files are build artifacts, not part of the repo.

The use of `java.util.ServiceLoader` (via `@AutoService`) allows for the dynamic discovery of `ImageSource`, `TileSink`, `Validator`, and `ServiceExtension` implementations at runtime. Each tile's `iiif.region.*` metadata is recorded directly by the `Tiler` for the C2PA and UltraHDR sinks.

## Prerequisites

*   Java JDK 23 or newer to build (the build enforces this; the emitted bytecode targets Java 21, so running needs Java 21+)
*   Apache Maven 3.x
*   Rust toolchain (`cargo` + `rustup`, `wasm32-wasip1` target) to compile the `jc2pa` / `ultrahdr` WASM codecs from source — not needed with `-Dmaven.cargo.skip=true` if prebuilt `.wasm` files are already present
*   No display needed: all tests run headless (`-Djava.awt.headless=true` is set for every test JVM)

### Optional Software

*   **libjxl**: To enable support for JPEG XL (`.jxl`) images, the native `libjxl` library must be installed on your system. This is required for the `JxlImageSource` to function correctly.
    *   On Debian/Ubuntu: `sudo apt-get install libjxl-dev` or `sudo apt-get install libjxl-tools`
    *   On Alpine Linux: `apk add libjxl`
    *   On macOS (with Homebrew): `brew install jpeg-xl`

## Building from Source

1.  **Clone the repository:**
    ```sh
    git clone https://github.com/cmahnke/fliiifenleger.git
    cd fliiifenleger
    ```

2.  **Build the project with Maven:**
    Run the following command from the root directory. This will compile the code, run tests, and create a self-contained executable JAR in `cli/target/`.
    ```sh
    mvn clean package
    ```

    **Useful properties and profiles:**
    * `mvn clean` removes all generated output — every module's `target/`, the staged `.wasm` files in `src/main/resources/wasm/`, the Rust crates' `src/main/rust/target/`, and the CLI's `dependency-reduced-pom.xml` — by plain file deletion, so it always works, with or without cargo on the `PATH`. The next cargo-enabled build then recompiles the WASM codecs from scratch.
    * `-DskipTests` — skip the test suite.
    * `-Dmaven.cargo.skip=true` — do not rebuild the WASM modules (requires previously built `c2pa_wasm.wasm` / `ultrahdr_wasm.wasm` files in the respective `src/main/resources/wasm/` directories; the binaries are build artifacts and not part of the repo). Note: with cargo skipped there is nothing to rebuild from after a `clean`, so iterate with plain `package` (no `clean`); build the `.wasm` files once with cargo enabled first.
    * `-Dmaven.rustup.skip=true` — also skip the rustup target check.
    * `-Dcargo.path` / `-Drustup.path` — override the cargo/rustup binaries (toolchains not on the `PATH`).
    * Maven profiles: `dev` (debug WASM build), `ci` (Rust tests and clippy), `skip-rust` (skip the Rust build, same requirement as `maven.cargo.skip`) — all in the `jc2pa` module.
    * `-Pnative` (root pom): adds the `jxl-wasm` module (jxl-oxide decoder as WASM, reserved for the future GraalVM-native build) to the reactor — it is not built by default.

## Installation

After building, the executable JAR will be located at `cli/target/fliiifenleger-cli.jar`. You can run it directly with `java -jar`.

For convenience, you can create an alias or a shell script to make it easier to run from any directory.

**Example alias for `.bashrc` or `.zshrc`:**
```sh
alias fliiifenleger='java -jar cli/target/fliiifenleger-cli.jar'
```

### Bootstrap wrapper (`bin/fliiifenleger`)

The checked-in wrapper script `bin/fliiifenleger` gets a working CLI from a
fresh clone with as few moving parts as possible. On every invocation it
first looks at the toolchain:

*   **Java** — warn-only if missing or too old. Building needs JDK 23+ (the
    enforcer fails without it, because `.mvn/jvm.config` relies on
    `--sun-misc-unsafe-memory-access`); running a prebuilt jar needs Java
    21+. `JAVA_HOME` is honored when no `java` is on the `PATH`.
*   **Rust / cargo** — warn-only if missing; it is only needed to compile
    the WASM codecs (`jc2pa`, `ultrahdr`). Builds without cargo fall back
    to the prebuilt `.wasm` artifacts in the sources
    (`-Dmaven.cargo.skip=true -Dmaven.rustup.skip=true`); the wrapper only
    fails hard when a build is due and no prebuilt artifacts are present.
*   **Maven** — the first `mvn` on the `PATH` wins; otherwise the official
    Apache distribution is downloaded (tarball, SHA-512 verified;
    `dlcdn.apache.org` first, `archive.apache.org` as fallback for older,
    no-longer-current versions) and unpacked into
    `~/.m2/wrapper/dists/apache-maven-<ver>-bin/<ver>/`.

If `cli/target/fliiifenleger-cli.jar` is missing (or `--rebuild` is given)
the wrapper runs `mvn package -DskipTests` — deliberately without `clean`,
which would force a full WASM rebuild on every invocation — and then
executes the CLI with `--enable-native-access=ALL-UNNAMED` (required for
the JXL imageio plugin's FFM usage, and by the `jxl` source). Everything
except `init`, `cert`, the sink shortcut subcommands (`default`,
`ultrahdr`, `c2pa`) and `--rebuild` is passed through verbatim, so the
CLI's own subcommand help works as usual (`bin/fliiifenleger generate
-h`); the wrapper's own `-h` help lists its subcommands, and the general
bootstrap behavior is carried by the
[`init` subcommand](#the-init-subcommand)
(`bin/fliiifenleger init --help`).

#### The `init` subcommand

`bin/fliiifenleger init` runs the bootstrap once without starting the
CLI: it checks `java`, `cargo` and `openssl` (all warn-only), resolves
Maven — downloading and SHA-512-verifying the Apache distribution when no
`mvn` is on the `PATH` — and builds `cli/target/fliiifenleger-cli.jar`
when it is missing (`--rebuild` forces it). Its `--help` text is the
wrapper's general behavior documentation (tool requirements plus the
`MAVEN_VERSION`, `MAVEN_CACHE`, `OPENSSL_BIN` overrides listed below).

Environment overrides: `MAVEN_VERSION` (default `3.10.0` — dlcdn serves
only current releases, so pinning an older version automatically uses the
archive URL), `MAVEN_CACHE` (default `~/.m2/wrapper/dists`), `OPENSSL_BIN`
and `JAVA_HOME`.

#### The `cert` subcommand

`bin/fliiifenleger cert` generates the throwaway C2PA test chain documented
[below](#signing-with-your-own-certificate) — a self-signed EC P-256 CA
plus an end-entity certificate with a PKCS#8 key, chained in `chain.pem`
(end-entity first; also usable as a trust-anchor bundle):

```sh
bin/fliiifenleger cert --out-dir certs [--cn NAME] [--org NAME] [--days N] [--force]
```

*   Requires `openssl` (or LibreSSL); override the binary with `OPENSSL_BIN`.
*   Output defaults to `./certs` (change with `--out-dir`); existing
    `ca-cert.pem`/`key.pem` refuse to be overwritten without `--force`.
*   The chain is **test-only**: it validates structurally, but not against
    the [C2PA trust list](https://opensource.contentauthenticity.org/docs/conformance/trust-lists).

Feed it straight into signing and validation (see
[Signing with your own certificate](#signing-with-your-own-certificate)):

```sh
bin/fliiifenleger generate --iiif-version V3 --sink c2pa \
  --sink-opt cert=certs/chain.pem --sink-opt key=certs/key.pem \
  --sink-opt alg=es256 \
  -o ./signed-iiif /path/to/image.jpg

bin/fliiifenleger validate --check-c2pa --trust-anchor certs/chain.pem \
  -o reassembled.jpg https://example.com/iiif/2/my-image/info.json
```

#### Sink shortcut subcommands

The wrapper offers one shortcut subcommand per image sink — each is a thin
preset of `generate --sink <name>`:

| Command | Equivalent |
|---|---|
| `bin/fliiifenleger default <args…>` | `generate --sink default <args…>` |
| `bin/fliiifenleger ultrahdr <args…>` | `generate --sink ultrahdr <args…>` |
| `bin/fliiifenleger c2pa [options] <args…>` | `generate --sink c2pa <args…>` with the throwaway test chain wired in |

All remaining arguments are forwarded to `generate` verbatim (`-o OUTDIR`,
`--iiif-version`, `--sink-opt k=v`, …); a forwarded `--sink` is rejected,
because the subcommand already makes that choice. Note that `ultrahdr`
selects the **sink** here — the HDR *source* stays `--source ultrahdr`.

`c2pa` additionally manages the [throwaway test
chain](#the-cert-subcommand):

```sh
bin/fliiifenleger c2pa [--out-dir certs] [--force] [--create-ca] \
  -o ./signed-iiif /path/to/image.jpg
```

*   If `certs/` already holds a complete chain it is **reused with a
    warning**; `--force` wipes and regenerates it. An incomplete chain
    aborts until it is regenerated with `--force` (or `cert --force`).
*   `--create-ca` is accepted as the explicit form of the same behavior —
    the chain is always ensured before generation.
*   Forwarded `cert=`/`key=`/`alg=` sink options are rejected: the command
    binds the chain itself. For full control (real credentials, `tsa`,
    or ephemeral signing without any chain) use plain
    `generate --sink c2pa` — without `cert`/`key` it signs with an
    ephemeral self-signed certificate (see
    [C2PA Content Credentials](#c2pa-content-credentials)).
*   Generation always uses IIIF Image API 3 (`--iiif-version V3` is
    injected unless given): the throwaway chain is a custom trust anchor,
    which can only be advertised as the namespaced `c2pa:trustAnchor`
    property of a V3 `info.json`. A forwarded `--iiif-version V2` is
    rejected; advertise the chain with
    `--sink-opt trust-anchor=<absolute URI>` so clients can verify the
    tiles.
*   Requires `openssl` only when the chain actually has to be created.

Validate the result against the generated anchor:

```sh
bin/fliiifenleger validate --check-c2pa --trust-anchor certs/chain.pem \
  -o reassembled.jpg <info.json-url>
```

## Maven Artifacts

The modules are published as Maven artifacts to
[GitHub Packages](https://github.com/cmahnke/fliiifenleger/packages) —
they are **not** on Maven Central. To consume them, add the repository:

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/cmahnke/fliiifenleger</url>
    </repository>
</repositories>
```

GitHub Packages requires authentication even for downloads, with a server
entry whose `id` matches the repository above (use a personal access token
with `read:packages`):

```xml
<!-- ~/.m2/settings.xml -->
<settings>
    <servers>
        <server>
            <id>github</id>
            <username>YOUR_GITHUB_USERNAME</username>
            <password>YOUR_TOKEN</password>
        </server>
    </servers>
</settings>
```

Then depend on the modules you need (see the packages page for available
versions):

```xml
<dependency>
    <groupId>de.christianmahnke.iiif.fliiifenleger</groupId>
    <artifactId>core</artifactId>
    <version>0.3.0</version>
</dependency>
```

Available artifacts: `core` (tiling logic, schemas, validator), `cli`
(command line), `jc2pa` (C2PA signing), `ultrahdr` (gain-map support),
`wasm-runtime` (shared WASM engine layer).

## Usage

The tool is invoked with a command, followed by its specific options.

```sh
java -jar cli/target/fliiifenleger-cli.jar <command> [options]
```

If you run the command without any subcommand, it will display the main help message.

## Commands and Options

### Global Options

These options can be used with any command.

| Option | Alias | Description | Default |
|---|---|---|---|
| `--log-level <level>` | `-L` | Set the log level. Valid values: `TRACE`, `DEBUG`, `INFO`, `WARN`, `ERROR`. | `INFO` |
| `--help` | `-h` | Show help message and exit. | |
| `--version` | `-V` | Print version information and exit. | |

### `generate`
Generates IIIF tiles from one or more local image files.

**Usage:** `fliiifenleger generate [OPTIONS] <file1> <file2> ...`

| Option | Alias | Description | Default |
|---|---|---|---|
| `--identifier <id>` | `-i` | Set the identifier in the info.json. | `http://localhost:8887/iiif/` |
| `--iiif-version <ver>` | | Set the IIIF **Image API** version. Options: `V2`, `V3`. `V4` is Presentation API only and rejected. | `V2` |
| `--output <dir>` | `-o` | Directory where the IIIF images are generated. | `iiif` |
| `--sink <name>` | | The image sink implementation to use for tiles. Available: `default` (option: `format`), `ultrahdr` (tiles with integrated gain maps), `c2pa` (C2PA-signed tiles). | `default` |
| `--sink-opt <k=v>` | | Set an option for the image sink (e.g., --sink-opt key=value). | |
| `--source <name>` | `-s` | The image source implementation to use. Available: `default`, `ultrahdr` (UltraHDR JPEGs with gain maps), `iiif` (re-tile a remote IIIF image), `jxl` (JPEG XL, needs libjxl), `stacked` (source chain, see Advanced Usage), `filter` (standalone filter, see Advanced Usage). | `default` |
| `--source-opt <k=v>` | | Set an option for the image source (e.g., --source-opt key=value). | |
| `--tile-size <size>` | `-t` | Set the tile size. | `512` |
| `--zoom-levels <num>` | `-z` | Set the number of zoom levels. Set to `0` to auto-calculate. | `0` |
| `--jobs <num>` | `-j` | Tile-generation worker threads per image. Set to `0` for automatic sizing (`-Dtiler.workers`, else available processors). | `0` |
| `--validate-info` | | Validate the generated info.json against the JSON Schema for the requested IIIF version. Fails the generation on mismatch. | off |

**Example:**
```sh
java -jar cli/target/fliiifenleger-cli.jar generate --output ./my-iiif-images /path/to/image1.jpg /path/to/image2.png
```

### `validate`
Validates a IIIF endpoint by reassembling the image from its tiles and saving it to a file.

HDR endpoints are detected automatically from the profile constant in
`info.json` (the `https://christianmahnke.de/iiif/hdr/` feature/service the
tiler writes): their tiles are gain-map JPEGs, so the reassembled output is
a full-resolution **UltraHDR JPEG** (primary + stitched gain map + metadata),
not a tone-mapped SDR image. Non-HDR endpoints reassemble to the plain SDR
image as before. `--format` applies to SDR output; HDR output is always JPEG
(any `--format` value is ignored with a warning).

Any tile that cannot be fetched or decoded is now reported and fails the
validation (exit code 1) instead of silently producing a black region.

**Usage:** `fliiifenleger validate [OPTIONS] <info.json-url|manifest-file-or-url>`

| Option | Alias | Description | Default |
|---|---|---|---|
| `--format <fmt>` | `-f` | Output image format (e.g., jpg, png). SDR only — HDR endpoints always write JPEG. | `jpg` |
| `--output <path>` | `-o` | Required unless `--manifest` is set. Path to save the reassembled image. | |
| `--manifest` | | Validate a IIIF Presentation API manifest (file or URL) instead of reassembling an image. | off |
| `--manifest-version <ver>` | | With `--manifest`: expected Presentation version `auto`, `2`, `3`, `4`. | `auto` |
| `--check-c2pa` | | Check every fetched tile for a C2PA manifest. Exit code 2 if any tile has no (valid) manifest. | |
| `--trust-anchor <pem>` | | With `--check-c2pa`: validate every tile as `Trusted` against the given PEM trust anchor bundle (file). Exit code 2 if any tile is not trusted. Without it, manifest presence suffices. | |
| `--schema <mode>` | | Validate info.json against its JSON Schema before reassembly. Values: `auto` (detect from `@context`), `2`, `3`, `off`. Exit code 1 on mismatch. | `auto` |

**Example:**
```sh
java -jar cli/target/fliiifenleger-cli.jar validate --output reassembled.jpg https://example.com/iiif/2/my-image/info.json

# Validate a Presentation API 4 manifest instead of reassembling tiles
java -jar cli/target/fliiifenleger-cli.jar validate --manifest --manifest-version 4 https://example.com/manifest.json
```

### `info`
Displays information about available components. Sources, sinks and
validators are discovered via `ServiceLoader` (`@AutoService`), so every
module on the classpath appears automatically.

**Usage:** `java -jar cli/target/fliiifenleger-cli.jar info <subcommand>`

*   `list-sources [-v]`: Lists all available image source implementations.
*   `list-sinks [-v]`: Lists all available image sink implementations.
*   `list-validators [-v]`: Lists all available `info.json` validators.
*   `describe-source <name>`: Shows the description and available options of one image source (set via `--source-opt key=value`).
*   `describe-sink <name>`: Shows the description and available options of one image sink (set via `--sink-opt key=value`).
*   `describe-validator <name>`: Shows the description and available options of one validator.

With `-v`/`--verbose`, the list commands also print each entry's
description and options. Every option is described by `name` and
`description`, plus its `default` value, `required` flag and `type` hint
(e.g. `string`, `int`, `uri`, `path`).

**Examples:**
```sh
java -jar cli/target/fliiifenleger-cli.jar info list-sources
java -jar cli/target/fliiifenleger-cli.jar info describe-source stacked
java -jar cli/target/fliiifenleger-cli.jar info describe-sink c2pa
```

### `runtime`
Shows the used WASM runtime and JXL backend: JVM version, whether this is
a GraalVM native image, Chicory/GraalWasm availability, the effective
`-Dwasm.engine`/`-Dwasm.lanes` selection, the `imageio-jxl` reader and the
`jxl-wasm` module presence, and which `jxl` source is registered.

**Example:**
```sh
java -jar cli/target/fliiifenleger-cli.jar runtime
```

### `info.json` validation

`generate --validate-info` validates each generated `info.json` against the
JSON Schema for the requested IIIF version and fails the generation on
mismatch. `validate` checks the remote `info.json` against its schema
(`--schema auto|2|3|off`, default `auto`) before reassembling the tiles.

The base schemas live in `core/src/main/resources/schema/`:
`image-api-2-info.json` and `image-api-3-info.json` (JSON Schema draft
2020-12). They cover the required IIIF properties; service extensions ship
their own schema fragments in their modules
(`jc2pa/src/main/resources/schema/c2pa-service.json`,
`ultrahdr/src/main/resources/schema/hdr-service.json`), which the validator
composes with the V3 base schema via `allOf` (discovered through the
`ServiceExtension` SPI, so core never names an extension). The V3 fragments
constrain only service entries claiming their profile
(`https://christianmahnke.de/iiif/c2pa/`, with optional `trustAnchor`, and
`https://christianmahnke.de/iiif/hdr/`); the V2 schema models extensions as
plain URIs in the embedded profile `supports` list and rejects namespaced
properties such as `trustAnchor`. The matching JSON-LD contexts live next
to the fragments (`jc2pa` / `ultrahdr` `src/main/resources/context/`).
Validation is implemented in `InfoJsonValidator` (core), which composes the
JSON Schema check with every discovered `Validator`: core ships the generic
IIIF rules (a V3 `@context` array must end with the IIIF context; Image
API 2 rejects namespaced properties and enforces the profile level), while
the `jc2pa` module validates C2PA service entries (context presence,
`trustAnchor` URI) and the `ultrahdr` module validates HDR gain-map service
entries (completeness, context presence). On a core-only classpath (no
extension modules), extension service entries validate as generic services.

### Manifest validation and Presentation API 4

`validate --manifest` validates a IIIF Presentation API manifest from a file or
URL (`--manifest-version auto|2|3|4`, default `auto`). It exits 1 on the first
validation failure.

- **V4:** checked against the official IIIF Presentation 4.0 schema set
  (draft 2020-12), plus Java ports of the upstream custom checks
  (duplicate `id` values, IIIF context must be last). V4 is a release
  candidate, so the schemas are not vendored: the `core` build downloads the
  schema directory from the `main` branch of `IIIF/presentation-validator`
  into `core/target/generated-resources/schema/presentation/`. Four `$ref`s
  with wrong casing upstream are normalized during the build so validation
  works on case-sensitive filesystems and in the shaded jar.
- **V3:** checked against the official self-contained IIIF Presentation 3.0
  schema (`schema/presentation/iiif_3_0.json`, draft 07), fetched from the same
  upstream source, plus the remote `id`-matches-URL check.
- Tracking upstream `main` means every Maven build needs network access to
  `codeload.github.com`; there is no local schema fallback.
- **V2:** no official JSON Schema exists; `ManifestValidator` applies
  structural checks of the `sc:Manifest` / `sc:Sequence` / `sc:Canvas` /
  `iiif:ImageService` shape instead.

`IiifManifest` generates V2, V3 **and V4** manifests (`manifest -v V4`). V3
output is now spec-compliant (iiif.io context, language-map `label`/`summary`,
Canvas → AnnotationPage → Annotation with a typed target and ImageService3),
which is a breaking change for consumers relying on the previous shape.
`IIIFVersion.V4` is rejected by all Image API paths (`generate --iiif-version`,
`--validate-info`) because no Image API 4 exists.

## UltraHDR (gain map) tiling

Background: [HDR IIIF](https://christianmahnke.de/en/post/hdr-iiif/).

UltraHDR JPEGs (ISO 21496-1 gain maps, as produced by current smartphones) can
be tiled so that **every tile remains HDR-capable**: the tile's region of the
gain map is cropped alongside the primary image and re-embedded into the tile.

```sh
java -jar cli/target/fliiifenleger-cli.jar generate \
  --source ultrahdr \
  --sink ultrahdr \
  --sink-opt quality=90 --sink-opt gainmap-quality=85 \
  -o ./hdr-iiif /path/to/ultrahdr.jpg
```

The wrapper's `ultrahdr` subcommand is shorthand for the same invocation:

```sh
bin/fliiifenleger ultrahdr \
  --sink-opt quality=90 --sink-opt gainmap-quality=85 \
  -o ./hdr-iiif /path/to/ultrahdr.jpg
```

* `--source ultrahdr` splits the source into primary image, gain map and
  metadata, exposed as an `HdrFrame` carrying the gain map at its native
  (subsampled) resolution; plain JPEGs without a gain map are handled like
  the `default` source (tiles stay SDR).
* `--sink ultrahdr` opts into HDR (`supportsHdr()`), wraps a delegate sink
  and assembles each tile with its gain map and the original metadata.
  The sink crops the gain map itself from the shared frame through the
  tile region (`iiif.region.*` keys), mapping primary coordinates through
  the per-axis primary/gainmap ratio at the tile scale — so subsampled
  (even non-uniformly subsampled) gain maps stay proportional at every
  zoom level.  Tiles from gain-map-less, non-HDR sources pass through
  unchanged.
* True-HDR input without a gain map (e.g. JXL PQ/HLG) gets one derived
  transparently in the sink before assembly (see HDR content transport);
  sources never know about gain maps.  Stacking sinks (e.g. C2PA over
  UltraHDR) advertises both capabilities in `info.json`.
* Options: `delegate` (delegate sink, default `default`), `runtime` (WASM
  engine, default `auto`), `quality` (primary re-encode, default `90`),
  `gainmap-quality` (default `85`), `threads` (parallel assembly lanes,
  default one per available processor, see Parallel WASM lanes).
* The sink advertises HDR capability in `info.json` via
  `https://christianmahnke.de/iiif/hdr/`: a `service` entry (plus
  `extraFeatures` entry and prepended JSON-LD context) for Image API 3, or an
  entry in the embedded profile `supports` list for Image API 2.

**Technical notes:** like C2PA, the gain map codec lives in its own module
(`ultrahdr`): the pure-Rust [`ultrahdr-rs`](https://github.com/imazen/ultrahdr)
codec is compiled to WebAssembly (`wasm32-wasip1`, ~200 KB) and executed
through the shared `wasm-runtime` layer (pure-JVM Chicory by default).  The
two codec modules (`jc2pa`, `ultrahdr`) are independent — each keeps one
live WASM instance per lane (one lane per available processor by default;
see Parallel WASM lanes).

### HDR content transport

`BufferedImage` stays the pixel type of the `ImageSource` / `TileSink`
interfaces, but it can only carry 8-bit SDR (`java.awt` cannot express
PQ/HLG transfers, and every imaging library reads image contents as
SDR).  Full-range HDR therefore travels alongside, never inside, the
image:

* Sources that can provide HDR implement the `HdrSource` capability
  (`getHdrFrame()` → interleaved f32 pixels plus transfer/primaries,
  e.g. the `jxl-wasm` bridge decoding JXL PQ/HLG codestreams, or the
  `ultrahdr` source exposing its split gain map at native resolution
  inside the frame).  A `null` frame means no HDR content.
* Sinks opt in with `supportsHdr()` (default `false`); the `Tiler`
  materializes and attaches the `hdr.*` metadata keys only then, so
  unaware sinks neither see nor pay for HDR — plain SDR tiles, byte
  for byte as before.  The attached frame is shared by reference across
  a source image's tile tasks (built once, read-only).
* The `ultrahdr` sink consumes the frame per tile: carried gain maps are
  cropped to the tile region (see above); true-HDR frames without one
  get a gain map derived in-sink (`HdrGainMapDeriver`: linearize per
  transfer with a 100-nit diffuse anchor, per-channel ratio against the
  delegate-rendered SDR base, log-domain normalize, quarter-resolution
  RGB plane, synthesized ISO metadata following the `ultrahdr-core`
  convention) before WASM assembly.  Gain maps are therefore an
  UltraHDR-sink-only concern — transparent to sources.
* `getImage()` always yields the SDR rendition (clamp + sRGB, TwelveMonkeys-style),
  which is also what validation and reassembly operate on.

There is no standard Java HDR raster type to adopt instead (BoofCV,
ImgLib2 and OpenCV were evaluated: SDR-range conventions, generic
overkill, and JNI natives respectively — the latter unshippable in the
GraalVM-native build this transport targets).

## C2PA Content Credentials

Background: [Digital Provenance](https://christianmahnke.de/en/post/digital-provenance/).

Tiles can be signed with [C2PA](https://c2pa.org/) manifests (Content
Credentials) during generation:

```sh
java -jar cli/target/fliiifenleger-cli.jar generate \
  --sink c2pa \
  --sink-opt cert-name=fliiifenleger \
  -o ./signed-iiif /path/to/image.jpg
```

The wrapper's `c2pa` subcommand is the one-command form: it ensures the
[throwaway test chain](#the-cert-subcommand) — creating it on first use,
reusing it afterwards — and signs every tile against it (see
[Sink shortcut subcommands](#sink-shortcut-subcommands)).

The `c2pa` sink wraps the `default` sink and signs every tile with a
per-tile manifest that contains the tile's region in source-image
coordinates (`org.projektemacher.iiif.region` assertion).

**Options** (via `--sink-opt key=value`):

| Option | Description | Default |
|---|---|---|
| `delegate` | Name of the delegate sink that renders the tiles. | `default` |
| `format` | Tile format. | `jpg` |
| `runtime` | WASM engine: `auto`, `chicory` (pure-JVM, works everywhere), or `graalvm` (requires the GraalVM polyglot artifacts). | `auto` |
| `cert` / `key` | PEM certificate chain and private key files for real signatures. Both must be given together. **Requires `--iiif-version V3`** when the chain anchors in a custom CA — generation fails fast with Image API 2, because the custom trust anchor can only be advertised as the namespaced `c2pa:trustAnchor` property of a V3 `info.json`. | – |
| `alg` | Signing algorithm (`es256`, `ps256`, `ed25519`, …). | `es256` |
| `tsa` | Timestamp authority URL (only with `cert`/`key`). | – |
| `cert-name` | Common name for the ephemeral test certificate (only without `cert`/`key`). | `fliiifenleger` |
| `claim-generator` | Claim generator string written into the manifest. | `fliiifenleger` |
| `trust-anchor` | Absolute URI advertised as `trustAnchor` in the `https://christianmahnke.de/iiif/c2pa/` service entry of a V3 `info.json`. **Requires `--iiif-version V3`** — generation fails fast with Image API 2, which has no place for namespaced options (fixed `@context`). | – |
| `threads` | Parallel signing lanes: `0`/unset follows `-Dwasm.lanes` (default: one per available processor); `1` selects serial execution. | auto |

Every `c2pa` run advertises `https://christianmahnke.de/iiif/c2pa/` in
`info.json`: a `service` entry (plus `extraFeatures` entry and prepended
JSON-LD context) for Image API 3, or an entry in the embedded profile
`supports` list for Image API 2 (ephemeral signing only — `trust-anchor`
and custom-CA signing both require Image API 3).

Without `cert`/`key`, tiles are signed with an **ephemeral self-signed
certificate** — useful for tests and demos, but the manifests will not
validate against any trust list. For production signing, supply a real
certificate chain and private key, and validate against the
[C2PA trust list](https://opensource.contentauthenticity.org/docs/conformance/trust-lists).

### Signing with your own certificate

The wrapper's `cert` subcommand ([Bootstrap wrapper](#bootstrap-wrapper-binfliiifenleger))
creates exactly this throwaway chain — `certs/chain.pem` + `certs/key.pem`
with a single command, and the `c2pa` shortcut subcommand goes one step
further by wiring the chain into generation automatically (see
[Sink shortcut subcommands](#sink-shortcut-subcommands)). The manual
openssl recipe below documents the same steps for reference.

```sh
java -jar cli/target/fliiifenleger-cli.jar generate \
  --iiif-version V3 \
  --sink c2pa \
  --sink-opt cert=chain.pem \
  --sink-opt key=key.pem \
  --sink-opt alg=es256 \
  --sink-opt trust-anchor=https://example.org/certs/chain.pem \
  -o ./signed-iiif /path/to/image.jpg
```

Signing with your own chain produces manifests that validate only against
your custom trust anchor, so the anchor has to be advertised:
`--sink-opt trust-anchor=<absolute URI>` (serving the chain, for example)
writes it as the namespaced `c2pa:trustAnchor` property of the C2PA
service entry — which only an Image API 3 `info.json` can express.
Generation therefore **fails fast with Image API 2 when `cert`/`key` are
configured** (or a `trust-anchor` is given); under Image API 3 a missing
`trust-anchor` URI logs a warning (credentials from a CA on the
[C2PA trust list](https://opensource.contentauthenticity.org/docs/conformance/trust-lists)
need no advertised anchor).

Requirements for `cert` / `key` (checked at signing time — a mismatch
fails with `the certificate is invalid`):

* `cert` is a PEM file holding the certificate chain with the
  end-entity certificate first, followed by the intermediate/CA
  certificate(s).
* `key` is the PEM-encoded (PKCS#8) private key matching the
  end-entity certificate.
* `alg` must match the key type: `es256` for EC P-256 keys (default),
  `ps256` for RSA keys (at least 2048 bit), `ed25519` for Ed25519 keys.
* The end-entity certificate must be X.509v3, currently valid, carry
  the `digitalSignature` key usage and an allowed extended key usage
  (e.g. `emailProtection`), plus subject/authority key identifiers, and
  its subject must contain an organization (`O`) attribute — without it,
  validation misleadingly reports `claimSignature.mismatch`. A bare
  self-signed certificate without this structure is rejected.
* `tsa` optionally adds a trusted timestamp (timestamp authority URL).

A throwaway test chain with openssl (EC P-256, test use only —
production credentials come from a CA on the C2PA trust list):

```sh
# Certificate authority (self-signed).
openssl ecparam -name prime256v1 -genkey -noout -out ca-key.pem
openssl req -x509 -new -nodes -key ca-key.pem -sha256 -days 365 \
  -subj "/CN=fliiifenleger-test-ca/O=fliiifenleger-test" \
  -addext "basicConstraints=critical,CA:true" \
  -addext "keyUsage=critical,keyCertSign,digitalSignature,cRLSign" \
  -addext "subjectKeyIdentifier=hash" \
  -addext "authorityKeyIdentifier=keyid:always" \
  -out ca-cert.pem

# End-entity certificate, signed by the CA (key converted to PKCS#8,
# the format the signer expects).
openssl ecparam -name prime256v1 -genkey -noout -out ee-sec1.pem
openssl pkcs8 -topk8 -nocrypt -in ee-sec1.pem -out key.pem
openssl req -new -key key.pem -subj "/CN=fliiifenleger-test/O=fliiifenleger-test" -out ee.csr
printf "basicConstraints=critical,CA:false\nkeyUsage=critical,digitalSignature\nextendedKeyUsage=emailProtection\nsubjectKeyIdentifier=hash\nauthorityKeyIdentifier=keyid,issuer\n" > ee-ext.cnf
openssl x509 -req -in ee.csr -CA ca-cert.pem -CAkey ca-key.pem -CAcreateserial \
  -days 365 -sha256 -extfile ee-ext.cnf -out ee-cert.pem

# Chain file: end-entity first, then CA.
cat ee-cert.pem ca-cert.pem > chain.pem
```

Then check the result — a single tile with the standalone jar, or a
whole endpoint with `validate --check-c2pa`:

```sh
java -jar jc2pa/target/jc2pa-*-standalone.jar validate image/jpeg <tile>.jpg
java -jar cli/target/fliiifenleger-cli.jar validate --check-c2pa \
  -o reassembled.jpg https://example.com/iiif/2/my-image/info.json
```

Self-signed test chains validate structurally (the manifest is present
and parses) but not against the C2PA trust list. The
`C2paSignWithKeysRoundTripTest` in the `jc2pa` module demonstrates the
same flow programmatically (runtime-generated CA + end-entity,
`signWithKeys`, read back with `C2paReader`).

To validate against your own anchor instead of just checking presence,
pass its PEM bundle — every tile must then report `Trusted` (exit code
2 otherwise):

```sh
java -jar cli/target/fliiifenleger-cli.jar validate --check-c2pa \
  --trust-anchor chain.pem \
  -o reassembled.jpg https://example.com/iiif/2/my-image/info.json
```

Anchors are process-global in the WASM module (like all c2pa-rs
settings): the CLI installs them for the validation run and clears
them afterwards, so repeated validations in one JVM never leak trust
between runs. `C2paTrustAnchorTest` / `ValidateTrustAnchorTest` cover
the trusted, foreign-anchor, and malformed-bundle cases.

**Technical notes:**
* The C2PA functionality lives in the `jc2pa` module: the Rust
  [c2pa-rs](https://github.com/contentauth/c2pa-rs) SDK is compiled to a
  WebAssembly module (`wasm32-wasip1`) and executed on the pure-JVM
  [Chicory](https://chicory.dev/) runtime — no native dependencies.
* On a GraalVM runtime, `--sink-opt runtime=graalvm` (or
  `-Dwasm.engine=graalvm`) switches to GraalWasm; `auto` (default) picks it
  only when running on a GraalVM with the polyglot artifacts present and
  falls back to Chicory otherwise.  The same option exists on the ultrahdr
  side (`--source-opt runtime=…` / `--sink-opt runtime=…`).
* All WASM access is routed through a lane pool with strict thread-instance
  affinity (see Parallel WASM lanes); a single lane behaves exactly like the
  previous dedicated signing thread.
* Known limitation: signing assets that already carry a C2PA manifest store
  can trip a Chicory interpreter edge case (fresh tiles are unaffected).
* The `jc2pa` module is self-contained: `jc2pa-*-standalone.jar` embeds the
  compiled WASM module and offers the same operations from the command line
  (`version`, `read`, `label`, `manifest`, `validate`, `sign`,
  `sign-ephemeral`).

### Parallel WASM lanes

WASM work (C2PA signing, UltraHDR assembly) runs on one lane per available
processor capped at 4 by default; `threads=1` (or `-Dwasm.lanes=1`) selects
serial execution:

```sh
java -jar cli/target/fliiifenleger-cli.jar generate \
  --sink c2pa \
  --sink-opt threads=2 \
  -o ./signed-iiif /path/to/image.jpg
```

`--sink-opt threads=N` exists on both the `c2pa` and `ultrahdr` sinks;
`-Dwasm.lanes=N` sets the default when unset.  Each lane pairs one
interpreter instance with its own thread (instances are fully isolated, so
manifests can't leak across tiles); requests are clamped to the available
processors (and to 2 lanes for GraalWasm).

Tiles themselves are generated per-tile tasks over a worker pool sized by
`--jobs/-j` (`-Dtiler.workers`, default: available processors), so slow
tiles no longer pin a whole scale level behind them.

Measured on a 10-core laptop (`page011.jpg`, 105 tiles, ephemeral C2PA
signatures): serial (`threads=1`) ~26s, `threads=2` ~14–19s at near-equal
CPU, default (4 lanes here) ~12–13s.  Isolated signing throughput scales
near-linearly: 12 distinct 512px tiles 2.6s → 0.7s (3.8×), one 1.4MB
full-size tile 20.4s → 5.7s (3.6×).  Your mileage varies with tile-size mix
(a few huge tiles dominate the tail) and hardware; beyond ~4 lanes
oversubscription burns CPU and memory without wall gains on this machine
(6 lanes: ~13.4s at +38% CPU), hence the default cap — raise it explicitly
for server hardware.

## Advanced Usage

### Chaining Image Processors with `stacked`

The `stacked` source type allows you to chain multiple image sources and manipulators together. This is powerful for applying a sequence of operations, such as applying a filter to a base image before tiling.

Configuration is best done via a YAML file, which you pass to the `generate` command using the `--source-opt` option.

**Usage:**
```sh
java -jar cli/target/fliiifenleger-cli.jar generate \
  -s stacked \
  --source-opt config=path/to/your/config.yaml
```

#### Example YAML Configuration

This example loads a JPEG, applies a sepia filter, and then generates tiles from the filtered image.

`config.yaml`:
```yaml
sources:
  - type: default
    path: /path/to/your/image.jpg
  - type: filter
    options:
      type: sepia
```

### Re-tiling a remote IIIF image (`iiif`)

The `iiif` source fetches an existing IIIF image by its `info.json` URL and re-tiles it locally — useful to mirror or re-generate tiles from a remote endpoint:

```sh
java -jar cli/target/fliiifenleger-cli.jar generate \
  --source iiif -o ./my-iiif \
  https://example.org/iiif/2/my-image/info.json
```

### Standalone filter source (`filter`)

The filters documented below can also be used directly as an image source instead of inside a `stacked` chain:

```sh
java -jar cli/target/fliiifenleger-cli.jar generate \
  --source filter --source-opt type=sepia \
  -o ./filtered /path/to/image.jpg
```

### Available Filters

The `filter` source type can be used within a `stacked` configuration to apply various image effects.

| Filter `type` | Description | Additional Options |
|---|---|---|
| `grayscale` | Converts the image to grayscale. | |
| `invert` | Inverts the colors of the image. | |
| `sepia` | Applies a sepia tone to the image. | |
| `blur` | Applies a box blur. | `blurRadius=<int>` (Default: 3) |
| `posterize` | Reduces the number of colors in the image. | `posterizeLevels=<int>` (Default: 4) |
| `threshold` | Converts the image to black and white based on a luminance threshold. | `thresholdValue=<int>` (Default: 128) |
| `none` | Applies no filter (passes the image through). | |

#### Filter Example with Options

This configuration applies a blur with a radius of 5 pixels.

```yaml
sources:
  - type: default
    path: /path/to/your/image.jpg
  - type: filter
    options:
      type: blur
      blurRadius: 5
```

## Deployment

GitHub Actions workflows publish the Maven artifacts to GitHub Packages:
* `maven.yml` — on every push to `main` it runs the full test suite and
  deploys the `0.x-SNAPSHOT` artifacts; pull requests are only built and
  tested.
* `release.yml` — on a `v*` tag (e.g. `v0.1.0`) it runs the test suite, sets
  the Maven version from the tag, deploys the release artifacts to GitHub
  Packages, attaches the standalone JARs plus the Homebrew tarball
  (`fliiifenleger.tar.gz`, layout `bin/fliiifenleger` +
  `lib/fliiifenleger-cli.jar`, see `packaging/homebrew/`) to the GitHub
  release, builds GraalVM native binaries on Linux (`amd64` + `arm64`,
  `native` matrix job) and attaches those as
  `fliiifenleger-<version>-linux-<arch>.tar.gz`, and publishes the
  Homebrew formula to the `cmahnke/homebrew-fliiifenleger` tap via
  [`homebrew-releaser`](https://github.com/marketplace/actions/homebrew-releaser).
* `maven-site.yml` — publishes the generated Maven site (this documentation)
  to GitHub Pages on every push to `main`.
* `docker.yml` — builds `Dockerfile` (JVM) and `Dockerfile.native`
  (GraalVM native binary, see below) and publishes
  `ghcr.io/cmahnke/fliiifenleger/cli`: on a `v*` tag as `X.Y.Z`, `X.Y` and
  `latest` (with the release version baked into the CLI jar; native images
  carry a `-native` suffix), on `main` as `snapshot` / `snapshot-native`;
  pull requests only validate the build without pushing.
  (`Dockerfile.ubuntu` is local-only, built by no workflow.)

### Changing the project version

The version lives literally in the parent pom plus the `<parent><version>`
reference of every module.  The versions-maven-plugin updates all of them in
one pass:

```sh
mvn --batch-mode org.codehaus.mojo:versions-maven-plugin:2.17.1:set -DnewVersion=0.5.0-SNAPSHOT -DgenerateBackupPoms=false
```

This is the same mechanism the `release.yml` workflow uses (with the tag
version as `-DnewVersion`) before testing and deploying a release.  Snapshot
deploys on `main` need no version change — they publish the current
`0.x-SNAPSHOT` artifacts.

Re-running a release for the same version works out of the box: GitHub
Packages treats release versions as immutable (re-deploying returns
`409 Conflict`), so `release.yml` deletes previously published package
versions of the release before deploying.

### Homebrew

End-user install once a release is published:

```sh
brew tap cmahnke/fliiifenleger
brew install fliiifenleger
fliiifenleger --version
```

The formula installs the shaded CLI JAR into `libexec` with a wrapper
pinned to `openjdk@21` (matching the `release 21` bytecode target) that
keeps `--enable-native-access=ALL-UNNAMED` for the JXL imageio plugin,
and depends on `jpeg-xl` so the `jxl` image source works without extra
setup.  A direct (non-Homebrew) install is the attached
`fliiifenleger.tar.gz`: extract it anywhere and run `bin/fliiifenleger`
(requires Java 21+ on the `PATH`).

Each `v*` release then updates `Formula/fliiifenleger.rb` in the tap
automatically (checksum + URL); no per-release manual steps.

### Native binaries

`mvn -Pnative package` (requires GraalVM 25.4+ as the build JDK — the
enforcer fails fast otherwise, and builder/polyglot versions must match
the pinned 25.4.x artifacts) produces a self-contained `cli/target/fliiifenleger`
binary: no JDK needed at runtime, JXL decodes through the bundled
`jxl-wasm` module (functional but ~5× slower than the native lib), and
Chicory is excluded from the image entirely.

CI builds Linux `amd64`/`arm64` binaries on every `v*` tag (see above);
macOS is served by the JVM artifacts (Homebrew formula), which work on
both Apple Silicon and Intel Macs.

### Native Docker image

`Dockerfile.native` ships the GraalVM native binary instead of the JVM
(see `docker.yml`, tags with a `-native` suffix):

```sh
docker build -f Dockerfile.native -t fliiifenleger:native .
docker run --rm fliiifenleger:native --version
docker run --rm fliiifenleger:native runtime
```

Like the local `-Pnative` build it needs no JDK and no system `libjxl`
at runtime (JXL decodes via the bundled `jxl-wasm` module, WASM runs on
GraalWasm). The binary is linked against **musl** (`-H:UseLibC=musl`,
built with the GraalVM `-muslib` toolchain image — fully-static
`--static` fails this Truffle/GraalWasm workload at image init time),
so the final image is a bare `alpine:3` with just the binary — no JDK,
no glibc. The regular `Dockerfile` stays JVM-based and remains the
default.

## License

Released under the [MIT License](./LICENSE).

Exception: `jc2pa/src/main/rust/src/lib.rs` is derived from Adobe's
[c2pa-js](https://github.com/contentauth/c2pa-js) (`packages/c2pa-wasm`,
itself MIT-licensed) and retains its original Adobe copyright notice.
