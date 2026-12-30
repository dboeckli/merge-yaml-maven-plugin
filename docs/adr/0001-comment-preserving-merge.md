# ADR 0001: Comment-preserving YAML merge

## Status

Accepted and implemented for issue #19 via opt-in `preserveComments=true`.

## Context

The plugin parses and dumps YAML with classic SnakeYAML (`SafeConstructor` and `Yaml.dump`). Classic SnakeYAML has no comment model, so YAML comments are lost during the merge. Comments are valuable in Helm values and OpenAPI files.

The default merge path must stay byte-compatible, and the existing merge options (`listMergeStrategy`, `nullHandling`, `keyIgnorePrefix`, `ignoreMissingFiles`, `check`, globs/`baseDir`, Mustache substitution) must keep working. Therefore comment preservation is designed as an opt-in (`preserveComments=true`) on a separate parser/dumper path.

## Decision

Use **SnakeYAML Engine 2.10** (`org.snakeyaml:snakeyaml-engine`) with a node-based merge when `preserveComments=true`:

- Parse each input file into SnakeYAML Engine `Node` trees with `LoadSettings.builder().setParseComments(true)`.
- Merge `MappingNode`, `SequenceNode` and `ScalarNode` trees directly, applying the existing merge semantics and options.
- Emit the merged tree with `DumpSettings.builder().setDumpComments(true)` and `Dump.dumpNode(...)`.
- Keep classic SnakeYAML as default path for `preserveComments=false` (unchanged output and behavior).

### Feasibility spike findings

A throwaway prototype against SnakeYAML Engine 2.10 verified the approach:

- Comment API exists: `LoadSettingsBuilder.setParseComments(true)`, `DumpSettingsBuilder.setDumpComments(true)`, and `Node` exposes `blockComments`, `inLineComments`, and `endComments`.
- Comment attachment is predictable:
  - Full-line comments before a mapping key attach to the key `ScalarNode` as block comments.
  - Inline comments attach to the value node as inline comments.
  - End-of-document comments attach to the root node as end comments.
  - Comments before sequence items attach to the item node.
- Round-trip works: `Composer` + `ParserImpl` + `StreamReader` (settings-first constructors, avoiding deprecated overloads) followed by `Dump.dumpNode(...)` reproduces block, inline and end comments.
- A prototype mapping merge using the rule "later non-empty comment overrides earlier comment; absent later comment keeps earlier comment" produced the expected output: header kept, overridden block comment replaced, earlier inline comment kept when the overlay has none, new key with inline comment added, end comment kept.
- Engine supports `FlowStyle` `AUTO`/`BLOCK`/`FLOW` plus indent/width settings, so existing formatting parameters map directly.

## Consequences

- **YAML version/schema difference:** SnakeYAML Engine 2.10 implements YAML 1.2 and ships Core/JSON/Failsafe schemas only (no YAML 1.1 schema). Plain scalars such as `yes`/`no`/`on`/`off` or timestamps like `2024-01-01` can resolve differently than the default classic SnakeYAML path. This trade-off only applies with `preserveComments=true` and must be documented.
- **Layout differences:** Output formatting, blank lines and quoting may differ slightly from the default path when comments are enabled.
- **Merge logic duplication:** The node-based path must reimplement recursive map merge, list strategies, null handling, key prefix filtering, type conflict errors and Mustache pre-substitution with parity tests against existing options.
- **Out of scope for comment preservation:** anchors/aliases (expanded or not preserved), comments in flow collections, exact blank-line/formatting preservation, complex non-scalar keys.
- The implementation is gated on parity tests plus an opt-in integration test; default ITs remain byte-identical.

## Alternatives considered

- **Classic SnakeYAML:** no comment parsing or dumping support; not viable.
- **Jackson YAML:** no comment-preserving writer; not viable.
- **eo-yaml:** supports comments but implements a YAML subset and is less established; not chosen.
- **Text-based/regex merge:** fragile for nested maps, lists and anchors; rejected.

