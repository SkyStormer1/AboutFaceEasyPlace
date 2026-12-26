package com.skystormer.aboutfaceeasyplace

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import fi.dy.masa.litematica.data.DataManager
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement
import fi.dy.masa.litematica.world.SchematicWorldHandler
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.BlockItem
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.EmptyBlockGetter
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.phys.shapes.Shapes
import java.nio.file.Files
import java.nio.file.Path

/**
 * Block substitutes: profiles you make ("All glass", "Stone"), each a list of groups of blocks. In a
 * group every block is a substitute for every other, so friends of friends count: a block added to
 * a group that shares a block with another group of the same profile joins the two. Profiles are
 * kept for every schematic; each placement switches substitutes on or off (off until you turn it
 * on) and can leave out any of the profiles.
 *
 * Where a placement has them on, a substitute counts as the right block everywhere Litematica
 * looks: the verifier counts it correct, the overlay shows nothing to do, and Easy Place leaves it
 * alone. Where nothing is there yet, Easy Place puts down whichever of the block and its
 * substitutes you have, the one in your hand first.
 *
 * A substitute carries the block's shape across: a stair keeps its facing and half, a slab its
 * type, by the properties the two blocks share. It only counts where those agree and it takes up
 * the same space, so in a group of bricks and stairs, only a stair is a substitute for a stair.
 *
 * Kept in `config/aboutfaceeasyplace-substitutions.json`. Litematica's chunk builder threads ask
 * [shown] for every block they draw, so what they read is an unchanging snapshot ([areas]),
 * replaced whole on the client thread.
 */
object Substitutions {

    /**
     * A profile: a name you give it, and its groups, none sharing a block. Known to placements by
     * [id], which stays the same when it is renamed.
     */
    class Profile(val id: String, var name: String, val groups: MutableList<Set<Block>> = ArrayList()) {

        /**
         * Blocks of its groups that this game does not have, as with a mod taken out or in an older
         * Minecraft: by id, for each group they are in. They go where the group goes, and are saved with it.
         */
        internal val missing = HashMap<Set<Block>, Set<String>>()

        /** Groups with fewer than two blocks in this game, so none here: all their ids, saved again as they were. */
        internal val hidden = ArrayList<List<String>>()

        /**
         * Puts [blocks] in as a group, in place of the group at [index] (or as a new one, at the end):
         * any other group sharing a block with it joins it. Fewer than two blocks takes the group away.
         */
        fun setGroup(index: Int?, blocks: Set<Block>) = setGroup(index, blocks, emptySet())

        /** [gone]: the ids in it that this game does not have. */
        internal fun setGroup(index: Int?, blocks: Set<Block>, gone: Set<String>) {
            val ids = LinkedHashSet(gone)
            val at = if (index != null && index in groups.indices) index else groups.size
            if (at < groups.size) {
                val before = groups[at]
                val had = missing[before]
                removeGroup(at)
                // With no block of the old group left, it is another group.
                if (had != null && before.any { it in blocks }) ids += had
            }
            if (blocks.size < 2) return
            val merged = LinkedHashSet(blocks)
            val iterator = groups.listIterator()
            var removedBefore = 0
            while (iterator.hasNext()) {
                val position = iterator.nextIndex()
                val group = iterator.next()
                if (group.any { it in merged }) {
                    merged += group
                    missing.remove(group)?.let { ids += it }
                    iterator.remove()
                    if (position < at) removedBefore++
                }
            }
            groups.add((at - removedBefore).coerceIn(0, groups.size), merged)
            if (ids.isNotEmpty()) missing[merged] = ids
        }

        /** Takes the group at [index] away. */
        fun removeGroup(index: Int) {
            missing.remove(groups.removeAt(index))
        }

        /** Takes every group away. */
        fun clear() {
            groups.clear()
            missing.clear()
            hidden.clear()
        }
    }

    /** What a placement has chosen: whether substitutes apply in it, and which profiles (by id) it leaves out. */
    data class PlacementChoice(var on: Boolean = false, val off: MutableSet<String> = HashSet())

