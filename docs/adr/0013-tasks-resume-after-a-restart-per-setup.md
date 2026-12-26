# Tasks resume after a restart, for setups that turn it on

---
Status: accepted
---

Users run tasks around the clock, and a forced operating system restart used to leave every task idle. Tasks that
were running when Cereal ended can now start again on the next launch (**task resume**). Each task setup decides
whether its tasks do, and that is off until the user turns it on. A task never resumes if the user stopped it, signed out, or closed Cereal themselves (a
**user quit**). When Cereal can't tell a user quit from the computer shutting down, it counts as a shutdown.

A script has no saved position, so a resumed script starts over. One that was interrupted while placing an order may
place it again, and the client can't see what a script was doing. That is why the choice is the user's, per setup, and
why existing setups stay off.

## Considered Options

- **Off per task setup, turned on by the user (chosen).** Nothing that buys starts over by itself. The cost is that a
  user has to turn it on once for each setup that should survive a restart.
- **On for every setup, with an opt-out (rejected).** Recovers without any setting up, but one forgotten checkout setup
  can cost the user money.
- **Per task group (rejected).** Fewer switches, but a group can hold a monitor next to a checkout.
- **Let each script declare it (rejected).** Scripts already published would not resume until updated.
- **Resume after a user quit too (rejected).** Tasks would start again after the user deliberately closed the app.

- **A global switch on top of the one per setup (rejected).** Two switches for one behaviour. The app settings only
  say where the choice is made.

## Consequences

- The user quit is what gets recorded. Every other ending (crash, power loss, shutdown, installing a Cereal update)
  leaves tasks marked running, which is how the next launch knows them. That includes the Microsoft Store closing Cereal
  to update it; the Store build registers with Windows to be started again afterwards.
- Signing in updates scripts before it restores tasks, and reloading an updated script already returns its running tasks
  to idle. `TaskManager` therefore remembers which tasks were running at the first restore.
- The one notification after a restart also counts the tasks that stayed stopped because resume is off for them.
- A task whose configuration no longer fits the updated script is not started, and says why.
