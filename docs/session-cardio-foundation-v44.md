# FitCore V44 — Session cardio persistence (4C.3A)

Additive foundation only. V43 and prior migrations remain unchanged. The existing session import guard in the service and UI deliberately remains enabled. No REST contract, frontend feature, template publication or endurance activity writes are introduced.

## Model
- WorkoutSession owns ordered WorkoutSessionCardioBlock rows (cascade and orphan removal). The original plan block ID is nullable provenance, not a foreign key; the embedded CardioPrescription is copied and instructions/order are independent.
- Pending/skipped blocks have no measured data. A completed block requires actual elapsed seconds > 0. Moving time, distance, actual start, heart rate, perceived intensity and notes are optional. Zero distance is a measured value, not a missing value. Moving seconds cannot exceed elapsed seconds. Result replacement updates the same block rather than creating another. Omission does not silently erase measured data.
- The aggregate rejects duplicate cardio orders, requires pending blocks to be resolved before completion, and prevents block mutations once the session is completed/cancelled. Cancellation retains block data but produces no endurance records. Old sessions contain an empty list and retain their lifecycle.
- No speed or pace is persisted. Existing endurance calculations use moving time and require distance; duration-only cardio must not be coerced into an EnduranceActivity with fake values.

## Next
4C.3B: transactional ownership checks, concurrency strategy (lock session for result and lifecycle mutations), complete import including cardio-only days, preserve cross-kind order and strength prescriptions, idempotent REST results and free-session creation. Keep old-client guards until a client can represent all cardio blocks. 4C.3C: exercise and cardio cards, manual result entry, reload/complete/cancel. 4C.3D: decide unified result projection or explicitly linked endurance records; never count the same result twice. Cancelled-session results retained as history but excluded from completed-session aggregates; define deletion/recovery semantics before enabling global tracking. Unknown distance, moving time or start must remain null; adjust existing endurance contracts and UI if necessary. No global statistics change in V44.
