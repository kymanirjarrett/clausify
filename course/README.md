# Course materials

Project documentation and files from the semester's group project. The app's runtime code does not depend on them.

| Path | What it is |
|---|---|
| `DESIGN.md` | Submitted design document: requirements FR-1 to FR-12, diagrams, API table, schema plan |
| `design/` | Wireframes and mockups referenced by the design document |
| `DEMO.md` | Five-minute presentation script |
| `CODEBASE.md` | Onboarding guide for teammates |
| `docs/spec.md` | Risk scoring, the AI JSON contract, and the evaluation method, cited by code comments |
| `docs/adr/` | Architecture decision records, including superseded ADR 0004 |
| `docs/evaluation/` | AI evaluation guide and labeling guide; evaluation reports are written here |
| `frontend/` | The frontend's product context (`PRODUCT.md`) and visual system (`DESIGN.md`) |
| `github/` | The team's PR template (inactive here; GitHub only reads it from `.github/`) |

Code comments cite `docs/spec.md` and the AI evaluation test writes its reports to `docs/evaluation/`. Before deleting this folder, keep or relocate those two, or update the references.

## Deleted submission tags

These tags were removed on 2026-11-28. To recreate one: `git tag -a <tag> <commit> -m "<message>"` and `git push origin <tag>`.

| Tag | Commit |
|---|---|
| `design-doc` | `c22e3b88d0f474beb8d073a53b26b07059763704` |
| `lab-flyway-mysql` | `eae32e8d79ca5ccfb5dd5599e9a527770919f267` |
| `v0-nextjs-prototype` | `f00e0269580dcbef69dd6f2714297de60f8231fe` |
