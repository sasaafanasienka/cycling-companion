---
id: 13
type: story
title: "Disconnect button: close the link and keep the pair"
parent: epic-e01-link-and-session
covers: []
invariants: [INV-5, INV-12, INV-20]
context: [AGENTS.md, _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md, _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md, _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding.md, _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md]
after: [4, 5]
refined: false
hitl: true
risk: medium
---

# Disconnect button: close the link and keep the pair

## Description

After pairing, the rider needs a way to disconnect the BLE link without forgetting the pair: a button on the connected screen closes the link, keeps the Android bond and the pair record, and the rider can reconnect later without a second system bond. The rider asked for this after the 0.4.1 pairing fix; placement, how auto-connect pauses and the primary side are open.

## Draft verification

On the two-phone stand, tapping the button closes the link while the pair record and the system bond stay, the phones do not reconnect by themselves, and «Подключиться» brings the link back without a system bond dialog.

## References

- source — rider request in the 2026-12-16 session after pairing worked on 0.4.1
- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, sections Requirements, Boundaries
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md, section Requirements
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md, section Requirements
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s06-onboarding.md, section Description
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, section Decision
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md and EXPERIENCE.md (no disconnect state exists yet; UX needs a call)

## Notes

- Request: 2026-12-16 — «надо дописать стори какую-то на то чтобы добавить кнопку рассоединения» after the rider confirmed pairing worked on 0.4.1.
- Open question: does the button live on the companion's connected screen only (next to «Экран поездки»), on both phones, or in the ride screen's settings sheet?
- Open question: after the tap, should auto-connect stay paused until the rider taps «Подключиться» (otherwise the companion would immediately reconnect), and should the pause survive closing and reopening the app?
- Open question: what happens on the primary while the companion stays disconnected — keep advertising and waiting, or stop the radio too?
- Open question: does the button appear during an active ride, and should a tap then end the ride or only drop the link?
- Risk proposed medium: a wrong pause can leave the rider unable to reconnect without forgetting the pair, or let the link return by itself after the rider disconnected; both are visible on the two-phone stand.
- Assumption: no new frame or protocol change is needed; the button drives the companion's local auto-connect policy. Confirm whether the primary must learn about the intentional disconnect.
- This is a draft: refine the story after the rider settles the open questions.
