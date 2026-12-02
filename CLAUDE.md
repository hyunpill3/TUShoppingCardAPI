# CLAUDE.md

## Before implementing

Read these files first:

1. [README.md](README.md): overview, stack and approach.
2. [SPEC.md](SPEC.md): required behavior, API, events and acceptance criteria.
3. [AGENTS.md](AGENTS.md): conventions, boundaries and rules.

## While working

- Follow the documented requirements. Do not add features that are not in SPEC.md.
- Keep employer requirements and assumptions distinct, as SPEC.md does.
- Follow the design decisions in SPEC.md § 10. If a task needs a decision that is not covered there, ask before choosing, or state the choice clearly so it can be reviewed.
- Avoid unnecessary abstractions, layers and dependencies. The simplest code that meets the spec wins.
- Explain significant design decisions briefly: what was chosen, the alternative, and the trade-off.
- Run `./mvnw test` after every change and report the result. If tests fail, show the output. Do not claim success without a passing run.
- When behavior changes, update README.md and SPEC.md in the same change.
