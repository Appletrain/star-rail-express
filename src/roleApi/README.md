# Native role extension contract

Role subclasses, skill handlers and component keys need the same binary type identities as the game. The `:role-api` classifier describes the supported Java surface of those native types. It is compile-only. Install the normal SRE mod at runtime. The classifier contains no entrypoint or working game logic.

Use `:api` for general integrations. In particular, use `PlayerParticipation.isActive`, `RoundTime.ticks` and `ClientCosmetics.current()` for round membership, timing and appearance. Role extensions can additionally use `RoleClient` and `RoleRuntime` for live queries. Never cache a server or world beyond its lifetime.

## Reading a shop quote or winner label

Use `StoreOfferBuyPayload.CODEC` to forward the original displayed quote inside a compatible envelope.
Use `key().role()` and `key().id()` together for lookup. Keep the quote opaque and preserve its
price and ticket on the wire. Only the server validates the ticket and executes the purchase.
Role authors register offers using the named `ShopEntry` constructors.

Call `WinnerIds.translationKey(prefix, qualifiedWinner)` for client labels and replays.
Provide the full translation key such as `game.win.star.example.watch` to support identical paths
in different namespaces. A translation is for display only and cannot decide the winner.

## Maintaining the declarations

- The seven files in this directory are the complete export list in the project's named namespace. The compiler takes only these files as inputs. Adding a public class or member to the game does not export it.
- One blank line separates types. Names use JVM internal form. Flags are comma-separated ASM access names in lower case. A dash denotes an empty list or absent generic signature. Fields can carry a literal constant after the signature.
- Include the declarations required by Java inheritance, default methods, generic bounds and both sides of named inner classes. Do not export a mod initializer, a Mixin, a mutable service implementation or a retired entry point to fix a missing import. Prefer a narrow operation in the base API.
- Use `./gradlew build publishToMavenLocal --no-daemon` or the Windows wrapper. The `verifyRoleApi` task checks the remapped declarations against the game, including class hierarchy, descriptors, generic types, exceptions and constants. Rebuild consumers through the workspace so Loom refreshes its cache.
- The unremapped and remapped role classifiers must stay out of the game and out of release archives. A declaration has no callable implementation. Calling a concrete method on the classifier throws immediately.

```text
class name flags parent interfaces signature
  inner binaryName flags enclosingName simpleName
  field name flags descriptor signature [constant]
  method name flags descriptor signature exceptions
```
