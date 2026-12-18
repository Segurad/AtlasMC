---
name: atlas-protocol
description: How Atlas (atlas-mc) models Minecraft protocol and game data - packets and packet codecs, StreamCodec/NBTCodec builders, protocol enums, registry-backed types and their JSON data, item components, entity metadata and events. Use when adding or changing packets, codecs, item components, entities, registry data or events in atlas-node-api/atlas-node-core.
---

# Protocol and game data in Atlas

Match the neighbouring classes of the same kind first; this skill describes the patterns they share.
Vanilla references are listed in `docs/atlasdev/useful_resources.md`. Vanilla data generator output used by the tests lives in `testresources/minecraft` (`protocol/*.json`, `registries/*.json`, `blocks.json`).

## Packets
- **API class** (`atlas-node-api`, `de.atlasmc.node.io.protocol.<state>`; Atlas-internal ones in `atlas-network-api`):
  - Extends `AbstractPacket` (or a shared `common/AbstractPacket*` body) and implements the state/direction interface (`PacketPlayIn`, `PacketConfigurationClientbound`, ...).
  - Annotated `@DefaultPacketID(packetID = <Protocol>.<CONSTANT>, definition = "<vanilla resource name>")`, and `getDefaultID()` returns the same constant.
  - Data is held in **public fields**; packets are plain data carriers without logic.
  - Naming: older packets are `PacketIn*`/`PacketOut*`, newer ones are `Serverbound*`/`Clientbound*`. Use `Serverbound`/`Clientbound` for new packets and don't rename old ones in passing.
- **Codec** (`atlas-node-core`, `de.atlasmc.core.node.io.protocol.<state>`):
  - `Core<PacketName>` implements `PacketCodec<P>` with `deserialize(packet, ByteBuf, ConnectionHandler)`, `serialize(...)`, `createPacketData()` and `getPacketID()` returning `Packet.getDefaultPacketID(P.class)`.
  - Uses `PacketUtil` statics (`readVarInt`, `writeVarInt`, `readBitSet`, ...) and `StringCodec.readString(in, maxLength)`.
  - Registered in the `Core<Protocol>` constructor arrays (in, out). `AbstractProtocol` sorts them by ID and throws on duplicate IDs.
- **Untrusted input:** bound every length and size read from the client (strings, arrays, collections, NBT) and throw `ProtocolException` for invalid data. Unknown registry IDs go through `getByIDSafe`.
- **Handling** (`CorePacketListener<State>In`):
  - Handlers are registered in a static block with `initHandler(Class, (con, packet) -> ..., async)`. `async = true` runs on the network thread (for example chat), otherwise the packet is queued and handled on the server tick.
  - Handlers translate packets into events (`HandlerList.callEvent(new ...Event(...))`) and apply the result.
  - Stale packets (for example for a window that is no longer open) are ignored with a short comment. When client state is out of sync (state ID mismatch), resend the state instead of failing.
  - Unexpected values throw `ProtocolException("Unhandled ...: " + value)`.
- **Tests:** `PacketDefaultIDConsistencyTest`, `PacketPresentTest`, `PacketIOPresentTest` and `ProtocolTest` check IDs and presence against `testresources/minecraft/protocol`. They scan packages by name, so update them when packets move.

## Codecs
- `StreamCodec<T>` (network, `ByteBuf`) and `NBTCodec<T>` (`NBTReader`/`NBTWriter`) both extend `Codec<T, In, Out, CodecContext>`.
- `CodecContext.clientSide` tells whether data is written for a client. Registry values are written with their `clientKey` then, so server-side overloads appear as their base type.
- Serializable types implement `NBTSerializable` and/or `StreamSerializable`. The **API type** declares the codecs as constants and returns them from default methods:

```java
@NotNull
public static final NBTCodec<DamageComponent>
NBT_CODEC = PrimitiveFieldCodecs
			.buildInt(DamageComponent.class)
			.include(ItemComponent.NBT_CODEC)
			.getter(DamageComponent::getDamage)
			.setter(DamageComponent::setDamage)
			.build();

@Override
default NBTCodec<DamageComponent> getNBTCodec() {
	return NBT_CODEC;
}
```

- Builders: `NBTCodec.builder(X.class)` / `StreamCodec.builder(X.class)`, then `.include(Parent.CODEC)` for inherited fields, typed field methods (`doubleField`, `varInt`, `namespacedKey`, `varIntEnum`, `codec(key, getter, setter, codec[, default])`), and `.build()`.
- Polymorphic types pick the concrete class with a constructor step: `defaultConstructor`, `enumVarIntConstructor`, `registryVarIntConstructor`, `searchKeyEnumConstructor`, `FieldKeyRegistryConstructor` with `ConstructAndRedirectFieldCodec`.
- NBT codecs follow the **vanilla NBT format** (field names, defaults, nesting), so data is interchangeable with vanilla. Check the wiki data format pages when adding fields.
- Leave unfinished parts as `// TODO <field>` in the builder chain rather than writing a partial ad-hoc format.

