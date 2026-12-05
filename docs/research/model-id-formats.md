# How the same model's id differs across AI presets' model lists

Research for [#318](https://github.com/Cereal-Automation/desktop-client/issues/318). Builds on
[#248](https://github.com/Cereal-Automation/desktop-client/issues/248)
([`docs/research/ai-model-lists.md`](https://github.com/Cereal-Automation/desktop-client/blob/research/ai-model-lists/docs/research/ai-model-lists.md)),
which covered dates, prices and names, and on the keyed Gemini check in
[#250](https://github.com/Cereal-Automation/desktop-client/issues/250).
Gathered 2026-12-05 from provider docs, provider source code, and the live public OpenRouter list
(471 entries). This file reports facts only. It does not pick a matching rule.

## What the client does to ids today

- `LlmHttp.toChatModel` (`infrastructure/data/datasource/network/llm/LlmHttp.kt`, line 118 on master) runs
  `string("id")?.removePrefix("models/")` on **every** preset's list, not just Gemini's. No other change is
  made: case, vendor prefixes, suffixes and tags are kept as sent. Covered by
  `LlmProviderListModelsTest` (`models/gemini-3.8-flash` → `gemini-3.8-flash`).
- `LlmPreset.defaultModel` matches the preset's own `model` by exact `id ==`. It skips `openrouter/*` ids
  when picking a default.

## One model, five spellings

The examples below are real ids, from the sources cited per preset.

| Model | Anthropic | OpenAI | OpenRouter `id` | OpenRouter `canonical_slug` | Gemini (after strip) | Ollama |
|---|---|---|---|---|---|---|
| Claude Haiku 5.5 | `claude-haiku-5-5` | — | `anthropic/claude-haiku-5.5` | `anthropic/claude-haiku-5.5-20261007` | — | — |
| Claude Haiku 4.5 | `claude-haiku-4-5-20251001` (alias `claude-haiku-4-5` accepted, see below) | — | `anthropic/claude-haiku-4.5` | `anthropic/claude-4.5-haiku-20251001` | — | — |
| Claude Sonnet 4.6 | `claude-sonnet-4-6` | — | `anthropic/claude-sonnet-4.6` | `anthropic/claude-4.6-sonnet-20260217` | — | — |
| GPT-5 | — | `gpt-5` (+ snapshot `gpt-5-2025-08-07`) | `openai/gpt-5` | `openai/gpt-5-2025-08-07` | — | — |
| GPT-6.1 Terra | — | `gpt-6.1-terra` | `openai/gpt-6.1-terra` | `openai/gpt-6.1-terra-20261026` | — | — |
| gpt-oss 120B | — | — | `openai/gpt-oss-120b` | | — | `gpt-oss:120b`, `gpt-oss:120b-cloud` |
| Gemini 3.8 Flash | — | — | `google/gemini-3.8-flash` | `google/gemini-3.8-flash-20260902` | `gemini-3.8-flash` (sent as `models/gemini-3.8-flash`) | — |
| Gemma 3 27B | — | — | `google/gemma-3-27b-it` | | (`gemma-3-27b-it` on the native API) | `gemma3:27b` |
| Llama 3.1 8B | — | — | `meta-llama/llama-3.1-8b-instruct` | | — | `llama3.1:8b` |

## Per preset

### Anthropic (`https://api.anthropic.com/v1`)

Sources: [Model IDs and versioning](https://platform.claude.com/docs/en/about-claude/models/model-ids-and-versions),
[Models overview](https://platform.claude.com/docs/en/models/overview),
[List Models](https://platform.claude.com/docs/en/api/models/list).

- **4.6 generation and later**: dateless `claude-{name}-{major}[-{minor}]`, hyphen between major and minor:
  `claude-haiku-5-5`, `claude-opus-5-5`, `claude-sonnet-5`, `claude-opus-4-8`. The docs say this dateless id
  "is not an alias. It is the snapshot." A new version ships under a new id.
- **Before 4.6**: dated `claude-{name}-{major}-{minor}-{YYYYMMDD}`, e.g. `claude-haiku-4-5-20251001`. The
  Claude API also accepts the shorter alias `claude-haiku-4-5`, which "points to the most recent dated
  snapshot for its minor version".
- **What the list returns**: the reference documents only `id: "Unique model identifier"` and its example
  shows `claude-opus-5-5`. It does not say whether pre-4.6 aliases appear in the list. Earlier example
  responses on that page showed dated ids only, so expect `claude-haiku-4-5-20251001` in the list and **not**
  `claude-haiku-4-5`. Unverified with a key here.
- **No `-latest` ids** on the Claude API.
- **Other Anthropic surfaces** (not presets, but a manifest author may copy from them): Bedrock
  `anthropic.claude-haiku-5-5`, `global.anthropic.claude-fable-5-2`, `anthropic.claude-haiku-4-5-20251001-v1:0`;
  Google-managed Vertex `claude-haiku-4-5@20251001`.
- The list's `line` field (`haiku`, `sonnet`, `opus`, `fable`, `mythos`) groups models; the docs say to read
  it "instead of inferring it from the model's `id`".

### OpenAI (`https://api.openai.com/v1`)

Sources: [Models](https://developers.openai.com/api/docs/models),
[GPT-5 model page](https://developers.openai.com/api/docs/models/gpt-5),
[GPT-6.1 Terra model page](https://developers.openai.com/api/docs/models/gpt-6.1-terra),
[List models](https://developers.openai.com/api/reference/resources/models/methods/list).

- Ids are bare, with dots for versions: `gpt-5`, `gpt-6.1-terra`, `gpt-6.2-astra`, `gpt-realtime-2.1`.
- **Snapshots** are dated `-YYYY-MM-DD` (hyphens, unlike Anthropic's `YYYYMMDD`): `gpt-5-2025-08-07`
  (marked deprecated on the GPT-5 page). The newest models list no dated snapshot; the GPT-6.1 Terra page
  lists only `gpt-6.1-terra`.
- **What the list returns**: the reference example uses placeholders (`model-id-0`) and does not say whether
  aliases and snapshots both appear. OpenAI's list has historically returned both side by side (e.g. an
  alias and its dated snapshot as separate entries). Unverified with a key here.
- Fine-tuned models appear as `ft:{base}:{org}:{suffix}:{id}` (OpenAI fine-tuning docs); not relevant to
  manifests but they share the list.

### OpenRouter (`https://openrouter.ai/api/v1`)

Source: live `GET https://openrouter.ai/api/v1/models` (public, 471 entries on 2026-12-05),
[Get models](https://openrouter.ai/docs/api/api-reference/models/get-models).

- **Vendor prefix always**: `{vendor}/{slug}`: `anthropic/…`, `openai/…`, `google/…`, `meta-llama/…`,
  `qwen/…`. Every id is lowercase.
- **Dots, not hyphens, in Anthropic versions**: `anthropic/claude-haiku-5.5` vs Anthropic's
  `claude-haiku-5-5`. OpenAI and Google ids keep their own dots (`openai/gpt-6.1-terra`,
  `google/gemini-3.8-flash`), so for those the id after the slash equals the native id.
- **No date in the id for Anthropic models**, even pre-4.6: `anthropic/claude-haiku-4.5` vs Anthropic's
  `claude-haiku-4-5-20251001`.
- **Some ids carry a vendor date** in the vendor's own format: `openai/gpt-4o-2024-11-20` (YYYY-MM-DD),
  `deepseek/deepseek-v4.1-flash-1017` (MMDD), `qwen/qwen3.8-max-0902` (MMDD), `qwen/qwen3.5-plus-20260420`
  (YYYYMMDD), `mistralai/mistral-large-2512` (YYMM).
- **Variant suffixes after `:`**: `:batch` (90, already hidden by the client: no chat endpoint), `:free` (12),
  `:tee` (4). Example: `anthropic/claude-haiku-5.5` and `anthropic/claude-haiku-5.5:batch`;
  `google/gemma-4-31b-it` and `google/gemma-4-31b-it:free`.
- **`~` aliases** (26): `~anthropic/claude-haiku-latest`, `~anthropic/claude-sonnet-latest`,
  `~google/gemini-flash-latest`, `~openai/gpt-mini-latest`, `~deepseek/deepseek-flash-latest:tee`. Plus one
  non-tilde `-latest`: `openai/gpt-chat-latest`. Routers: `openrouter/auto`, `openrouter/free`, ….
- **`canonical_slug`** is a second id with a date, but its word order is not consistent:
  `anthropic/claude-haiku-5.5-20261007` (name then version) vs `anthropic/claude-4.5-haiku-20251001` and
  `anthropic/claude-4.6-sonnet-20260217` (version then name, up to Opus 4.8 / Fable 5). The `:batch` variant
  shares its base's `canonical_slug`.
- **`hugging_face_id`** is set for open-weight models (`meta-llama/Meta-Llama-3.1-8B-Instruct`, mixed case),
  empty or null for closed ones.

### Gemini (`https://generativelanguage.googleapis.com/v1beta/openai`)

Sources: [Gemini models](https://aistudio.google.com/docs/models) (moved from ai.google.dev),
[models reference](https://ai.google.dev/api/models), #250 keyed check.

- The OpenAI-compatible `/models` sends `models/`-prefixed ids (`models/gemini-2.5-flash`, verified with a key
  in #250). The client strips the prefix (see top), leaving `gemini-3.8-flash`. Chat calls echo the prefix
  back in `model` too (`models/gemini-3-flash-preview` in our test fixtures).
- Name patterns (per Google): **stable** `gemini-3.6-flash`; **preview** with `MM-YYYY`
  `gemini-2.5-flash-preview-09-2025`, or undated `gemini-3.1-pro-preview`; **latest** alias
  `gemini-flash-latest`, "hot-swapped with every new release", 2-week email notice; **experimental**
  (`lyria-realtime-exp`). Some older ids carry a `-001` version (`gemini-embedding-001`).
- Dots for versions, same as on OpenRouter after the vendor prefix (`gemini-3.8-flash` ↔
  `google/gemini-3.8-flash`).
- Native `/v1beta/models` also has `baseModelId` and `version`, but the OpenAI layer is what we call.

### Local / Ollama (`http://localhost:11434/v1`)

Sources: [`openai/openai.go` `ToListCompletion`](https://github.com/ollama/ollama/blob/main/openai/openai.go),
[`server/model_list.go`](https://github.com/ollama/ollama/blob/main/server/model_list.go),
[`types/model/name.go` `DisplayShortest`](https://github.com/ollama/ollama/blob/main/types/model/name.go),
[library tags](https://ollama.com/library/gemma3/tags).

- `id` is `DisplayShortest()`: `[host/namespace/ | namespace/]model:tag`. **The tag is always present**,
  including the default: a model pulled as `llama3.1` lists as `llama3.1:latest`. The default namespace
  `library` and host `registry.ollama.ai` are dropped; others are kept (`someuser/mymodel:7b`,
  `hf.co/{user}/{repo}:{quant}`).
- Library names are Ollama's own, with no hyphen before the version: `gemma3:27b`, `llama3.1:8b`,
  `gpt-oss:20b`, not `gemma-3-27b-it` or `llama-3.1-8b-instruct`.
- One model has many tags: size (`gemma3:12b`), size+variant+quant (`gemma3:12b-it-q4_K_M`,
  `llama3.1:405b-instruct-q4_K_M`), cloud (`gpt-oss:120b-cloud`). Tags can be mixed case (`q4_K_M`).
- The user can rename (`ollama cp`) a model to anything, so ids are user-controlled.

### LM Studio (not a preset; lands on Local if served on localhost)

Source: [LM Studio list models](https://lmstudio.ai/docs/developer/rest/list).
`LlmPreset.of` maps any `localhost`/`127.0.0.1` base URL to LOCAL, so LM Studio at `:1234` opens on the Local
preset. Its REST docs show keys like `google/gemma-4-26b-a4b` (publisher prefix), `deepseek-r1` (none) and
variants `google/gemma-4-26b-a4b@q4_k_m`. The OpenAI-compatible `/v1/models` page shows no example, so
whether its ids equal these keys is unverified.

### Other

Any OpenAI-compatible server. No id convention can be assumed.

## What would break exact matching

Manifest id `claude-haiku-5-5` (the Anthropic spelling) against each list:

| Preset | Matches exactly? | Why not |
|---|---|---|
| Anthropic | Yes for 4.6+ models | For pre-4.6 models the list (likely) sends `claude-haiku-4-5-20251001`, so a manifest alias `claude-haiku-4-5` misses |
| OpenRouter | No | `anthropic/` prefix and `5.5` vs `5-5` |
| OpenAI, Gemini | n/a | model not offered |
| Local | No | different family; any local name is unrelated |

Same for other vendors: `gpt-6.1-terra` matches OpenAI exactly but OpenRouter only as `openai/gpt-6.1-terra`;
`gemini-3.8-flash` matches Gemini (after our strip) but OpenRouter only as `google/gemini-3.8-flash`.

## What would break normalised matching

Facts any normalisation would have to survive:

- **Strip vendor prefix (`{x}/`)**: fine for OpenRouter's `anthropic/`, `openai/`, `google/`. But Ollama
  namespaces (`someuser/model:tag`), `hf.co/…` paths and LM Studio publishers (`google/gemma-…`) also use `/`.
  Router ids (`openrouter/auto`) would reduce to `auto`.
- **Treat `.` and `-` as equal**: needed for Anthropic ↔ OpenRouter (`5-5` ↔ `5.5`), but OpenAI and Gemini use
  dots natively on both sides. Collapsing them could make `gpt-5-1` style typos match `gpt-5.1`; no real
  pair of distinct models that collide this way was found in today's lists.
- **Strip dates**: date formats differ per vendor (`-20251001`, `-2025-08-07`, `-09-2025`, `-1017`, `-2512`)
  and some "dates" are versions (Mistral's `2512` is YYMM, `gemma-3-27b` ends in a size). Stripping
  `-YYYYMMDD` maps `claude-haiku-4-5-20251001` → `claude-haiku-4-5`; but on OpenAI an alias and its dated
  snapshot are two list entries, so stripping creates duplicates.
- **Strip `:suffix`**: makes OpenRouter `:free`/`:batch`/`:tee` collapse onto the base (a `:free` model is a
  different endpoint with different limits and data handling), and for Ollama would drop the size/quant tag
  (`gemma3:1b` and `gemma3:27b` become the same).
- **`-latest` / `~…-latest` aliases**: point to a moving target (Gemini's `gemini-flash-latest`, OpenRouter's
  `~anthropic/claude-haiku-latest`). A manifest naming the concrete model would not match these, and
  prefix-matching `claude-haiku` would hit them.
- **Prefix matching** (`claude-haiku-5` as prefix): `claude-haiku-5` would also hit `claude-haiku-5-5`;
  `gpt-5` would hit `gpt-5.6-luna`, `gpt-5-pro`, `gpt-5-image`.
- **Case**: OpenRouter, Anthropic, OpenAI and Gemini ids are lowercase. Ollama tags can be mixed case
  (`q4_K_M`), `hugging_face_id` is mixed case.
- **Word order**: OpenRouter's `canonical_slug` sometimes puts version before name
  (`claude-4.5-haiku-…`), so it is not a safer key than `id`.
- **Open-weight families have no shared id at all**: `gemma3:27b` (Ollama), `google/gemma-3-27b-it`
  (OpenRouter), `google/gemma-4-26b-a4b` (LM Studio key). No string rule maps these.

## Open

- Keyed `GET /v1/models` on Anthropic: confirm pre-4.6 models list only dated ids.
- Keyed `GET /v1/models` on OpenAI: confirm aliases and dated snapshots are separate entries today.
- LM Studio `/v1/models`: confirm ids equal the REST `key`.
