# Specification

Behaviour of the app, one page per area. Every requirement has an ID; code comments and unit
tests reference these IDs. Change the spec before the code.

| Page | IDs | Covers |
| --- | --- | --- |
| [privacy.md](privacy.md) | PRIV-001 … PRIV-004 | No internet access, on-device data, the permission set, the privacy policy |
| [store-listing.md](store-listing.md) | STORE-SHOT-001 … STORE-SHOT-016, STORE-ICON-001 … STORE-ICON-005, STORE-GRAPHIC-001 … STORE-GRAPHIC-007, STORE-LIST-001 … STORE-LIST-008, STORE-DOCS-001 | Google Play phone screenshots: the shots, their frozen inputs, layout, recording (on a deliberate label) and verifying; the store icon rendered from the launcher icon and the feature graphic's text and two showcase phones; the listing text, its claims' requirement IDs, the drift check and the release's listing zip; the app's launcher label matching the store title |

Every page except this one starts with a store marker line, `<!-- store: headline -->` or
`<!-- store: omit -->`, saying whether the Google Play listing must mention it
([STORE-LIST-002](store-listing.md#listing-text)).

A bold **Invariant — …** sentence marks a rule a technically-correct implementation could still
break; treat it as a hard constraint on *how* the behaviour is built, not only what it outputs.
