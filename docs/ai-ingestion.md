# AI Ingestion

AI interprets an unfamiliar source during preparation. After user confirmation, the approved mapping executes deterministically without a model call for each row.

## Mapping contract

A mapping plan can contain declarative operations, Groovy, parser settings and join definitions. Common field selection, conversions, dates, unpivoting and joins use reusable helpers. Groovy remains supported for transformations that are clearer as code.

Aliases and value dictionaries belong in shared taxonomies or mapping documents. Production code must not branch on dataset filenames. Preview and execution use the same readers, transformations and canonical validation.

Live analytical metadata describes the canonical ingestion API fields and types. The mapping prompt does not expose physical analytical tables or columns. If the API contract is unavailable, preparation stops with an actionable error.

## Prompts

Fixed instructions are Java text blocks in [IngestionPrompts.java](../ingestion-service/src/main/java/com/aide/ingestion/service/IngestionPrompts.java), grouped by source planning, mapping, repair and preview feedback. The Clinical planner's JSON response schema remains in `clinical-layout-schema.json`. `MappingAiService` supplies source evidence, target schemas and diagnostics when building requests.

Model settings use `{LLM_MODEL_NAME:gemma4:26b}`, `{INGESTION_AI_CONTEXT_TOKENS:32768}`, `{INGESTION_AI_MAX_INPUT_CHARACTERS:72000}` and `{INGESTION_AI_MAX_OUTPUT_TOKENS:8192}`. Inputs use measured bounds and an approximate token estimate; provider counters are logged after calls.

## Preparation, tools and joins

Surveillance accepts one CSV. It must provide isolate identity, organism, country, year and antibiotic results, either as rows or a matrix. Clinical accepts one ZIP of CSV tables. Together those tables must provide patient identity, culture-order/specimen identity, organism, antibiotic and the primary AST interpretation column. Optional demographics, ward, exposure and prior-organism history can enrich records. Time-based matching requires source timestamps with clear meaning.

1. Stage the input and inspect CSV headers, sampled values, types and key overlap. Identifiers remain strings, including leading zeros.
2. For Clinical, `ClinicalArchivePlanner` asks the model to select the driving CSV, canonical field sources and related tables. It can request further column samples or single/composite-key comparisons. Java runs those inspections and retains the evidence for subsequent calls. Header aliases provide hints; they do not decide execution.
3. Validate selected files, columns, parent relationships, cardinality and temporal rules. Preview rejects a required identifier selected from an unmatched lookup when its parent join key is available. History selections cannot reuse the current antibiotic or organism field. Diagnostics return to planning for correction; unresolved ambiguity goes to user guidance. Productive inspections have no fixed call count; repeated evidence or exhausted repair attempts stop the loop. Model requests run sequentially.
4. Build source-preserving bundles: `cohort` contains the driving row, and each selected relation contains its own object or list. ONE relations can provide parents for further joins. MANY histories remain separate collections. Columns from different files never overwrite one another. A separate `selectedFields` object exposes the raw scalar values named in the validated field selections, so Groovy can normalize them without searching again.
5. Generate Groovy using those bundles, the domain contract, target API metadata and Java helper signatures. Class helper methods are allowed. Normalize, compile and preview in the existing sandbox, then repair from concrete diagnostics if needed. Source-field checks prevent substituting identifiers or alternative AST columns.
6. Bind confirmation to the plan and source schema. Full execution stages related tables in PostgreSQL, fetches matches per configurable driving-row chunk and uses the same bundle and join-resolution rules as preview. With the default isolated mode, one JVM compiles the approved script and initializes reference dictionaries for reuse during the job. Java retains taxonomy, age and history enrichment; Groovy handles dataset-specific extraction and unpivoting.
7. Deliver canonical records through confirmed RabbitMQ batches. No model runs for individual records.

`ColumnSemanticAnalyzerTool` supplies structural hints, `FrameworkCodeKnowledgeTool` exposes actual overloaded Java helper signatures, and `SandboxDiagnosticTool` interprets execution failures. Clinical source planning uses the additional `CLINICAL_LAYOUT` prompt. Statistical comparisons describe bounded samples, not guaranteed full-file cardinality. Conflicting ONE matches fail rather than silently selecting a record.

## Interpretation policy

Clinical source planning currently requires one antibiotic test per driving row. Wide Clinical antibiotic matrices need reshaping before upload. Parent joins may chain through ONE objects; independent MANY histories remain collections and cannot be parents of further joins. Ambiguous relationships require refinement rather than an arbitrary match.

- Use supplied AST. Do not replace missing AST with an alternative CLSI reading or infer it from MIC.
- Store S/I/R; map SDD to Susceptible under the selected reporting policy.
- Keep paired MIC text, including comparison operators, only with retained interpreted surveillance results.
- Preserve missing Year as a row failure unless the reviewer explicitly supplies the collection year through refinement. Unknown optional classifications can remain unmapped.
- Numeric gender codes without a supplied legend remain Unknown.
- Clinical ages use 0–18, 19–64 and 65+ bands. Generic range overlap handles new source bands; ambiguous boundaries need review.
- Explicit care-setting categories normalize to IP, OP, ER or ICU in Java. Free-text department names are not guessed as categories; conflicting categories remain unresolved for refinement.
- A selected birthDate and ageReferenceDate derive age in completed years at the supplied observation date. A birth date is never parsed as numeric age. Existing Java enrichment retains ownership of internal observation times; the source planner does not add timestamp bindings.
- Equal readings collapse; reliable finality/time selects precedence. Tied conflicting readings remain explicit conflicts.
- Review optional history against source evidence: current antibiotic, organism and MIC fields do not by themselves establish prior exposure or infection.
- Prior antibiotic flags compare known drug classes; prior infection flags compare known pathogen genera. Each category stores only a flag and its nearest supplied day value. Unresolved labels establish neither flag. Nonnegative fractional days round upward.