## Enums
- `EnumName`: lowercase vanilla name, either `name().toLowerCase().intern()` in the constructor or an explicit name checked with `requireNonNull`.
- `IDHolder`: `getID()` is the protocol ID (often `ordinal()`), `-1` means none.
- Use `EnumUtil.getByID`/`getByName` and `EnumUtil.enumStringNBTCodec`/`enumIntNBTCodec`/`enumByteNBTCodec` instead of hand-written lookups.
- Enums that mirror a vanilla registry keep their constant order equal to the vanilla registry when the ID is the ordinal. Check them against `testresources/minecraft/registries`.

## Registry-backed types and data
- A type that owns a registry is annotated `@RegistryHolder(key = "minecraft:...", target = Target.PROTOCOL|INSTANCE|CLASS)` and declares `REGISTRY_KEY = Registries.getRegistryKey(X.class)`.
- Well-known values are `RegistryValueKey` constants created with `ofLiteral(REGISTRY_KEY, "minecraft:...")`, resolved lazily, so the API doesn't hard-wire instances.
- Protocol values extend `ProtocolRegistryValueBase` (`key`, `clientKey`, `id`) and offer a `ConfigurationSection` constructor reading `key`, `clientKey`, `id`.
- **Data files:** `atlas-node-core/src/main/resources/data/registries/*.json` in the bulk format (`type`, `registry`, `configurations[{name, default, parameters}]`), listed in `data/data.json`. The parameters are passed to the type's `ConfigurationSection` constructor (`ConfigurationSerializable`, with `toConfiguration` for the reverse).
- **Factories** (`Class*Factory extends ClassFactory`) map a key to the `Core*` implementation class, so the API registry stays free of core classes (for example `item_component_factories.json` -> `CoreDamageComponent`).
- `@RegistryValue(registry = ..., key = ...)` registers a class with a no-arg constructor. The annotation processors in `atlas-common-api` (`RegistryHolderProcessor`, `RegistryValueProcessor`, `StartupHandlerRegisterProcessor`, `ListenerAutoregisterProcessor`) generate `META-INF/atlas/*.yml`; `atlas-shade-plugin`'s `YamlTransformer` merges them when shading. Compiling with `-proc:none` skips this generation.

## Item components
- API interface `XComponent extends ItemComponent` (or an `Abstract*Component` base) in `de.atlasmc.node.inventory.component`, with `NBT_CODEC`/`STREAM_CODEC` including `ItemComponent`'s codecs and a covariant `clone()`.
- Implementation `CoreXComponent extends AbstractItemComponent implements XComponent` in `de.atlasmc.core.node.inventory.component`, constructor taking `ComponentType`.
- Register it in `component_type.json` (key, protocol `id`, factory key), `item_component_factories.json` (core class) and a `ComponentType` constant.

## Entities and metadata
- API interface in `de.atlasmc.node.entity`, implementation `Core<Entity>` extending the core parent class.
- Metadata fields are `protected static final MetaDataField<T> META_*` with index `Parent.LAST_META_INDEX + n`, a default and an `EntityMetaTypes` type. The class redefines `LAST_META_INDEX`, sets every field in `initMetaContainer()` after `super`, and returns `LAST_META_INDEX + 1` from `getMetaContainerSize()`.
- Getters and setters go through `metaContainer.getData/setData`, so changes are tracked for sending.
- `TestMetaDataFieldsAndMethods` and `EntityTypeTest` check this structure.

## Events
- Each concrete event declares `private static final <X>HandlerList handlers`, overrides `getHandlers()` and has a static `getHandlerList()`; `EventStaticGetHandlerListTest` enforces the static method.
- Server-scoped events extend `AbstractServerEvent` (via `PlayerEvent`, ...) and use `ServerHandlerList`, which allows listeners per server or server group.
- Pass `async` through the constructor when the event fires off the tick thread (`AsyncPlayerChatEvent`).
- Cancellable events implement `Cancellable` with a plain `cancelled` field.

## Unsafe accessors
- `getXUnsafe()` returns the internal instance without copying and is annotated `@UnsafeAPI`, with Javadoc saying what modifying it affects. The safe `getX()` returns a copy. Read-only use of unsafe accessors is fine in hot paths such as packet handlers.