    /** A placement's box, corner to corner. */
    private data class Bounds(val minX: Int, val minY: Int, val minZ: Int, val maxX: Int, val maxY: Int, val maxZ: Int) {
        fun contains(x: Int, y: Int, z: Int) = x in minX..maxX && y in minY..maxY && z in minZ..maxZ
    }

    /** A placement with substitutes on, as a box and each block's substitutes there, for the chunk builder threads. */
    private class Area(val box: Bounds, val substitutes: Map<Block, Set<Block>>)

    /** The profiles, in the order they were made. */
    val profiles: MutableList<Profile> = ArrayList()

    /** A new profile with an id no other has. */
    fun newProfile(name: String): Profile {
        var n = profiles.size + 1
        while (profiles.any { it.id == "profile$n" }) n++
        return Profile("profile$n", name).also { profiles += it }
    }

    /** Takes [profile] away, and out of what placements leave out, as a new one may get its id. */
    fun remove(profile: Profile) {
        profiles.remove(profile)
        choices.values.forEach { it.off.remove(profile.id) }
    }

    private val GSON = GsonBuilder().setPrettyPrinting().create()

    private val file: Path
        get() = FabricLoader.getInstance().configDir.resolve("aboutfaceeasyplace-substitutions.json")

    /** Each placement's choice, by [keyOf]. */
    private val choices = HashMap<String, PlacementChoice>()

    @Volatile
    private var areas: List<Area> = emptyList()

    /** Each block's substitutes, by the profiles left out, until a profile or a choice changes. */
    private val tables = HashMap<Set<String>, Map<Block, Set<Block>>>()

    /** The blocks each item places: a sign and its wall sign. */
    private val blocksByItem by lazy { BuiltInRegistries.BLOCK.groupBy { it.asItem() } }

    private var ticks = 0
    private var broken = false

    /** Whether any placement has substitutes on, for Litematica's hooks to skip the rest when not. */
    @JvmStatic
    val active: Boolean get() = areas.isNotEmpty()

    // ---- What Litematica's hooks ask ----

    /**
     * Whether [client] at x, y, z is an allowed substitute for [schematic]: in a group with it, in a
     * profile the placement there uses, agreeing with the schematic's block on every property they
     * share, and the same shape (so in a group of bricks and stairs, only a stair counts for a stair).
     */
    @JvmStatic
    fun matches(x: Int, y: Int, z: Int, schematic: BlockState, client: BlockState): Boolean {
        if (schematic === client || schematic.isAir || client.isAir || schematic.block === client.block) return false
        val area = areas.firstOrNull { it.box.contains(x, y, z) } ?: return false
        val substitutes = area.substitutes[schematic.block] ?: return false
        return client.block in substitutes && shapesAgree(schematic, client) && sameShape(schematic, client)
    }

    /** What Litematica should take the schematic to hold at [pos], with [client] there: [client] when it [matches]. */
    @JvmStatic
    fun shown(pos: BlockPos, schematic: BlockState, client: BlockState): BlockState =
        if (matches(pos.x, pos.y, pos.z, schematic, client)) client else schematic

    /**
     * The block Easy Place should put at [pos], where the schematic has [schematic]: what is
     * already there when it is an allowed substitute (so Easy Place leaves it alone); else, where the
     * spot is free, the block in your hand when it is the schematic's or an allowed substitute, then
     * the schematic's when you have it, then what [Stripping] can make it from, then the first
     * substitute you have; else the schematic's.
     */
    @JvmStatic
    fun toPlace(pos: BlockPos, schematic: BlockState): BlockState {
        val minecraft = Minecraft.getInstance()
        val client = minecraft.level?.getBlockState(pos) ?: return schematic
        if (matches(pos.x, pos.y, pos.z, schematic, client)) return client
        // Its own block is there already: a substitute in your hand is no reason to ask for that instead.
        if (client.block === schematic.block) return schematic
        val player = minecraft.player ?: return schematic
        heldSubstitute(pos, schematic, player)?.let { return it }
        if (has(player, schematic.block)) return schematic
        Stripping.toPlace(schematic, player)?.let { return it }
        val have = substitutesAt(pos, schematic).firstOrNull { has(player, it) && fits(schematic, it) } ?: return schematic
        return substituted(schematic, have)
    }

