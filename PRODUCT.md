# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

<!-- Closest schema value, not literal. Cereal is a desktop app (Kotlin, Compose for Desktop) for macOS,
Windows and Linux, with one shared design across all three. It has no HTML, CSS or browser runtime, so
web-only tooling does not apply. -->

## Users

**Primary: everyday non-coders.** People who want something watched or done for them, such as a stock or price
change at a webshop or a goal they can describe in plain words. They don't write code. They set a task up at the
computer, leave it running, and find out what happened from a notification.

**Also served:** people running many concurrent tasks with proxies, datasets and logs. These features stay
available, but the primary user should never need them to get a first result.

## Product Purpose

Cereal runs automations on the user's own machine. The user either describes a goal to the AI browser agent or
installs a ready-made script from the marketplace; Cereal configures it, runs it and reports what it did.

Success means a non-coder gets from an idea to a working run without help, and can trust what the app says
happened.

## Positioning

A free AI browser agent that runs on your machine, with your model and your key.

The agent is the main promise. Ready-made marketplace scripts, free and paid, are the dependable complement for
known jobs.

The source code of the client is public so that people can check what it does with their accounts and data.

## Operating Context

- **Core loop:** connect an AI model once, describe a goal, press Start, follow the run in Tasks. For scripts:
  install from the marketplace, configure, start, follow in Tasks.
- **Mostly unattended.** Tasks run while the user does something else. Results reach them through desktop
  notifications, Discord, Telegram or email, and stay in the in-app notification center.
- **Interruptions that matter.** A script can ask for confirmation before a consequential step such as placing an
  order. The task shows *Waiting for you*, and an unanswered confirmation expires and counts as No. With a private
  Telegram chat set up, the user can answer from their phone.
- **Accounts are optional to start.** People can continue as a guest; premium scripts need a sign-in.
- **White-label builds** ship the same client under another brand, locked to that brand's scripts, with the
  marketplace hidden (ADR 0003).

## Capabilities and Constraints

- Main areas: Home (agent), Tasks, Marketplace, My scripts, Proxies, Datasets, Notifications, Settings, Profile.
- The user brings their own AI model: a provider key, or a local model. Scripts never see the key. Calls go
  straight to the provider, not through Cereal.
- **Privacy copy must be exact.** Running locally does not mean nothing leaves the machine. *Share diagnostics*
  (goal run and failure reports) and *Affiliate links* are both on by default and can be turned off in
  Settings → Privacy. There is no product analytics (ADR 0009), so don't assume usage data exists.
- Script configuration forms are generated from what each script declares, so they must work for any mix, number
  and length of fields.
- White-label brands replace the name, icons and accent color. No screen may depend on Cereal's own.
- Dark theme only today. Existing tokens and components are documented in `docs/design-system.md`.
- **Terminology:** `CONTEXT.md` is authoritative. In copy: *AI browser agent* (lowercase, not a product name),
  *ready-made script*, *task setup*, *task*, *check*, *Waiting for you*. Avoid "bot" and "assistant".

## Brand Commitments

- The names **Cereal** and **Cereal Automation**, the logo and the app icons are reserved marks (`TRADEMARK.md`).
- UI copy is in English, plain and direct. It says what happens, what it costs and where data goes.

## Evidence on Hand

- Product copy: `cereal-client/src/main/composeResources/values/strings.xml`
- Release history: `changelog.md`, `docs/release-notes/`, `docs/releases/`
- Decisions and their reasons: `docs/adr/`
- Sample data for realistic screens: the `mock` flavor (`./gradlew run`)
- **Not in this repository:** testimonials, user research, usage numbers, benchmarks. Don't invent them.

## Product Principles

1. **First result before full control.** The path to a first working run stays short; advanced options wait until
   they are asked for.
2. **The agent leads, scripts back it up.** Neither should feel like a separate product.
3. **Say what really happened.** Failures, waiting states and partial results are visible and explained in plain
   words, with a next step.
4. **The user stays in charge.** Consequential or destructive actions ask first, and silence never means yes.
5. **Earn trust with specifics.** State what is stored, sent or charged at the moment it matters.

## Accessibility & Inclusion

No formal standard is targeted. The agreed minimum:

- Text contrast is readable.
- The main flows work with the keyboard.
- Status is never shown by color alone.
