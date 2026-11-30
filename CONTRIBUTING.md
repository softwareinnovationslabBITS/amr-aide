# Contributing

Read [AGENTS.md](AGENTS.md) for service boundaries, configuration, code style and data-handling rules.

## Development setup

Follow [the root README](README.md) to configure and start a local deployment. Keep credentials in `.env`; do not commit datasets, patient records or generated reports.

## Changes and tests

Keep changes focused and describe the behavior they affect. Add tests for parsers, normalization, validation and other software logic. Keep dataset-specific expectations in evaluation fixtures rather than production branches.

Run the affected service unit tests and frontend checks described in [Testing](docs/testing.md).

If using Git, create a feature branch and keep commits focused. A change submission should explain the problem, resulting behavior and checks actually run. Report missing fixtures and skipped checks explicitly.

## Issues and security reports

Include reproduction steps, expected and actual behavior, and relevant software versions. Remove credentials and source records from examples and logs. Report security issues privately as described in [SECURITY.md](SECURITY.md).
