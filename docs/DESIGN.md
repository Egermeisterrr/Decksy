# Decksy · UI references

Read boards from left to right. These five PNGs are design references, not runtime assets. Build native Compose components and reuse tokens across screens. Product behavior and actual data take precedence over sample numbers and generated typography.

## First launch and study

Onboarding · Home · card front · card back

![Light onboarding, home and training](design/flow-light.png)

![Dark onboarding, home and training](design/flow-dark.png)

## Daily progress

Light in progress · light over goal · dark in progress · dark over goal

![Home at 13 and 30 cards against a daily goal of 20](design/home-states.png)

## Session end and settings

Below goal · first crossing · extra session · settings. The light board shows reminders off and the dark board shows them on. Both states exist in both themes.

![Light results and settings](design/results-light.png)

![Dark results and settings](design/results-dark.png)

## Implementation checklist

- Brand mark on onboarding, deck tile and results. Three overlapping white cards on cobalt with a gold four-point sparkle. Recreate as a scalable vector including an adaptive launcher icon. No alternate logos.
- Warm ivory, white cards and navy text in light mode. Midnight surfaces, slate cards and white text in dark mode. Keep the blue accents. Use dark text on the pastel pink, yellow and mint rating buttons in both themes.
- Keep the lesson free of settings, daily counts and streaks. Keep the card text horizontal even when the decorative backing is tilted. A vertical-axis flip takes about 300 ms. Slide to the next item. Respect reduced motion. The flame is static.
- Support compact screens, large text and long phrases. Wrap without clipping. Maintain 48 dp touch targets and accessible names for close, replay and settings. Announce progress and streak state with text. Avoid exposing the hidden answer to accessibility until flipped.
- Preview a long phrase, a two-line translation, disabled reminder time, Undo, an empty deck, an import error and unavailable speech. See [the spec](SPECIFICATION.md) for behavior beyond the boards.

## D05 implementation evidence

Runtime captures from the UI shell, compared with the first flow panels and the settings panels above:

| Theme | First launch | Settings |
|---|---|---|
| Light | [Onboarding](design/d05/onboarding-light.png) | [Reminder off](design/d05/settings-light.png) |
| Dark | [Onboarding](design/d05/onboarding-dark.png) | [Reminder on](design/d05/settings-dark.png) |

These historical shell captures do not represent the implemented Home, training and results screens. See docs/qa/D08.md for later runtime evidence.

## D21 settings and card flip

The [light](design/d21/settings-light.png) and [dark](design/d21/settings-dark.png) settings captures supersede the earlier settings panels. Group study controls together, keep the three theme options visible under Appearance and show the installed version in About. The captures use a sample version of 1.0.0.

The card rotation provides tap feedback. Keep the rounded surface free of rectangular overlays on the way [to the back](design/d21/flip-to-back.png) and [to the front](design/d21/flip-to-front.png). The speaker retains its own feedback.

## D13 and D14 deck management

The [approved board](https://github.com/Egermeisterrr/Decksy/blob/f6def5e047061054c9e4cf9494d3b2b82e20989b/docs/design/d13-d14-deck-management.png) uses the **A · From Home** flow. Select a deck by tapping its row or open Cards and Excluded with the details icon. Personal decks add editing actions.

| Theme | Decks | Excluded | Personal cards |
|---|---|---|---|
| Light | [Decks](design/d13-d14/decks-light.png) | [Excluded](design/d13-d14/excluded-light.png) | [Cards](design/d13-d14/personal-light.png) |
| Dark | [Decks](design/d13-d14/decks-dark.png) | [Excluded](design/d13-d14/excluded-dark.png) | [Cards](design/d13-d14/personal-dark.png) |
