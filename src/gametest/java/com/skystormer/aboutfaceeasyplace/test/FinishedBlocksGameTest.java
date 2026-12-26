package com.skystormer.aboutfaceeasyplace.test;

import com.skystormer.aboutfaceeasyplace.Aligner;
import com.skystormer.aboutfaceeasyplace.Config;
import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * What must not be placed, on a dedicated server: another candle, layer or leaf on a block that has as
 * many as the schematic, a bed from its head, and a vine on a wall the schematic has bare.
 */
public class FinishedBlocksGameTest implements FabricClientGameTest {

    private static final Logger LOG = LoggerFactory.getLogger("FinishedBlocksGameTest");
    private static final int Y = 100;

    /** Each comes several to a space, with how many the schematic has. */
    private static final BlockState[] STACKED = {
            Blocks.CANDLE.defaultBlockState(),
            Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 2),
            Blocks.SNOW.defaultBlockState(),
            Blocks.SNOW.defaultBlockState().setValue(BlockStateProperties.LAYERS, 3),
            Blocks.LEAF_LITTER.defaultBlockState(),
            Blocks.SEA_PICKLE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false),
    };

    @Override
    public void runTest(ClientGameTestContext context) {
        Properties properties = new Properties();
        properties.setProperty("spawn-protection", "0");
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties);
             TestDedicatedServerConnection connection = server.connect()) {
            connection.waitForChunksRender();
            run(context, server);
        }
    }

    private static void run(ClientGameTestContext context, TestServerContext server) {
        List<String> failures = new ArrayList<>();
        server.runCommand("gamemode survival @a");
        int depth = STACKED.length * 4;
        server.runCommand("fill -4 " + (Y - 1) + " -4 16 " + (Y - 1) + " " + depth + " stone");
        server.runCommand("fill -4 " + Y + " -4 16 " + (Y + 4) + " " + depth + " air");
        server.runCommand("tp @a 5 " + Y + " -3 0 30");
        // Two walls round one corner, for the vines.
        server.runCommand("setblock 8 " + (Y + 1) + " 1 stone");
        server.runCommand("setblock 9 " + (Y + 1) + " 0 stone");
        context.waitTicks(20);
        context.runOnClient(c -> Config.setVerboseLogging(true));

        failures.addAll(context.computeOnClient(c -> plans(c.player)));

        context.runOnClient(c -> {
            BlockPos origin = new BlockPos(0, Y, 0);
            AreaSelection area = new AreaSelection();
            area.setName("finished test");
            area.addSubRegionBox(new Box(origin, new BlockPos(1, Y, depth), "line"), false);
            LitematicaSchematic schematic = LitematicaSchematic.createEmptySchematic(area, "test");
            LitematicaBlockStateContainer line = schematic.getSubRegionContainer("line");
            for (int i = 0; i < STACKED.length; i++) line.set(0, 0, i * 4, STACKED[i]);
            DataManager.getSchematicPlacementManager().addSchematicPlacement(
                    SchematicPlacement.createFor(schematic, origin, "finished test", true, true), false);
            Configs.Generic.EASY_PLACE_MODE.setBooleanValue(true);
        });
        context.waitTicks(40);

        for (int i = 0; i < STACKED.length; i++) {
            BlockState wanted = STACKED[i];
            BlockPos pos = new BlockPos(0, Y, i * 4);
            server.runCommand("setblock 0 " + Y + " " + i * 4 + " " + spelled(wanted));
            server.runCommand("clear @a");
            server.runCommand("give @a " + BuiltInRegistries.BLOCK.getKey(wanted.getBlock()) + " 16");
            server.runCommand("tp @a 0.5 " + Y + " " + (i * 4 - 1.5) + " 0 40");
            context.waitTicks(15);
            // The key held on a block that is finished, as on the way to the next one.
            for (int click = 0; click < 4; click++) {
                context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atBottomCenterOf(pos).add(0, 0.1, 0), Direction.UP, pos, false)));
                context.waitTicks(3);
            }
            context.waitTicks(10);
            BlockState real = server.computeOnServer(s -> s.overworld().getBlockState(pos));
            if (real != wanted) failures.add("finished " + wanted + " became " + real);
            LOG.info("finished {}: {} after four clicks", wanted, real);
        }

        failures.forEach(f -> LOG.error("FAILED: {}", f));
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " failures, first: " + failures.get(0));
        LOG.info("ALL CHECKS PASSED");
    }

    /** {@code minecraft:candle[candles=2]}, as a command takes it. */
    private static String spelled(BlockState state) {
        StringBuilder out = new StringBuilder(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()).append('[');
        state.getProperties().forEach(p -> out.append(out.charAt(out.length() - 1) == '[' ? "" : ",").append(p.getName()).append('=').append(name(state, p)));
        return out.append(']').toString();
    }

    private static <T extends Comparable<T>> String name(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static List<String> plans(LocalPlayer player) {
        List<String> failures = new ArrayList<>();

        BlockPos bed = new BlockPos(5, Y, 0);
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState foot = block.defaultBlockState();
            if (!foot.hasProperty(BlockStateProperties.BED_PART)) continue;
            BlockState head = foot.setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
            Aligner.Outcome fromHead = plan(player, block, bed, head, Direction.UP);
            if (!(fromHead instanceof Aligner.Outcome.Unsolvable)) failures.add("a bed from its head: " + fromHead);
            Aligner.Outcome fromFoot = plan(player, block, bed, foot.setValue(BlockStateProperties.BED_PART, BedPart.FOOT), Direction.UP);
            if (!(fromFoot instanceof Aligner.Outcome.Aligned)) failures.add("a bed from its foot: " + fromFoot);
        }

        // Walls to the south and east of it. Which it grows on depends on where you look.
        BlockPos corner = new BlockPos(8, Y + 1, 0);
        for (Block block : new Block[]{Blocks.VINE, Blocks.GLOW_LICHEN}) {
            for (Direction wall : new Direction[]{Direction.SOUTH, Direction.EAST}) {
                BlockState wanted = block.defaultBlockState().setValue(face(wall), true);
                for (Direction clicked : new Direction[]{Direction.NORTH, Direction.WEST}) {
                    Aligner.Outcome outcome = plan(player, block, corner, wanted, clicked);
                    boolean right = outcome instanceof Aligner.Outcome.Aligned aligned && aligned.getExpected() == wanted;
                    if (!right) failures.add(block + " on the " + wall + " wall, clicked on " + clicked + ": " + outcome);
                }
            }
            BlockState bare = block.defaultBlockState().setValue(BlockStateProperties.WEST, true);
            Aligner.Outcome outcome = plan(player, block, corner, bare, Direction.NORTH);
            if (!(outcome instanceof Aligner.Outcome.Unsolvable)) failures.add(block + " with no wall where it is wanted: " + outcome);
        }
        return failures;
    }

    private static net.minecraft.world.level.block.state.properties.BooleanProperty face(Direction direction) {
        return direction == Direction.SOUTH ? BlockStateProperties.SOUTH : BlockStateProperties.EAST;
    }

    private static Aligner.Outcome plan(LocalPlayer player, Block block, BlockPos at, BlockState wanted, Direction face) {
        Vec3 point = Vec3.atCenterOf(at).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        return Aligner.INSTANCE.plan(player, InteractionHand.MAIN_HAND, new ItemStack(block), new BlockHitResult(point, face, at, false),
                AxisBlocksGameTest.only(at, wanted), new Aligner.Rotation(player.getYRot(), player.getXRot()), List.of(player.getYRot()));
    }
}
