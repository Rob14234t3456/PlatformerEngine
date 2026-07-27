# Physics & Collision

## Class overview

```mermaid
classDiagram
    class Sprite {
        <<libGDX>>
    }
    class Particle {
        +Vector2 velocity
        +static Solid onSolid
        +Line2 onSolidEdge
        +physicsStep()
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
        -Vector2 position
        -Vector2 velocity
        -Polygon2 baseShape
        -float friction
        +getShape() Polygon2
        +logic()
        +drawDebug(ShapeRenderer)
    }
    class OscillatingSquare {
        -float frameTime
        +logic()
    }
    class Solids {
        -static List~Solid~ solids
        +static createSolid() Solid
        +static createOscillatingSquare() OscillatingSquare
        +static logic()
        +static draw(ShapeRenderer)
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

    Sprite <|-- Particle
    Particle <|-- Player
    Player --> PlayerStates : playerState
    Solid <|-- OscillatingSquare
    Solids "1" o-- "*" Solid : registry
    Particle ..> Solids : queries every frame
    Solid --> Polygon2 : baseShape
    Polygon2 --> Line2 : getEdges()
    Particle --> Line2 : onSolidEdge
```

## Collision model

The player (and, in principle, any `Particle`) is **not** collided as a box against the world. Instead,
each frame the engine:

1. Computes where the particle *would* end up this frame if unobstructed (`trajectory`, a `Line2` from the
   current position to `current + velocity * delta`).
2. Tests that trajectory line against every edge of every `Solid` polygon currently registered in `Solids`.
3. On the first edge found whose intersection is correctly oriented (see below), snaps the particle to the
   intersection point and re-projects its velocity to run *along* that edge, scaled by `(1 - friction)`.
4. Otherwise, moves the particle the full distance along its (possibly modified) velocity.

This is a **swept-line** approach — it avoids simple tunneling through thin geometry at low-to-moderate
speeds, but it operates on individual line segments rather than solid volumes.

```mermaid
sequenceDiagram
    participant Main
    participant Player
    participant Particle as Particle (physicsStep)
    participant Solids
    participant Solid
    participant Line2

    Main->>Player: physicsStep()
    Player->>Particle: (inherited) physicsStep()
    Particle->>Particle: velocity.y += GRAVITY * delta
    Particle->>Particle: velocity += velocity * -AIR_RESISTANCE * delta
    Particle->>Particle: trajectory = Line2(position, position + velocity*delta)
    Particle->>Particle: onSolid = null; onSolidEdge = null

    loop for each Solid in Solids.getSolids()
        loop for each edge in solid.getShape().getEdges()
            Particle->>Line2: edge.intersection(trajectory)
            alt intersection present AND determinant > 0 AND onSolid still null
                Particle->>Line2: trajectory.parralelize(edge)
                Particle->>Particle: velocity = parallel * (1 - solid.friction) / delta
                Particle->>Particle: setPosition(intersection)
                Particle->>Particle: onSolid = solid; onSolidEdge = edge
            end
        end
    end

    Particle->>Particle: translate(velocity * delta)
```

### Orientation / winding requirement

`Line2.intersectionDeterminant` is the 2D cross product of the edge's direction and the trajectory's
direction. Only a **positive** determinant is accepted as a real collision — this is how the algorithm
tells "entering a solid from outside" apart from "exiting a solid" or grazing it from behind. It only
works correctly if **all solid polygons are wound clockwise**; this is a documented convention (see the
comment in `Particle.physicsStep`), not something enforced by `Polygon2` or the level editor.

### "First hit wins", not "closest hit"

The inner loop keeps whichever edge intersection it finds first (guarded by `Objects.isNull(onSolid)`),
in polygon/edge *iteration order* — **not** the intersection nearest to the particle's starting position
along the trajectory. At typical player speeds and solid sizes this is usually unnoticeable, but with fast
motion or overlapping solids it can resolve against the wrong surface. See
[code-review-report.md](code-review-report.md) for details.

### Friction and normals

- `Solid.friction` defaults to `PhysicsConstants.DEFAULT_FRICTION` (`0.005`) for every solid — there is
  currently no way to configure a different friction per solid from the level editor or the CSV format.
- `Line2.getNormal()` rotates the edge vector 90° and normalizes it; combined with the clockwise-winding
  convention, this normal points *outward* from the solid.
- `Player.jump()` uses the current edge's normal (tilted ±15° if left/right is held) as the jump direction,
  plus 15% of current velocity carried into the jump — this is what gives wall-jumps/ramp-jumps their
  directional feel.

## `PhysicsConstants`

| Constant | Value | Meaning |
|---|---|---|
| `GRAVITY` | `-12` | Applied to `velocity.y` every frame, scaled by delta time |
| `AIR_RESISTANCE` | `1` | Drag coefficient: `velocity += velocity * -AIR_RESISTANCE * delta` |
| `DEFAULT_FRICTION` | `0.005` | Fraction of velocity removed when resolving a collision along a surface |

These are modeled as an `enum` with a Lombok `@Getter` rather than plain `static final float` fields —
functionally equivalent, but an unusual choice for scalar constants (see code review report).

## Player state machine

`PlayerStates` is a thin enum wrapping a looping libGDX `Animation<TextureRegion>` per state
(`IDLE`, `WALKING`, `JUMPING`, `FALLING`). `Player.controls()` recomputes `playerState` from scratch every
frame via an if/else chain (grounded + input → `WALKING`/`IDLE`, airborne → `JUMPING`/`FALLING` based on
the sign of `velocity.y`) rather than through explicit state transitions. There's no dedicated state for
things like wall-sliding or landing — the animation just reflects instantaneous velocity/ground state.

### Controls

| Key | Action |
|---|---|
| `A` | Move left (or walk along current surface if grounded) |
| `D` | Move right (or walk along current surface if grounded) |
| `W` (just pressed, while grounded) | Jump, biased by current horizontal input and 15% of current velocity |

## Moving platforms — `OscillatingSquare`

`OscillatingSquare` is a `Solid` whose `logic()` override moves it in a circle of radius 3 around
`(3, 3)` (world space), advancing a phase counter by a **fixed** `0.01` per call rather than by
`Gdx.graphics.getDeltaTime()` — unlike every other moving thing in the engine. `Solid.logic()`'s base
implementation also special-cases carrying the player: `if (Player.onSolid == this) Player.getInstance().translate(velocity)`,
so standing on an `OscillatingSquare` moves the player with it.
