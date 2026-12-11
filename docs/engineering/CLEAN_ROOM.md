# Clean-room procedure (PX-01)

Applies to every protocol and feature whose reference behavior comes from software that DriveBridge has no license to copy: HSD 0.8.x, DriveDeck, and head-unit firmware.

## Roles

- **Analyst:** may read reverse-engineering material (RE archives, disassembly, captures of competitor apps). Writes specifications only and never writes or reviews implementation code for the same component.
- **Implementer:** must not open RE material of the component. Works only from approved specifications, public standards, licensed open-source code and DriveBridge's own captures of its own sessions with head units the project owns or is authorized to test.
- **Reviewer:** checks every specification and every pull request against the rules below.

An AI agent session counts as one person. A session that has read RE material of a component acts as analyst for that component and does not implement it in the same session.

## Specification content

Allowed: message types, field meanings, value ranges, state machines, timings, error behavior, negotiation order, observable UI behavior, and measured performance.

Not allowed: code (in any language, including pseudo-code that mirrors control flow), identifiers, string literals, comments, resource files, assets, constants that act as keys, or any secret.

Every specification cites its sources, and a reviewer signs it before it is handed to an implementer.

## Never allowed in the repository

Code, native libraries, resources or strings taken from HSD or DriveDeck binaries; private keys or vendor credentials obtained from other applications or third-party distributors; authentication libraries from other applications; personal logs or identifiers.

## Pull request checklist (clean-room components)

- [ ] Specification ID(s) and approval linked.
- [ ] Implementer confirms no access to RE material for this component.
- [ ] Third-party code is unmodified upstream at a pinned commit, or modifications are DriveBridge-authored and marked.
- [ ] License notices present; no secrets; no copied identifiers or strings.

Raw RE archives stay outside the repository. Specifications live under `docs/specs/`.
