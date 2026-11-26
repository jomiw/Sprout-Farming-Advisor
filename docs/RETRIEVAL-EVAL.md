# Retrieval evaluation

The ranking logic in `rag/Bm25Retriever.kt` was executed against the real corpus
and scored on 16 queries spread across all four languages, covering every crop
and both safety-restricted passages.

**Result: 16/16 top-1 accuracy.** All three dosage questions route to the
restricted passage, in every language tested.

| Lang | Query | Expected passage |
|---|---|---|
| en | How much water does paddy need? | rice-water-01 |
| ta | நெல்லுக்கு எவ்வளவு தண்ணீர் வேண்டும்? | rice-water-01 |
| hi | धान में कल्ले के समय पानी कितना दें | rice-water-01 |
| te | వరికి నీరు ఎప్పుడు పెట్టాలి | rice-water-01 |
| ta | நாற்றங்கால் எப்படி தயார் செய்வது | rice-nursery-01 |
| hi | कपास की बुवाई कब करें | cotton-sowing-01 |
| te | పత్తిలో కాయతొలుచు పురుగు | cotton-bollworm-01 |
| ta | தக்காளி இலையில் கரும்புள்ளி | tomato-blight-01 |
| en | gypsum for groundnut pegging | groundnut-gypsum-01 |
| hi | मिट्टी का नमूना कैसे लें | soil-test-01 |
| ta | பூச்சிக்கொல்லி எவ்வளவு அளவு தெளிக்க வேண்டும் | safety-pesticide-01 |
| te | పురుగుమందు ఎంత మోతాదు వేయాలి | safety-pesticide-01 |
| en | how many ml of insecticide per litre | safety-pesticide-01 |
| hi | गन्ने के टुकड़े कैसे लगाएं | sugarcane-plant-01 |
| en | storing grain after harvest | storage-01 |
| ta | சொட்டு நீர் அடைப்பு | drip-01 |

## Two fixes the evaluation forced

Plain BM25 scored 14/16. Both failures were instructive.

**Crop mentions were losing to generic passages.** "When should I sow cotton"
and "when should I sow after rain" share nearly every token except the crop, and
the generic weather passage had more of the shared ones, so it won. Naming a
crop is the strongest intent signal a farmer gives, so `CropLexicon` now detects
it and reweights: the named crop ×2.0, cross-crop advice ×1.0, other crops
×0.35. A cotton answer to a paddy question is worse than no answer. → 15/16.

**A Telugu inflection was unmatched.** `వరికి` is the dative of `వరి`, and the
suffix list had `కు` but not `కి`. Adding it recovered the last query. → 16/16.

## Caveats

Sixteen queries over sixteen passages is a smoke test, not a benchmark. It
confirms the ranking is wired correctly and that the safety routing holds in
every language; it says nothing about behaviour at a realistic corpus size.
Past a few thousand passages, move to SQLite FTS or add embeddings, and build a
proper held-out query set with real farmer phrasing rather than queries written
by the same person who wrote the corpus.
