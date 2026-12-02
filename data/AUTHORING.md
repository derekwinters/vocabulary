# Authoring guide for word content

Each `data/authored/level-XX.jsonl` line is one JSON object for a word from
`data/candidates/level-XX.jsonl`:

```json
{"word": "sardonic", "keep": true,
 "examples": [
   {"text": "She gave me a sardonic little smile when I said I'd be on time.", "contexts": ["social", "work"]},
   {"text": "His sardonic texts are funny until you can't tell if he's joking.", "contexts": ["relationships", "tech"]},
   {"text": "Don't get sardonic with the waiter, he's doing his best.", "contexts": ["food", "social"]}
 ],
 "usageTip": "Use it for humor that is mocking and a little bitter, more cutting than 'sarcastic'.",
 "tags": ["social", "emotions", "casual"]}
```

Rules
- All text is original. Never copy sentences from dictionaries, books, songs, films or websites.
- Examples sound like real casual speech or texting: daily life, friends, family, work, errands, hobbies.
  Each example must contain the headword or an inflected form of it (e.g. vouch, vouched, vouching).
  The example must use the word in the sense of the candidate's `definition`.
- Levels 1-3: 1-3 examples. Levels 4-12: exactly 3 examples, each in a different everyday context. The level is the word's published level, after any demotion.
- `contexts` on each example: 1-2 topic tag ids describing the situation.
- `usageTip`: one sentence (max ~160 chars) on when/how to use it in conversation; may contrast a common synonym.
  Must not just restate the definition.
- `tags`: 1-3 topic ids + exactly 1-2 register ids (casual, formal, written, slang). At least one of each group.
- `keep: false` (with only `word` and `keep`) for words that are not useful in everyday conversation:
  obscure technical, archaic, narrow jargon, spelling variants (e.g. British -ise duplicates), offensive,
  violent or distressing, or misleading because the frequency comes from another sense/name.
- Optional `definition`: a short plain-English override when the candidate definition is unclear, overly
  technical or wrong for the common sense. It must not contain the headword or its inflections.
- Optional `placementEligible: false` when the definition is too ambiguous for a multiple-choice quiz.

Topic tags: everyday, home, family, food, work, money, tech, health, body, emotions, relationships, social,
communication, travel, nature, weather, time, shopping, entertainment, sports, school, politics, law, science, arts.
Register tags: casual, formal, written, slang.
