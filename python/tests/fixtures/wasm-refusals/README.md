<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary: see LICENSE. -->
# Refusal fixtures of the browser kernel rules

Hand-made WebAssembly files, one per static rule of `drishti_sdk/_browser_wasm.py`, copied byte for byte from drishti-math
`rust/tests/fixtures/refusals/` (written there by `rust/test_build_wasm.py --write-fixtures`, commit 53ece39). drishti-math's own
checker (`rust/build_wasm.py`) and this one read the same files, so the two agree rule by rule. `SHA256SUMS` pins them; refresh both
together when drishti-math adds a fixture.
