# Agent instructions — ISDM

## Mandatory: 100x solo workflow

Standing maintainer rule (see the README's "Development rule" section and
[`docs/100X.md`](docs/100X.md)): **every code change in this repo goes through
the 100x Engineer Skill in solo mode. Nothing is built outside it.**

1. Start each unit of work as a 100x run: `100x init`, then immediately
   `100x run set mode solo`. Solo is one-way for the run.
2. The model in this chat does everything itself — builds, verifies, and
   judges its own work in writing (challenge files before fixes). No
   subagents, helpers, child agents, or second judge models, for any reason.
3. UI changes require rendered visual proof (see `GlassUiRenderTest` for the
   in-repo pattern: real components painted to PNGs in both themes, opened
   and inspected — not just unit assertions).
4. `100x finish` must accept the run before the change is called done or
   committed as complete. Evidence (test output, screenshots, challenge
   files) is the record; "done" from memory does not count.
5. Read `guide/app-build.md` before any build/packaging work and append the
   outcome there, per that file's own rule.

The skill itself lives in `tools/100x-engineer-skill/` (git submodule). It is
a development-time tool only: it is never compiled into, packaged with, or
shipped inside ISDM.
