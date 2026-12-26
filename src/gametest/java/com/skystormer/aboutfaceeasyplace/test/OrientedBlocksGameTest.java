package com.skystormer.aboutfaceeasyplace.test;

import com.skystormer.aboutfaceeasyplace.Config;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.level.block.state.properties.Half;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Blocks placed one after another on a dedicated server, as a player building would: those that read the
 * head, every way round, each right after one that needed it turned elsewhere, and those that are used
 * once they are down.
 */
public class OrientedBlocksGameTest implements FabricClientGameTest {

    private static final Logger LOG = LoggerFactory.getLogger("OrientedBlocksGameTest");
    private static final int Y = 100;
    private static final int COLUMNS = 6;

    private static List<BlockState> wanted() {
        List<BlockState> out = new ArrayList<>();
        for (Block block : new Block[]{Blocks.PISTON, Blocks.OBSERVER, Blocks.DISPENSER, Blocks.BARREL}) {
            for (Direction facing : Direction.values()) out.add(block.defaultBlockState().setValue(BlockStateProperties.FACING, facing));
        }
        for (FrontAndTop way : new FrontAndTop[]{FrontAndTop.NORTH_UP, FrontAndTop.SOUTH_UP, FrontAndTop.DOWN_EAST, FrontAndTop.UP_WEST, FrontAndTop.EAST_UP, FrontAndTop.WEST_UP}) {
            out.add(Blocks.CRAFTER.defaultBlockState().setValue(BlockStateProperties.ORIENTATION, way));
        }
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            out.add(Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.OPEN, true));
        }
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            out.add(Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.DELAY, 3));
        }
        out.add(Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST).setValue(BlockStateProperties.MODE_COMPARATOR, ComparatorMode.SUBTRACT));
        out.add(Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH).setValue(BlockStateProperties.HALF, Half.TOP).setValue(BlockStateProperties.OPEN, true));
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            out.add(Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.HALF, Half.TOP));
            out.add(Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
        }
        return out;
    }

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

    private static BlockPos at(int i) {
        return new BlockPos(i % COLUMNS * 3, Y, i / COLUMNS * 4);
    }

    private static void run(ClientGameTestContext context, TestServerContext server) {
        List<BlockState> wanted = wanted();
        int depth = at(wanted.size()).getZ() + 4;
        int width = COLUMNS * 3;
        server.runCommand("gamemode survival @a");
        server.runCommand("fill -4 " + (Y - 1) + " -4 " + width + " " + (Y - 1) + " " + depth + " stone");
        server.runCommand("fill -4 " + Y + " -4 " + width + " " + (Y + 4) + " " + depth + " air");
        server.runCommand("tp @a 5 " + Y + " -3 0 30");
        context.waitTicks(20);
        context.runOnClient(c -> {
            Config.setVerboseLogging(true);
            BlockPos origin = new BlockPos(0, Y, 0);
            AreaSelection area = new AreaSelection();
            area.setName("oriented test");
            area.addSubRegionBox(new Box(origin, new BlockPos(width, Y, depth), "grid"), false);
            LitematicaSchematic schematic = LitematicaSchematic.createEmptySchematic(area, "test");
            LitematicaBlockStateContainer grid = schematic.getSubRegionContainer("grid");
            for (int i = 0; i < wanted.size(); i++) grid.set(at(i).getX(), 0, at(i).getZ(), wanted.get(i));
            DataManager.getSchematicPlacementManager().addSchematicPlacement(
                    SchematicPlacement.createFor(schematic, origin, "oriented test", true, true), false);
        });
        context.waitTicks(40);

        Block last = null;
        for (int i = 0; i < wanted.size(); i++) {
            Block block = wanted.get(i).getBlock();
            if (block != last) {
                server.runCommand("clear @a");
                server.runCommand("give @a " + BuiltInRegistries.BLOCK.getKey(block) + " 16");
                context.waitTicks(4);
                last = block;
            }
            // Repeaters and comparators are flat; a gate and the upper half of the rest are not.
            boolean flat = block == Blocks.REPEATER || block == Blocks.COMPARATOR;
            AxisBlocksGameTest.place(context, server, at(i).getX(), at(i).getZ(), i % 2 == 1, flat ? 30 : 21);
        }
        context.waitTicks(40);

        List<String> failures = new ArrayList<>();
        for (int i = 0; i < wanted.size(); i++) {
            BlockPos pos = at(i);
            BlockState real = server.computeOnServer(s -> s.overworld().getBlockState(pos));
            BlockState client = context.computeOnClient(c -> c.level.getBlockState(pos));
            if (real != wanted.get(i)) failures.add("wanted " + wanted.get(i) + ", got " + real);
            else if (client != real) failures.add("the client has " + client + " for " + real);
        }
        // Back to looking where the player looks, as soon as nothing is being placed any more.
        float[] heads = server.computeOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            return new float[]{player.getYRot(), player.getXRot()};
        });
        float[] own = context.computeOnClient(c -> new float[]{c.player.getYRot(), c.player.getXRot()});
        if (Math.abs(net.minecraft.util.Mth.wrapDegrees(heads[0] - own[0])) > 1 || Math.abs(heads[1] - own[1]) > 1) {
            failures.add("the server still has the player looking at " + heads[0] + ", " + heads[1] + " and not " + own[0] + ", " + own[1]);
        }

        LOG.info("{} blocks placed, {} wrong", wanted.size(), failures.size());
        failures.forEach(f -> LOG.error("FAILED: {}", f));
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " failures, first: " + failures.get(0));
        LOG.info("ALL CHECKS PASSED");
    }
}