    /**
     * The schematic as this mod's own planning sees it: like [shown], and where nothing is there
     * yet, the substitute in your hand, or what [Stripping] is making it from, so the block you are
     * about to place is the one it lines up.
     */
    fun planningView(schematic: BlockGetter): BlockGetter = object : BlockGetter {
        override fun getBlockState(pos: BlockPos): BlockState {
            val state = schematic.getBlockState(pos)
            if (state.isAir) return state
            val minecraft = Minecraft.getInstance()
            val client = minecraft.level?.getBlockState(pos) ?: return state
            if (matches(pos.x, pos.y, pos.z, state, client)) return client
            if (client.block === state.block) return state
            val player = minecraft.player ?: return state
            return heldSubstitute(pos, state, player)
                ?: Stripping.toPlace(state, player)?.takeIf { it.block === heldBlock(player) }
                ?: state
        }

        override fun getBlockEntity(pos: BlockPos): BlockEntity? = schematic.getBlockEntity(pos)
        override fun getFluidState(pos: BlockPos): FluidState = schematic.getFluidState(pos)
        override fun getHeight(): Int = schematic.height
        override fun getMinY(): Int = schematic.minY
    }

    /** The substitutes for [state] at [pos], whatever their shape: none where no placement with substitutes on covers it. */
    private fun substitutesAt(pos: BlockPos, state: BlockState): Set<Block> =
        areas.firstOrNull { it.box.contains(pos.x, pos.y, pos.z) }?.substitutes?.get(state.block).orEmpty()

    /** Whether [block] is still the same shape as [state] once put in. */
    private fun fits(state: BlockState, block: Block): Boolean = sameShape(state, substituted(state, block))

    private fun heldBlock(player: Player): Block? = (player.mainHandItem.item as? BlockItem)?.block

    /** [state] as the block in your hand, when that is an allowed substitute for it at [pos]. */
    private fun heldSubstitute(pos: BlockPos, state: BlockState, player: Player): BlockState? {
        val held = player.mainHandItem.item as? BlockItem ?: return null
        // By the item, as one item places several: a sign's its wall sign too, a torch's the wall torch.
        return substitutesAt(pos, state).firstOrNull { it.asItem() === held && fits(state, it) }?.let { substituted(state, it) }
    }

