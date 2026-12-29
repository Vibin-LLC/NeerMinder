# Contributing to NeerMinder (AFOSS)

NeerMinder pioneers **Agentic Free and Open Source Software (AFOSS)**: anyone can contribute directly, sponsor compute/bounties, or dispatch their own AI coding agents to build features, fix bugs, and improve tests.

## How to Contribute
1. Read [`AGENTS.md`](./AGENTS.md) if you are using an AI coding agent (or working manually—the architecture rules apply equally!).
2. Create a feature branch from `main` (e.g., `feat/wear-os-tiles` or `fix/health-connect-dedup`).
3. Keep business logic in `:shared` with unit tests in `commonTest`.
4. Ensure all platform builds and tests pass before opening a PR.

## Commit & Co-Crediting Standard
- Use [Conventional Commits](https://www.conventionalcommits.org/): `feat:`, `fix:`, `arch:`, `ui:`, `docs:`, `test:`, `chore:`.
- **Transparent AI Co-Crediting:** If an AI model assisted with or authored code, include a `Co-authored-by:` trailer with the model's human-readable name:
  ```text
  Co-authored-by: <Model Name> <noreply@provider>
  ```
- Update [`AFOSS_CREDITS.md`](./AFOSS_CREDITS.md) when adding a new model or major milestone.

## Licensing
All contributions are licensed under the **GNU General Public License v3.0 (GPL-3.0)**. By contributing, you confirm your work (human or AI-assisted) is original and free of proprietary third-party code or assets.
