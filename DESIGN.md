---
name: Cereal
description: Calm, dark desktop client for automations that run on your own machine.
colors:
  signal-red: "#E54848"
  signal-red-fill: "#C83E3E"
  signal-red-container: "#3E1212"
  alarm-coral: "#FF6B6B"
  run-green: "#2ECC71"
  run-green-ink: "#0C2418"
  working-amber: "#F5B73A"
  waiting-blue: "#4F8CFF"
  link-blue: "#64B5F6"
  room: "#1C1C1C"
  panel: "#161616"
  panel-sunken: "#121212"
  panel-header: "#1A1A1A"
  panel-raised: "#232323"
  control-fill: "#222222"
  hairline: "#2A2A2A"
  hairline-strong: "#3E3E3E"
  input-outline: "#6A6A6A"
  text: "#FFFFFF"
  text-secondary: "#B4AFB6"
  text-tertiary: "#8A8A8A"
  text-placeholder: "#858585"
typography:
  headline:
    fontFamily: "Montserrat"
    fontSize: "22px"
    fontWeight: 700
    lineHeight: "28px"
    letterSpacing: "-0.01em"
  pane-title:
    fontFamily: "Montserrat"
    fontSize: "19px"
    fontWeight: 700
    lineHeight: "24px"
    letterSpacing: "-0.01em"
  title:
    fontFamily: "Montserrat"
    fontSize: "16px"
    fontWeight: 700
    lineHeight: "22px"
  body:
    fontFamily: "Montserrat"
    fontSize: "14px"
    fontWeight: 400
    lineHeight: "20px"
  row-title:
    fontFamily: "Montserrat"
    fontSize: "14px"
    fontWeight: 600
    lineHeight: "20px"
  button-label:
    fontFamily: "Montserrat"
    fontSize: "14px"
    fontWeight: 500
    lineHeight: "20px"
  caption:
    fontFamily: "Montserrat"
    fontSize: "12px"
    fontWeight: 400
    lineHeight: "17px"
  status-chip:
    fontFamily: "Montserrat"
    fontSize: "13px"
    fontWeight: 700
    lineHeight: "16px"
    letterSpacing: "0.02em"
  section-label:
    fontFamily: "Montserrat"
    fontSize: "11px"
    fontWeight: 700
    lineHeight: "16px"
    letterSpacing: "0.14em"
  table-header:
    fontFamily: "Montserrat"
    fontSize: "11px"
    fontWeight: 700
    lineHeight: "16px"
    letterSpacing: "0.1em"
  mono-caption:
    fontFamily: "monospace"
    fontSize: "12px"
    fontWeight: 400
    lineHeight: "17px"
  log-line:
    fontFamily: "monospace"
    fontSize: "13px"
    fontWeight: 400
    lineHeight: "19px"
rounded:
  extraSmall: "4px"
  small: "6px"
  medium: "8px"
  table: "10px"
  large: "12px"
  extraLarge: "16px"
spacing:
  xxs: "4px"
  xs: "6px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "20px"
  xxl: "24px"
components:
  button-primary:
    backgroundColor: "{colors.signal-red-fill}"
    textColor: "{colors.text}"
    typography: "{typography.button-label}"
    rounded: "{rounded.small}"
    height: "40px"
  button-success:
    backgroundColor: "{colors.run-green}"
    textColor: "{colors.run-green-ink}"
    typography: "{typography.button-label}"
    rounded: "{rounded.small}"
    height: "40px"
  button-neutral:
    backgroundColor: "{colors.control-fill}"
    textColor: "{colors.text}"
    typography: "{typography.button-label}"
    rounded: "{rounded.small}"
    height: "40px"
  input:
    backgroundColor: "{colors.room}"
    textColor: "{colors.text}"
    typography: "{typography.body}"
    rounded: "{rounded.medium}"
    padding: "0 12px"
    height: "38px"
  card:
    backgroundColor: "{colors.panel}"
    textColor: "{colors.text}"
    rounded: "{rounded.extraLarge}"
    padding: "20px"
  table-card:
    backgroundColor: "{colors.panel}"
    rounded: "{rounded.table}"
  nav-item-selected:
    backgroundColor: "{colors.control-fill}"
    textColor: "{colors.text}"
    rounded: "{rounded.small}"
    padding: "11px 16px"
  toggle-on:
    backgroundColor: "{colors.signal-red-fill}"
    width: "35px"
    height: "20px"
---

# Design System: Cereal

## Overview

**Creative North Star: "The Quiet Control Room"**

Cereal is a dark, calm room where work goes on without you. Charcoal panels sit close together in tone, separated by hairlines instead of shadows, so the screen stays quiet while tasks run. Color is a signal: it appears when something acts, succeeds, fails or needs an answer.

