# Physics & Collision

> See [data-model.md](data-model.md) for how particle/edge data is actually laid out and kept in
> sync; this doc covers the collision *algorithm* and gameplay-facing physics.

## Class overview

```mermaid
classDiagram
    class Particle {
        -int entity
        -int row
        +getX() float
        +getY() float
        +getVx() float
        +getVy() float
        +addVelocity(dvx, dvy)
        +getContactSolid() Solid
        +getContactEdge() Line2
    }
    class Player {
        -static Player INSTANCE
        +float MOVE_SPEED
        +float JUMP_SPEED
        +controls()
        +draw(Batch)
        -jump()
        -moveLeft(delta)
        -moveRight(delta)
    }
    class PlayerStates {
        <<enum>>
        IDLE
        WALKING
        JUMPING
        FALLING
        +Animation~TextureRegion~ getAnimation()
    }
    class Solid {
        -int entity
        -boolean shapeDirty
        -Vector2 position
        -Vector2 velocity
        -Polygon2 baseShape
        -float friction
        +addVertex(Vector2)
        +getShape() Polygon2
        +logic()
        +drawDebug(ShapeRenderer)
    }
    class OscillatingSquare {
        -float frameTime
        +logic()
    }
    class Solids {
        +static createSolid() Solid
        +static createOscillatingSquare() OscillatingSquare
        +static logic()
        +static draw(ShapeRenderer)
    }
    class PhysicsWorld {
        -World world
        -ParticleTable particles
        -EdgeTable edges
        +syncSolids(List~Solid~)
        +step(delta)
    }
    class PhysicsSystem {
        +static step(PhysicsWorld, row, delta)
        +static stepAll(PhysicsWorld, delta)
    }
    class ParticleTable {
        +addParticle() int
        +x(row) float
        +y(row) float
        +contactEdgeRow(row) int
    }
    class EdgeTable {
        +addEdge(...) int
        +ownerEntity(row) int
    }
    class Polygon2 {
        +List~Vector2~ vertices
        +getEdges() List~Line2~
        +cpy() Polygon2
        +transform(Vector2) Polygon2
    }
    class Line2 {
        +Vector2 vector1
        +Vector2 vector2
        +getNormal() Vector2
        +intersection(Line2) Optional~Vector2~
        +intersectionDeterminant(Line2) float
        +parralelize(Line2) Vector2
    }

    Particle <|-- Player
    Player --> PlayerStates : playerState
    Solid <|-- OscillatingSquare
    Solids ..> PhysicsWorld : createSolid/clearSolids
    Particle ..> PhysicsWorld : reads/writes its row
    PhysicsWorld --> ParticleTable
    PhysicsWorld --> EdgeTable
    PhysicsWorld ..> PhysicsSystem : step delegates to
    PhysicsSystem ..> ParticleTable : reads/writes rows
    PhysicsSystem ..> EdgeTable : sweeps every row
    Solid --> Polygon2 : baseShape
    Polygon2 --> Line2 : getEdges()
    Particle ..> Line2 : getContactEdge() materializes one
```

`Particle` no longer extends libGDX's `Sprite` - it implements
[`Positioned`](../core/src/main/java/bob/platformer/engine/render/Positioned.java) instead, and reads
its position straight out of `ParticleTable`. See [data-model.md](data-model.md) for why, and for how
`Solid` gets flattened into `EdgeTable` rows.

## Collision model

The player (and, in principle, any `Particle`) is **not** collided as a box against the world. Instead,
each frame the engine:

1. Computes where the particle *would* end up this frame if unobstructed (a trajectory from the
   current position to `current + velocity * delta`).
2. Tests that trajectory against every row of the shared `EdgeTable` - the flattened edges of every
   `Solid` currently registered in `Solids`, kept in sync by `PhysicsWorld.syncSolids()` (see
   [data-model.md](data-model.md)) rather than rebuilt from `Solid.getShape()` on every check.
3. Of every edge whose intersection is correctly oriented (see below), snaps the particle to the
   **nearest** one along the trajectory and re-projects its velocity to run *along* that edge, scaled
   by `(1 - friction)`.
4. Otherwise, moves the particle the full distance along its (possibly modified) velocity.

This is a **swept-line** approach - it avoids simple tunneling through thin geometry at low-to-moderate
speeds, but it operates on individual line segments rather than solid volumes, and (as today) collides
against the particle's single point/origin rather than any real extent (a reserved-but-unread
`RADIUS` column in `ParticleTable` is the intended hook for a future circle-based model).