    /** Whether the two take up the same space: a full block for a full block, a stair for a stair facing the same way. */
    private fun sameShape(a: BlockState, b: BlockState): Boolean =
        Shapes.equal(a.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), b.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))

    /** Whether the two blocks agree on every property they both have (a stair's facing, a slab's type). */
    private fun shapesAgree(a: BlockState, b: BlockState): Boolean {
        for (property in b.properties) {
            val same = a.block.stateDefinition.getProperty(property.name) ?: continue
            if (BlockStates.valueName(a, same) != BlockStates.valueName(b, property)) return false
        }
        return true
    }

    /** [state]'s shape on [block]: each property they share set the same, the rest as [block] comes. */
    fun substituted(state: BlockState, block: Block): BlockState {
        var out = block.defaultBlockState()
        for (property in block.stateDefinition.properties) {
            val same = state.block.stateDefinition.getProperty(property.name) ?: continue
            out = BlockStates.withValueNamed(out, property, BlockStates.valueName(state, same))
        }
        return out
    }

    /** Whether you have [block] to place: anywhere in the inventory or the other hand, or by being in creative. */
    fun has(player: Player, block: Block): Boolean {
        if (player.hasInfiniteMaterials()) return true
        val inventory = player.inventory
        val item = block.asItem() as? BlockItem ?: return false
        return player.offhandItem.item === item || (0 until Inventory.INVENTORY_SIZE).any { inventory.getItem(it).item === item }
    }

    // ---- Placements ----

    /** What a placement is known by across sessions: its schematic's file and its own name. */
    fun keyOf(placement: SchematicPlacement): String =
        "${placement.schematicFile?.fileName?.toString() ?: ""}|${placement.name}"

    fun choiceFor(placement: SchematicPlacement): PlacementChoice = choices.getOrPut(keyOf(placement)) { PlacementChoice() }

    /** Every placement loaded now, in Litematica's order. */
    fun placements(): List<SchematicPlacement> = try {
        DataManager.getSchematicPlacementManager().allSchematicsPlacements.toList()
    } catch (e: LinkageError) {
        emptyList()
    }

    /** The placement Litematica has selected, or else the first one you are standing in. */
    fun currentPlacement(): SchematicPlacement? {
        val manager = DataManager.getSchematicPlacementManager()
        manager.selectedSchematicPlacement?.let { return it }
        val pos = Minecraft.getInstance().player?.blockPosition() ?: return null
        return placements().firstOrNull { p -> boxesOf(p).any { it.contains(pos.x, pos.y, pos.z) } }
    }

    /** Switches substitutes on or off in [placement], saves, and redraws it. */
    fun setOn(placement: SchematicPlacement, on: Boolean) {
        choiceFor(placement).on = on
        changed()
    }

    /** After a profile or a placement's choice changed: saved, the snapshot rebuilt, every placement redrawn. */
    fun changed() {
        save()
        tables.clear()
        refresh()
    }

    /** Called every client tick; the snapshot follows placements that are added, moved or removed. */
    fun tick() {
        if (broken) return
        if (++ticks % REFRESH_TICKS == 0) refresh()
    }

    private fun refresh() {
        try {
            val out = ArrayList<Area>()
            // The master switch is for these too.
            for (placement in if (Config.enabled) placements() else emptyList()) {
                if (!placement.isEnabled) continue
                val choice = choices[keyOf(placement)] ?: continue
                if (!choice.on) continue
                // Placements leaving out the same profiles share one table.
                val table = tables.getOrPut(choice.off.toSet()) { substitutesTable(choice.off) }
                boxesOf(placement).forEach { out += Area(it, table) }
            }
            val before = areas
            areas = out
            // A placement moved, came or went, or the switch was used: what was drawn before no longer holds.
            if (before.map { it.box to it.substitutes } != out.map { it.box to it.substitutes }) redraw()
        } catch (e: LinkageError) {
            standDown(e)
        } catch (e: RuntimeException) {
            standDown(e)
        }
    }

    /**
     * Each block's substitutes across the profiles not in [off]: everything else in its groups. A
     * group's blocks bring the blocks placed by the same item (a sign its wall sign), which the
     * block grid does not list on their own.
     */
    private fun substitutesTable(off: Set<String>): Map<Block, Set<Block>> {
        val out = HashMap<Block, MutableSet<Block>>()
        for (profile in profiles) {
            if (profile.id in off) continue
            for (picked in profile.groups) {
                val group = picked.flatMapTo(LinkedHashSet()) { block -> blocksByItem[block.asItem()].orEmpty() + block }
                for (block in group) out.getOrPut(block) { LinkedHashSet() } += group.filter { it !== block }
            }
        }
        return out
    }

    private fun standDown(e: Throwable) {
        broken = true
        areas = emptyList()
        Log.error("block substitutes could not read Litematica's placements, so they are off for this session", e)
    }

    private fun boxesOf(placement: SchematicPlacement): List<Bounds> =
        placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.PLACEMENT_ENABLED).values.mapNotNull { box ->
            val a = box.pos1 ?: return@mapNotNull null
            val b = box.pos2 ?: return@mapNotNull null
            Bounds(minOf(a.x, b.x), minOf(a.y, b.y), minOf(a.z, b.z), maxOf(a.x, b.x), maxOf(a.y, b.y), maxOf(a.z, b.z))
        }

    /** Asks Litematica to draw every placement's chunks again, so the overlay follows a change. */
    private fun redraw() {
        try {
            val world = SchematicWorldHandler.getSchematicWorld() ?: return
            for (placement in placements()) {
                for (box in boxesOf(placement)) {
                    for (cx in (box.minX shr 4)..(box.maxX shr 4)) {
                        for (cz in (box.minZ shr 4)..(box.maxZ shr 4)) world.scheduleChunkRenders(cx, cz)
                    }
                }
            }
        } catch (e: LinkageError) {
            Log.warn("could not ask Litematica to redraw after a substitutes change ({})", e.toString())
        }
    }

    // ---- Saving ----

    private fun idOf(block: Block): String = BuiltInRegistries.BLOCK.getKey(block).toString()

    private fun blockOf(id: String): Block? =
        Identifier.tryParse(id)?.let { BuiltInRegistries.BLOCK.getOptional(it).orElse(null) }

    fun load() {
        val path = file
        profiles.clear()
        choices.clear()
        tables.clear()
        try {
            if (Files.notExists(path)) {
                starterProfiles()
                return
            }
            val json = JsonParser.parseString(Files.readString(path)).asJsonObject
            json.getAsJsonArray("profiles")?.forEach { e ->
                val o = e.asJsonObject
                val profile = Profile(o.get("id").asString, o.get("name")?.asString ?: "Profile")
                o.getAsJsonArray("groups")?.forEach { group ->
                    val blocks = blocksOf(group.asJsonArray)
                    val ids = group.asJsonArray.map { it.asString }
                    val unknown = ids.filterTo(LinkedHashSet()) { blockOf(it) == null }
                    if (blocks.size < 2 && unknown.isNotEmpty()) profile.hidden += ids else profile.setGroup(null, blocks, unknown)
                }
                profiles += profile
            }
            json.getAsJsonObject("placements")?.entrySet()?.forEach { (key, value) ->
                val o = value.asJsonObject
                choices[key] = PlacementChoice(
                    o.get("on")?.asBoolean ?: false,
                    o.getAsJsonArray("off")?.mapTo(HashSet()) { it.asString }?.filterTo(HashSet()) { id -> profiles.any { it.id == id } } ?: HashSet(),
                )
            }
        } catch (e: Exception) {
            // Kept beside it, because the next save would otherwise write over all those profiles.
            profiles.clear()
            choices.clear()
            Log.warn("could not read {}; starting with no substitutes, and kept it as {}. ({})", path, SettingsFile.keepAside(path)?.fileName, e.toString())
        }
    }

    /** The first time: an "All glass" profile to show how it goes, every glass block one group and every pane another. */
    private fun starterProfiles() {
        val glass = BuiltInRegistries.BLOCK.filterTo(LinkedHashSet()) { idOf(it).let { id -> id == "minecraft:glass" || id.endsWith("_stained_glass") || id == "minecraft:tinted_glass" } }
        val panes = BuiltInRegistries.BLOCK.filterTo(LinkedHashSet()) { idOf(it).let { id -> id == "minecraft:glass_pane" || id.endsWith("_stained_glass_pane") } }
        newProfile("All glass").apply {
            setGroup(null, glass)
            setGroup(null, panes)
        }
    }

    /** A list of block ids as blocks, leaving out any this game does not have. */
    private fun blocksOf(array: JsonArray): Set<Block> = array.mapNotNullTo(LinkedHashSet()) { blockOf(it.asString) }

    fun save() {
        val path = file
        try {
            val json = JsonObject()
            json.add("profiles", JsonArray().also { array ->
                profiles.forEach { profile ->
                    array.add(JsonObject().apply {
                        addProperty("id", profile.id)
                        addProperty("name", profile.name)
                        add("groups", JsonArray().also { groups ->
                            profile.groups.forEach { group ->
                                groups.add(JsonArray().also { a -> (group.map(::idOf) + profile.missing[group].orEmpty()).forEach(a::add) })
                            }
                            profile.hidden.forEach { ids -> groups.add(JsonArray().also { a -> ids.forEach(a::add) }) }
                        })
                    })
                }
            })
            json.add("placements", JsonObject().also { all ->
                // A placement left as it came (off, no profile left out) is not worth a line.
                choices.filter { (_, c) -> c.on || c.off.isNotEmpty() }.toSortedMap().forEach { (key, c) ->
                    all.add(key, JsonObject().apply {
                        addProperty("on", c.on)
                        add("off", JsonArray().also { array -> c.off.sorted().forEach { array.add(it) } })
                    })
                }
            })
            SettingsFile.write(path, GSON.toJson(json))
        } catch (e: Exception) {
            Log.warn("could not write {}. ({})", path, e.toString())
        }
    }

    private const val REFRESH_TICKS = 10
}
