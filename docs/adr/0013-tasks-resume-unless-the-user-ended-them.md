# Tasks resume after a restart unless the user ended them

---
Status: accepted
---

Users run tasks around the clock, and a forced operating system restart used to leave every task idle. Tasks that
were running when Cereal ended now start again on the next launch (**task resume**), with one setting, on by default.
A task does not resume if the user stopped it, signed out, or closed Cereal themselves (a **user quit**). When Cereal
can't tell a user quit from the computer shutting down, it resumes.

A script has no saved position, so a resumed script starts over. One that was interrupted while placing an order may
place it again. The client can't see what a script was doing, so preventing duplicates is the script's job.

## Considered Options

- **Resume what was running, except after a user quit (chosen).** An unattended machine recovers on its own, and
  closing the window still means "stop".
- **Resume after a user quit too (rejected).** Simpler, since no ending has to be told apart, but tasks would start
  again after the user deliberately closed the app.
- **Let each script or task opt in (rejected).** Safer for scripts that buy, but scripts already published would not
  resume until updated, which is the problem being solved.

## Consequences

- The user quit is what gets recorded. Every other ending (crash, power loss, shutdown, installing a Cereal update)
  leaves tasks marked running, which is what makes them resume.
- Signing in updates scripts before it restores tasks, and reloading an updated script already returns its running tasks
  to idle. What was running has to be read before that update.
- A task whose configuration no longer fits the updated script is not started and shows a warning instead.