```mermaid
sequenceDiagram
    participant Main
    participant PhysicsWorld
    participant PhysicsSystem
    participant ParticleTable
    participant EdgeTable
    participant EdgeMath

    Main->>PhysicsWorld: syncSolids(Solids.getSolids())
    Note over PhysicsWorld: flattens any changed Solid into EdgeTable rows
    Main->>PhysicsWorld: step(delta)
    PhysicsWorld->>PhysicsSystem: stepAll(delta)

    loop for each particle row
        PhysicsSystem->>ParticleTable: read x, y, vx, vy
        PhysicsSystem->>PhysicsSystem: vy += GRAVITY * delta; v += v * -AIR_RESISTANCE * delta
        PhysicsSystem->>PhysicsSystem: trajectory = (x, y) -> (x, y) + velocity * delta

        loop for each edge row, tracking the smallest fraction seen
            PhysicsSystem->>EdgeMath: determinant(edge, trajectory)
            alt determinant > 0
                PhysicsSystem->>EdgeMath: intersect(edge, trajectory)
                alt hit, and nearer than the best seen so far
                    PhysicsSystem->>PhysicsSystem: record this edge as the new best
                end
            end
        end

        alt a best edge was found
            PhysicsSystem->>EdgeMath: parallelize(displacement, bestEdge)
            PhysicsSystem->>ParticleTable: setContactEdgeRow(row, bestEdge)
        else
            PhysicsSystem->>ParticleTable: clearContact(row)
        end
        PhysicsSystem->>ParticleTable: write x, y, vx, vy
    end
```

**There is exactly one way to step physics:** `PhysicsWorld.step(delta)`, which steps every
registered row in one pass **without going through any `Particle` object**. `Particle` deliberately
has no step method of its own. One used to - a `physicsStep()` that delegated to `PhysicsSystem.step`
for its own row - and because only tests ever called it, the whole `Particle`/`Player` suite went on
passing while the game's actual path was broken by the discarded-velocity bug described in
[data-model.md](data-model.md). Tests now drive `PhysicsWorld.step(delta)` exactly as `Main` does,
and `PlayerTest.inputIsVisibleToAWorldLevelPhysicsStep` covers the input → step handoff specifically.

The consequence to keep in mind when adding to `Particle`: anything the sweep needs to see must be in
the row *before* `step()` runs. Nothing about a `Particle` subclass is visible to it otherwise - which
is why `Player.controls()` writes velocity through `addVelocity`/`setVelocity`.

### Orientation / winding requirement

`EdgeMath.determinant` (an allocation-free port of `Line2.intersectionDeterminant`) is the 2D cross
product of the edge's direction and the trajectory's direction. Only a **positive** determinant is
accepted as a real collision - this is how the algorithm tells "entering a solid from outside" apart
from "exiting a solid" or grazing it from behind. It only works correctly if **all solid polygons are
wound clockwise**; this is a documented convention (see the comment in `PhysicsSystem.step`).

Winding is enforced at **authoring time**. `Polygon2.signedArea()` is the shoelace area — in the
engine's y-**up** world space a clockwise polygon has a **negative** area — and `isClockwise()` and
`reverse()` are built on it. While the polygon tool has three or more vertices buffered, `EditorMenu`
reports the winding on the status line (`CW - ok` / `CCW - will be reversed`), and on commit a
counter-clockwise polygon is reversed via `Solid.reverseWinding()` before it reaches the physics
model. Committed edges also draw a midpoint arrowhead in `Solids.drawWireframe`, so the winding is
visible rather than merely stated — the wireframe overlay is off by default and toggled from the `F1`
debugger menu ("Wireframe: on/off"); the solids themselves are always drawn as a dark grey fill.

Two things this does *not* cover. Self-intersecting polygons have an ambiguous winding — the signed
area is the difference of the lobes — and are left to the curve validator. And solids loaded from
level files are not checked or corrected: nothing in `LevelLoader` or `LevelSaver` validates winding,
so a counter-clockwise polygon saved before this was enforced stays counter-clockwise.

### Nearest hit wins

The sweep tracks the intersection with the smallest trajectory-parametric fraction across every edge
row, not whichever edge happens to be iterated first - see
`step_resolvesAgainstNearestIntersection_notFirstIteratedOne` in `ParticleTest`. `EdgeMathTest`
pins the scalar intersection math itself against `Line2`, the object-oriented implementation it was
ported from.

