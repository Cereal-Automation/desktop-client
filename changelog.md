# Added

* When an invalid script configuration is found (ie. when the script is updated and a new configuration value is
  required) a warning icon will appear at the script. Hover over it to see which settings to check.
* To view the script configuration, hover over a script and click on the "Show more" icon, then select "View
  configuration"
* Complex list configuration items can be filled in by importing a CSV. Download a template with the expected column
  headers, fill it in with your spreadsheet, and the rows appear as ordinary editable rows. Up to 5000 rows per file.
* Richer script forms (requires scripts built on SDK 1.13.0):
  * Secret fields (passwords, API keys) inside list rows, masked like other secrets.
  * Fields grouped into sections, with rarely needed settings in a collapsed "Advanced" group.
  * Placeholder hints on empty fields.
  * Links in field descriptions, and descriptions under each field of a list row.
* Scripts built on SDK 1.17.0 can ask you to confirm a step (placing an order, paying, sending) in a window of its
  own that stays on top. The task row shows *Waiting for you* with a **Review** button that brings the window back,
  your notification channels get a heads-up, and an unanswered confirmation expires and counts as No.
* With Telegram set up for a task in a private chat, a confirmation's heads-up carries Confirm and Decline buttons,
  so you can answer from your phone. The first answer, in the window or on Telegram, wins; the message then says how
  it ended.

* Signing in with email and password works for accounts with two-factor authentication: after the password, the
  sign-in asks for the 6-digit code from your authenticator app, or one of your recovery codes.
* Cereal can open by itself when you sign in to your computer, minimized: turn on *Start Cereal when I sign in* in the
  settings.
* Tasks can start again by themselves after a crash, a computer restart or a Cereal update. Turn on *Resume after a
  restart* in the settings of each script that should; it is off for all of them until you do, because a script starts
  over from the beginning. One notification names the scripts that resumed and those that didn't.
* Closing Cereal while tasks are running asks first.
* Update a script straight from *My scripts*, without signing in again. Cereal first says how many of its tasks are
  running and stop while the new version installs, and starts them again afterwards unless you turn that off. A task
  whose settings don't fit the new version stays stopped and says why.

# Changed

* Every screen got a visual clean-up: matching toolbars, dialogs and buttons, neutral menus, and red kept for the main
  action, your selection and progress. A task that went wrong now reads *Failed* everywhere instead of *Error*.
* Cereal works better in a small window. On Tasks, a task's details take the place of the list when there is no room for
  both, and the window can't be made smaller than its screens need.
* When a search or filter finds nothing, a button in Marketplace and Tasks clears it.
* Opening Cereal while it is already running brings its window to the front instead of starting it twice.
* Importing a large proxy list or dataset is much faster, and stores either the whole file or nothing.
* Cereal keeps the last 250 status messages of a task on disk, so starting up stays quick when a script has been looping
  for weeks.
* CSV imports now accept semicolon- and tab-separated files; the separator is detected from the header row.
* CSV imports are stricter about yes/no and dropdown columns. A yes/no column must hold `true`/`false`, `yes`/`no` or
  `1`/`0` (any capitalisation) — anything else is now rejected instead of being read as "no". A dropdown column must
  match one of the script's values exactly — anything else is now rejected instead of being left empty. Existing
  custom dataset files that relied on the old behaviour need their values corrected.

# Fixed

* The Microsoft Store version opens again by itself after the Store closed it for an update, so tasks set to resume carry
  on. Before, it stayed closed.
* A yes/no field inside a complex list kept its value when reopening a configuration or copying an existing script,
  instead of reverting to unset.
* On macOS, the app reopens by itself after installing an update that also updates its bundled Java runtime.
* Starting Cereal without internet keeps trying to connect instead of showing the login screen.
* Script syncs that failed now and then over days no longer sign you out; only three in a row do.
