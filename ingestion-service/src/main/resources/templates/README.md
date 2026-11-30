# Mapping templates

Bundled mappings provide reviewed examples for supported source layouts. Each JSON file contains the source plan and Groovy transformation code.

`BundledTemplateLoader` inserts missing templates at startup and preserves administrator edits. Templates can be reviewed and updated in the UI. Reference taxonomy is seeded separately from SQL.

Offline tests compile the scripts and check transformation behavior. AI Ingestion was manually verified using targeted scripts comparing source and stored records.