The room belongs to someone who doesn't write code. Everyday screens such as Home are roomy, single-column and guided. Working screens such as Tasks are compact, but they stay lists of plain statements about what each task is doing. Density is there to show more work at once, never to look technical.

The system rejects three looks: AI-product clichés (purple gradients, sparkles, glowing orbs), the dense enterprise dashboard (walls of stats, charts and controls), and playful cereal theming (mascots, food puns, cartoon illustration).

**Key Characteristics:**

- Dark only, with neutral charcoal surfaces
- Flat panels separated by tone and 1dp hairlines
- One red accent for action, selection and progress
- Fixed status colors, always paired with words
- One typeface, Montserrat, with monospace for machine output

This file describes the Compose for Desktop client. The `px` values in the frontmatter equal `dp` (sizes) and `sp` (text) in code. Token source: `cereal-client/src/main/java/com/cereal/client/presentation/theme/`. Component API details and recipes are in `docs/design-system.md`; where the two disagree, the theme code and this file are correct.

## Colors

Near-black neutrals carry almost everything; a small set of saturated colors carries meaning. The descriptive names are for discussion. In code, use the token given for each.

### Primary

- **Signal Red** (#E54848, `MaterialTheme.colorScheme.primary`): the main action, selected options, progress and the text cursor. White-label brands replace it.
- **Signal Red Fill** (#C83E3E, computed): what filled primary buttons and switched-on toggles actually show. `readableUnderWhite` darkens the accent until white text on it reaches 4.5:1.
- **Signal Red Container** (#3E1212, `primaryContainer`): tinted background for red content. White-label brands do not replace it, so avoid it in screens they ship.

### Secondary

Status colors. They are not decoration and white-label brands do not change them.

- **Run Green** (#2ECC71, `CerealTheme.colorScheme.success`) with **Run Green Ink** (#0C2418, `onSuccess`): start, continue, success. Text on green is always dark.
- **Working Amber** (#F5B73A, `warning`): a running task, and warnings.
- **Waiting Blue** (#4F8CFF, `info`): *Waiting for you*, and neutral guidance such as the Recommended badge.
- **Alarm Coral** (#FF6B6B, `MaterialTheme.colorScheme.error`): errors, destructive confirmation, sidebar badges that need the user, and the unseen dot in the notification center. It is lighter than Signal Red so that small text stays readable (6.5:1 on a panel).
- **Link Blue** (#64B5F6, `link`): inline links.

### Neutral

- **Room** (#1C1C1C, `background`, `inputBackground`): the window behind everything, and the inside of inputs.
- **Panel** (#161616, `surface`): sidebar, cards, tables.
- **Panel Sunken** (#121212, `surfaceSunken`): a table nested inside a card.
- **Panel Header** (#1A1A1A, `surfaceHeader`): header strips on tables and settings sections.
- **Panel Raised** (#232323, `surfaceRaised`, `divider`): hover rows, progress tracks, row dividers.
- **Control Fill** (#222222, `surfaceVariant`): neutral buttons and the selected sidebar item.
- **Hairline** (#2A2A2A, `border`) and **Hairline Strong** (#3E3E3E, `borderDark`): panel edges; the strong one outlines cards.
- **Input Outline** (#6A6A6A, `outline`): the resting border of text inputs.
- **Text** (#FFFFFF), **Text Secondary** (#B4AFB6, `contentSecondary`), **Text Tertiary** (#8A8A8A, `contentTertiary`), **Text Placeholder** (#858585, `inputPlaceholder`): four levels, all at least 4.5:1 on Room and Panel.

### Named Rules

**The Red Means Go Rule.** Signal Red marks the main action, a selection or progress. It never reports a result: success is green and failure is Alarm Coral.

**The Borrowed Accent Rule.** The accent belongs to the brand being built. Read it from the theme, never as a hex value, and make sure the screen still works when it is blue.

**The Say It Too Rule.** Every status color comes with a word or a labelled icon. Cover the color and the status must still be readable.

## Typography

**Body Font:** Montserrat (400, 500, 600, 700), bundled with the app
**Label/Mono Font:** the platform's monospace

Montserrat does all the talking. Hierarchy comes from weight and color more than size, so most text sits between 12 and 16sp. Monospace marks what the machine wrote: log lines, task numbers and configuration values.

### Hierarchy

Sizes are followed by their line height. Every style sets one, so don't override `lineHeight` on a screen.

- **Headline** (700, 22/28sp, -0.01em, `headlineSmall`): the Home greeting, sign-in and profile titles, and dialog titles.
- **Pane title** (700, 19/24sp, -0.01em, `CerealTypography.paneTitle`): one per screen, in the toolbar.
- **Title** (700, 16/22sp, `titleMedium`): card, section and empty-state titles.
- **Body** (400, 14/20sp, `bodyMedium`): default text and input text. `CerealTheme` makes it the ambient style.
- **Row title** (600, 14/20sp, `CerealTypography.rowTitle`): the first line of a list, table or settings row.
- **Control label** (600, 14/20sp, `CerealTypography.controlLabel`): labels above fields and next to controls.
- **Button label** (500, 14/20sp, from `labelLarge`): 16sp on large buttons.
- **Caption** (400, 12/17sp, `bodySmall`): tooltips, field errors and supporting detail.
- **Status chip** (700, 13/16sp, 0.02em, `CerealTypography.statusChipLabel`): text inside pills.
- **Section label** (700, 11/16sp, 0.14em, uppercase, `CerealTypography.sectionLabel`): sidebar and panel sections.
- **Table header** (700, 11/16sp, 0.1em, uppercase, `CerealTypography.tableHeader`): column and value labels.
- **Log line** (monospace, 13/19sp, `CerealTypography.logLine`): log output, literal values, code.
- **Mono caption** (monospace, 12/17sp, `CerealTypography.monoCaption`): task numbers and configuration under a row title.

`headlineLarge` (30sp) and `headlineMedium` (26sp) exist in the theme for rare hero moments.

### Named Rules

**The Machine Voice Rule.** Monospace is only for text the machine produced or will read literally. Never use it for mood.

**The Tracked Caps Rule.** Wide letter spacing is only for uppercase labels. Mixed-case text keeps the default spacing.

**The Steady Digits Rule.** Numbers in columns, and numbers that change on screen, use `.tabularNumbers()`.

## Layout

The app is a sidebar and one pane. The sidebar is 232dp wide and collapses to a 56dp icon rail. The window opens maximized.

- **Pane:** a toolbar at least 64dp high with the title on the left and actions on the right, a hairline, then content with 24dp side padding. Tasks uses 20dp.
- **Reading and form screens** are centered columns with a maximum width: Home 760dp, Settings 900dp, Profile 600dp, sign-in form 380dp.
- **Lists** fill the pane. Table rows are at least 52dp high with 18dp by 12dp padding.
- **List plus detail:** on Tasks, the inspector opens beside the list at a third of the width, never under 400dp, and the user can drag its edge.
- **Rhythm:** use the spacing scale. 4 to 8dp inside a control, 12dp between items, 16dp between groups, 20dp inside cards, 24dp at screen edges.

The window is never smaller than 800 by 600dp, and every screen must work at that size. Panes adapt through maximum widths and by giving lists the remaining space. The one structural change is on Tasks: when the pane is narrower than 800dp, the inspector takes the list's place until it is closed. In a toolbar, the count gives way before a button label wraps.

## Elevation & Depth

Panels are flat. Depth comes from tone and hairlines, not from shadows: a Panel (#161616) is darker than the Room (#1C1C1C) around it, so content areas read as inset screens.

### Shadow Vocabulary

- **Tooltip** (`Modifier.shadow(4.dp)`): the only shadow applied by hand.
- **Dialog scrim** (black at 55%): separates a `Dialog` from the screen behind it.
- Filled buttons keep Material's default elevation, which is flat at rest.

### Named Rules

**The Hairline Rule.** If two areas need separating, change the tone or add a 1dp line. Shadows are only for things that float above the page.

## Shapes

Corners are gently rounded, and larger containers get larger radii: tooltips 4dp, buttons and callouts 6dp, inputs 8dp, tables 10dp, cards and dialogs 16dp. Pills, dots, badges and step numbers are fully round.

Borders are always 1dp. A 3dp vertical bar on the left edge marks a selected sidebar item, a selected task, or a task that is waiting for the user.

## Components

Components are plain and predictable. Shared ones live in `presentation/view/`; reuse them before writing a new one.

### Buttons

Solid, compact, one clear winner per area.

- **Shape:** 6dp radius, at least 40dp high (`Small`, the default) or 56dp (`Large`, for sign-in and onboarding).
- **Primary:** Signal Red Fill with white text. The main action.
- **Success:** Run Green with dark text. Starts or continues a run from a toolbar or task row.
- **Neutral:** Control Fill with a hairline border. Supporting actions.
- **Outlined and text:** the same types without a fill. Their red text is lightened (`readableOnDark`) to stay readable.
- **Icon-only:** outlined, 6dp radius, 16dp icon, and always an accessible name.
- **States:** hover, press and focus use Material's overlay. Disabled uses Material's muted colors. There is no built-in loading state: disable the button and change its label ("Installing…").

### Pills

Small round labels that state a status. Text and dot in the status color, on the same color at 14 to 16%.

- **Running:** amber with a leading dot. **Waiting for you:** blue with a leading dot. **Success:** green. **Failed:** Alarm Coral. **Idle:** secondary grey at 10%.
- **Filter:** accent tint with a border and a close icon; the whole pill is clickable.

### Cards and tables

- **Card** (`CerealCard`): Panel fill, Hairline Strong border, 16dp radius, 20dp padding inside.
- **Table card** (`PaneTableCard`): Panel fill, Hairline border, 10dp radius, a Panel Header strip with uppercase column labels, then rows with dividers.
- **Settings section** (`SettingsSectionCard`): a titled header strip above full-width rows with dividers.

### Inputs

A recessed box with a visible outline (`CerealTextField`).

- **Default:** Room fill, Input Outline border, 8dp radius, 38dp high; multi-line starts at 92dp.
- **Focus:** the border brightens to Text Secondary and the cursor is Signal Red.
- **Error:** Alarm Coral border, with a message below the field.
- **Disabled:** Text Tertiary.
- **Label:** above the field, semibold 14sp, Text Secondary.

### Toggle

35 by 20dp with a sliding white thumb. The track is Hairline when off and Signal Red Fill when on. Keyboard focus shows a 2dp white ring.

### Navigation

A Panel-colored sidebar in labelled sections. Items have a 16dp icon and a 14sp label.

- **Default:** Text Secondary, medium weight.
- **Selected:** white text, semibold, Control Fill background and a 3dp white bar. Selection here is deliberately neutral so that red badges stand out.
- **Badges:** Alarm Coral when something needs the user, grey for plain counts, capped at "9+".

### Task row

The signature component. One line says what the task is doing now, with its number and configuration in monospace, the time since the last change, a status pill and one action.

- **Selected:** a slightly lighter background (#232323) and a 3dp accent bar.
- **Waiting for you:** a faint blue background, a full-height blue bar and a **Review** button.

The script's icon is its first letter on a 12% tint (`ScriptIcon`), the same as in Marketplace and My scripts. It never uses a status color.

### Empty and failed panes

- **First use** (`EmptyListView` with an icon and a title): what will appear here and how to fill it, with a button when the toolbar doesn't already offer the action.
- **No match** (`EmptyListView` with only a message): always with a button that clears the filter.
- **Failed to load** (`LoadFailedPane`): what didn't load, and Try again.
- Leave out counts in the toolbar while there is nothing to count.

### Callouts, dialogs and messages

- **InfoBox:** blue at 8%, for guidance. **WarningBox:** amber at 15%, for something to know before acting.
- **Dialog:** a card, 600 by 500dp by default, with a title and close button. Clicking outside does not close it.
- **ConfirmationDialog:** at least 400dp wide. Destructive actions show the confirm label in Alarm Coral; Cancel is always Neutral.
- **Snackbar:** a brief result at the bottom of the window. Run Green with dark text for success, Alarm Coral with dark text for failure.

### Motion

Short and functional: the sidebar resizes in 180ms, and its labels rise in over 220ms. A status pill eases to its new color in 250ms, a notification unfolds in 180ms, and on Home the goal step opens in 300ms once a model is connected. Spinners turn once per second and mean the user is waiting; a running task has its amber pill, not a spinner. Nothing moves for decoration.

### Known deviations

Existing code that doesn't follow this file. Don't copy it; fix it when you work on that area.

- Some screens still hardcode colors and text sizes.

## Do's and Don'ts

### Do:

- **Do** keep one Primary button per screen area and make the rest Neutral.
- **Do** pair every status color with a word or a labelled icon.
- **Do** read the accent from `MaterialTheme.colorScheme.primary`, so white-label brands get their own color.
- **Do** separate areas with tone or a 1dp hairline (#2A2A2A).
- **Do** show failures in Alarm Coral (#FF6B6B), with plain words and a next step.
- **Do** keep text at 4.5:1 or better; Text Tertiary (#8A8A8A) is the darkest grey for text other than placeholders.
- **Do** keep first-run and Home screens to a single guided column.

### Don't:

- **Don't** use Signal Red (#E54848) to report success, failure or decoration.
- **Don't** put white text on Run Green (#2ECC71); use #0C2418.
- **Don't** add shadows to cards or panels.
- **Don't** use purple gradients, sparkles or glowing orbs to signal AI.
- **Don't** build walls of stats, charts and controls; show what is happening and what needs the user.
- **Don't** add mascots, food puns or cartoon illustration to the app.
- **Don't** use monospace for anything but machine output and literal values.