### Friction and normals

- `Solid.friction` defaults to `PhysicsConstants.DEFAULT_FRICTION` (`0.005`) for every solid - there is
  currently no way to configure a different friction per solid from the level editor or the CSV format.
  It's carried into `EdgeTable`'s `FRICTION` column when a solid's edges are flattened.
- `Line2.getNormal()` rotates the edge vector 90° and normalizes it; combined with the clockwise-winding
  convention, this normal points *outward* from the solid. `Particle.getContactEdge()` materializes a
  `Line2` from the contact edge row on demand, so `getNormal()` is still available wherever it's needed
  (e.g. `Player.jump()`) without the sweep itself ever constructing one.
- `Player.jump()` uses the current edge's normal (tilted ±15° if left/right is held) as the jump
  direction, plus 15% of current velocity carried into the jump - this is what gives wall-jumps/ramp-jumps
  their directional feel.

## `PhysicsConstants`

| Constant | Value | Meaning |
|---|---|---|
| `GRAVITY` | `-12` | Applied to `velocity.y` every frame, scaled by delta time |
| `AIR_RESISTANCE` | `1` | Drag coefficient: `velocity += velocity * -AIR_RESISTANCE * delta` |
| `DEFAULT_FRICTION` | `0.005` | Fraction of velocity removed when resolving a collision along a surface |

These are modeled as an `enum` with a Lombok `@Getter` rather than plain `static final float` fields -
functionally equivalent, but an unusual choice for scalar constants (see code review report).

## Contact state

`onSolid`/`onSolidEdge` used to be fields on `Particle` (`onSolid` was even `static`, shared by every
particle that would ever exist - see code-review-report.md #5, now resolved). Contact is now derived
per-instance from each particle's own row:

- `Particle.getContactSolid()` follows `contactEdgeRow -> EdgeTable.ownerEntity -> SolidRef` and
  returns the owning `Solid`, or `null` if the row's contact index is `-1` (airborne).
- `Particle.getContactEdge()` materializes a `Line2` from that same edge row's coordinates.

Two particles landed on different (or the same) solids now have entirely independent contact state -
see `eachParticleHasIndependentContactState` in `ParticleTest`.

## Player state machine

`PlayerStates` is a thin enum wrapping a looping libGDX `Animation<TextureRegion>` per state
(`IDLE`, `WALKING`, `JUMPING`, `FALLING`). `Player.controls()` recomputes `playerState` from scratch every
frame via an if/else chain (grounded + input → `WALKING`/`IDLE`, airborne → `JUMPING`/`FALLING` based on
the sign of `velocity.y`) rather than through explicit state transitions. There's no dedicated state for
things like wall-sliding or landing - the animation just reflects instantaneous velocity/ground state.

### Controls

| Key | Action |
|---|---|
| `A` | Move left (or walk along current surface if grounded) |
| `D` | Move right (or walk along current surface if grounded) |
| `W` (just pressed, while grounded) | Jump, biased by current horizontal input and 15% of current velocity |

## Moving platforms - `OscillatingSquare`

`OscillatingSquare` is a `Solid` whose `logic()` override moves it in a circle of radius 3 around
`(3, 3)` (world space), advancing a phase counter by a **fixed** `0.01` per call rather than by
`Gdx.graphics.getDeltaTime()` - unlike every other moving thing in the engine. `Solid.logic()`'s base
implementation is just `position.add(velocity)`, so `Solid.velocity` is a **per-frame displacement**,
not a per-second velocity.

Carrying a rider is not a special case any more. `Solid.logic()` used to translate the player
directly when it was the player's contact solid; the sweep now runs in the moving edge's own frame
(see below), which both stops a platform driving through a particle that never moved and produces the
carry as a consequence of ordinary friction. Keeping the direct translate alongside it would
double-count, converging a rider to twice the platform's speed.

`PhysicsWorld` copies each solid's `velocity` into the `DX`/`DY` columns of its flattened edge rows,
and `PhysicsSystem` sweeps the trajectory `(P + de) -> (P + dp)` against the edge's stored (already
moved) endpoints, so the relative displacement is `dp - de`. Resolution therefore produces a *relative*
velocity, and the edge's own displacement is added back before the result is stored. For a static edge
`de` is zero and this is exactly the plain world-frame sweep.

How briskly a rider picks up the platform's speed is now governed by `Solid.DEFAULT_FRICTION`
(`.005f`), which is low enough that riding feels noticeably slippery; that constant is the knob.