Genus labels normalize trailing punctuation; full organism descriptions retain meaningful qualifiers. Taxonomy aliases apply across uploads. Drug-class and AWaRe assignments use shared reference dictionaries.

### Taxonomy references

Drug aliases, classifications and organism genus/family values are maintained in the ingestion database. RabbitMQ distributes complete snapshots to both analytical services after edits and periodically; unknown mappings do not fall back to separate analytical dictionaries.

Add confirmed identities and classes to the shared dictionary. Preserve source labels when their meaning is uncertain. AWaRe stays Unknown when no category is established.

- [WHO Antibiotics Portal](https://aware.essentialmeds.org/list) and [2025 AWaRe updates](https://iris.who.int/bitstream/handle/10665/382350/B09544-eng.pdf): antibacterial stewardship categories.
- [WHO ATC index](https://atcddd.fhi.no/atc_ddd_index/): cephalosporins, sulfonamides, quinolones, aminoglycosides, glycopeptides, azoles, hydrazides and thiocarbamides.
- [FDA echinocandin review](https://www.fda.gov/media/144107/download), [amphotericin B label](https://clinicalinfo.hiv.gov/en/drugs/amphotericin-b/fda-label), [flucytosine](https://www.cancer.gov/publications/dictionaries/cancer-drug/def/flucytosine) and [terbinafine label](https://dailymed.nlm.nih.gov/dailymed/drugInfo.cfm?setid=0a54cc4f-0789-46ce-875f-df759aa95d9c): antifungal classes.
- [NLM ethylenediamines](https://meshb.nlm.nih.gov/record/ui?ui=D005029), [cycloserine](https://pubchem.ncbi.nlm.nih.gov/compound/6234), [clofazimine](https://meshb.nlm.nih.gov/record/ui?ui=D002991), [capreomycin](https://meshb.nlm.nih.gov/record/ui?ui=D002207), [rifabutin label](https://dailymed.nlm.nih.gov/dailymed/drugInfo.cfm?setid=25a60937-cbbe-4a50-994f-2ce15203f589), [pyrazinamide label](https://www.accessdata.fda.gov/drugsatfda_docs/label/2018/050705s012lbl.pdf) and [bedaquiline label](https://www.accessdata.fda.gov/drugsatfda_docs/label/2023/204384s017lbl.pdf): antimycobacterial classes.
- [Spectinomycin structural study](https://pmc.ncbi.nlm.nih.gov/articles/PMC4624401/): aminocyclitol class.

## Delivery and dataset controls

Clinical and Surveillance Studio batches use persistent RabbitMQ delivery with stable IDs and publisher confirms. Analytical writes and an idempotent receipt commit in one transaction; completion events update the ingestion ledger only after that commit. Broker acknowledgement alone never counts as inserted data. Availability changes and refresh remain HTTP operations.

Input, mapped, discarded, published, inserted, duplicate, rejected and failed counts remain distinct. Zero committed rows means Failed; mixed commits/failures means Partially Processed; clean completion means Processed.

Pause stops at a safe batch boundary. Resume uses staged inputs and checkpoints, including after restart. Cancel stops dispatch, resolves in-flight work and retains partial data inactive. Availability changes wait for refresh and cache invalidation.

## Templates, files and notifications

Bundled templates and taxonomy aliases seed absent entries and preserve saved edits. Checkbox-saved templates are selectable immediately in their domain. Upload mapping confirmation is separate from saved-template approval.

Unsubmitted files are discarded on cancellation or cleaned by expiry. Submitted inputs remain available for resume and retention cleanup.

Use `{INGESTION_EMAIL_NOTIFICATIONS_ENABLED:true}` for job email and `{AUTH_OTP_ENABLED:true}` for OTP. They are independent controls.

See [storage](analytical-workspaces.md), [service API](../ingestion-service/README.md), [testing](testing.md).

## Preview feedback

After preparation or refinement, the backend requests a short model review of the mapping, source-column evidence, validation diagnostics and preview-field completeness. The UI displays this as advisory text; it does not infer missing age, gender or ward itself. The reviewer can flag source-supported assumptions, joins or extraction concerns across either domain. It does not establish correctness of the full dataset. Users may refine or continue only when the existing mandatory validation and approval checks permit it. A failed review call reports that review is unavailable and does not change validation state.

Clinical enrichment uses explicit field selections for demographics, ward and histories; familiar source relation names do not implicitly select these values. Groovy still owns source-specific extraction. ONE/MANY join limits are unchanged. Failed refinements return the candidate and validation diagnostics without approval. The UI retains a previous valid mapping separately and lets reviewers inspect the failed candidate, retry clarification or proceed with that previous mapping. Source-selection failures also receive backend review advice. Upload/service failures offer retry; unsupported structures require the documented CSV/ZIP format or developer assistance. Full-ingestion failures do not automatically rewrite mappings.
