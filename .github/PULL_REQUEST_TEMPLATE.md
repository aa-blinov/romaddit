## What this changes

<!-- One paragraph, or one sentence if the change is small. The reader should
     be able to tell what is different without opening the diff. -->

## Why

<!-- The reason, not the mechanism. If a rule in the house style is being
     broken here, say which one and why it had to be broken - a deliberate
     exception is fine, an unnoticed one is not. -->

## How to check it

<!-- The command a reviewer runs to verify this. If there is no such command,
     say so; that is worth knowing too. -->

## Checklist

- [ ] `house-style` workflow passes.
- [ ] Unit tests and Python repository/site tests pass.
- [ ] `README.md` still describes what the project actually does.
- [ ] `CHANGELOG.md` has an entry under `Unreleased`, if visible to users.
- [ ] No hardcoded obfuscated host names added outside `HostSymbolResolver.kt` fallbacks.
- [ ] No new dependency without a reason written down next to it.
