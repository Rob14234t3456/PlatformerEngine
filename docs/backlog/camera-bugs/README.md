# Backlog — camera bugs

Defects found by playing the game after the [camera backlog](../camera/) landed. Same file shape as
the feature items (Context / Scope / Definition of done), with one addition that is mandatory for
every item here:

> **Reproduce before you fix.** The first commit on each of these must be a test that *fails* against
> the current `main` behaviour and demonstrates the defect. Only then work out the fix. If the test
> you write passes on the first run, your model of the bug is wrong — say so and re-investigate
> rather than adjusting the test until it goes red.

## Reported symptoms, and which item owns each

| Symptom (reported) | Item |
|---|---|
| "the editor UI does not move with the camera (when placing polygons)" | [B-01](01-menu-world-surface.md) |
| "the camera doesn't move at all near the starting area" | [B-02](02-confiner-pins-camera.md) |
| "free look does not work at all" | [B-02](02-confiner-pins-camera.md), then [B-03](03-free-look-dead.md) |
| "seems to follow behind the player not ahead of it" | [B-04](04-camera-trails-player.md) |

## Dependency order

```mermaid
flowchart TD
    A["B-01 menu world surface"]
    B["B-02 confiner pins camera"]
    C["B-03 free look dead"]
    D["B-04 camera trails player"]
    B --> C
```

B-01, B-02 and B-04 are independent and can run simultaneously. B-03 must wait for B-02, because B-02
is expected to account for most of the free-look symptom and B-03 is the check for whatever remains.

## Conventions

As [the camera backlog's conventions](../camera/README.md), unchanged: tests under
`core/src/test/java`, global-registry tests extend `testsupport.AcceptanceTest`, constants are
class-owned `private static final float` on the class that uses them, and no comments or Javadoc are
added to production code.
