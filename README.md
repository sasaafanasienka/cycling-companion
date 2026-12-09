# Cycling Companion

A companion app for cyclists.

> Scaffolded repository with BMAD Method 7.2.1 installed and configured — planning starts here.

## Getting started

1. Open this folder in your coding agent (skills are picked up from `.agents/skills`).
2. Ask the BMad Agent to run `bmad-project-context` to set up this repo's `AGENTS.md`.
3. Then plan the product: `bmad-brainstorming` → `bmad-agent-analyst` / `bmad-agent-pm` → `bmad-agent-architect` → build.

## BMAD Method

Installed with:

```bash
npx bmad-method install -m method -t universal -y
```

Setup is already done: `_bmad/config.toml` holds `core.project_name = "cycling-companion"`,
planning output goes to `_bmad-output/`, and the repo is configured as a `monorepo`.

Skills live in `.agents/skills`, exact versions are pinned in `skills-lock.json`.

Update later with:

```bash
npx bmad-method update
```

## License

TBD
