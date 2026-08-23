# 18 · Success Criteria

> 🏁 The project is successful only if every item below is true — not "mostly true."


## Generation

- [ ] Future trains can be generated automatically
- [ ] Generation is idempotent
- [ ] The booking horizon automatically advances
- [ ] Coach composition is realistic
- [ ] Seats are generated correctly and deterministically
- [ ] Routes are valid against the railway network graph
- [ ] Timetables are internally consistent
- [ ] No impossible train conflicts are generated

## Real-time operations

- [ ] Track occupancy is managed correctly
- [ ] Platform occupancy is managed correctly
- [ ] Train priority works as configured
- [ ] Siding/holding works
- [ ] Delays feel realistic (not universal, not absent)
- [ ] Delays can propagate to other trains
- [ ] Simulation can run at 1x real time
- [ ] Simulation can run faster than real time
- [ ] Simulation can pause / resume / reset
- [ ] Every train has a live runtime state
- [ ] Train positions can be visualized
- [ ] Train events are streamed in real time

## Control & AI

- [ ] Admins can control simulations end to end
- [ ] Simulation runs are reproducible from a seed
- [ ] Simulations can be replayed
- [ ] AI can analyze the operational environment
- [ ] AI can recommend actions
- [ ] AI cannot bypass deterministic constraints, ever
- [ ] AI actions are fully auditable

## Platform integration

- [ ] Frontend receives live updates efficiently (no per-second polling)
- [ ] System survives restarts without corrupting state
- [ ] Duplicate events do not corrupt state
- [ ] System scales horizontally where appropriate
- [ ] The architecture integrates cleanly with existing RailConnect service boundaries



---

> 🗣️ The test that matters most: an operator asks *"Where is Train 12951 right now, and why is it delayed?"* and the system answers — location, speed, status, delay, cause, propagation trace, and the dispatcher's reasoning — without anyone needing to dig through logs.

