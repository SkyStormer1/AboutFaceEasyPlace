package com.skystormer.aboutfaceeasyplace.test;

import com.skystormer.aboutfaceeasyplace.Substitutions;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The substitutes file, with blocks in it that this game does not have: they stay with their group as
 * it is changed, and go when it goes. A file that does not read is kept beside the ones kept before.
 */
public class SettingsGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("SettingsGameTest");
    private static final Substitutions SUBS = Substitutions.INSTANCE;

    @Override
    public void runTest(ClientGameTestContext context) {
        List<String> failures = new ArrayList<>();
        context.runOnClient(c -> {
            Path file = FabricLoader.getInstance().getConfigDir().resolve("aboutfaceeasyplace-substitutions.json");
            try {
                byte[] before = Files.exists(file) ? Files.readAllBytes(file) : null;
                String three = "[\"minecraft:stone\",\"minecraft:dirt\",\"gone:block\"]";

                load(file, three);
                check(failures, "left alone", save(file), three);

                load(file, three);
                profile().setGroup(0, Set.of(Blocks.STONE, Blocks.COBBLESTONE));
                profile().setGroup(null, Set.of(Blocks.DIRT, Blocks.GRAVEL));
                String saved = save(file);
                if (saved.split("gone:block", -1).length != 2) failures.add("not in one group only: " + saved);
                SUBS.load();
                if (profile().getGroups().size() != 2) failures.add("the two groups came back as " + profile().getGroups());

                load(file, three);
                profile().removeGroup(0);
                check(failures, "removed", save(file), "");

                load(file, three);
                profile().setGroup(0, Set.of(Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS));
                if (save(file).contains("gone:block")) failures.add("in a group with none of its blocks");

                String one = "[\"minecraft:stone\",\"gone:block\"]";
                load(file, one);
                if (!profile().getGroups().isEmpty()) failures.add("a group of one block: " + profile().getGroups());
                check(failures, "with one block left", save(file), one);
                profile().clear();
                check(failures, "reset", save(file), "");

                Path first = file.resolveSibling(file.getFileName() + ".broken");
                Path second = file.resolveSibling(file.getFileName() + ".broken-2");
                Files.deleteIfExists(first);
                Files.deleteIfExists(second);
                for (String text : List.of("not json 1", "not json 2")) {
                    Files.writeString(file, text);
                    SUBS.load();
                }
                if (!Files.readString(first).equals("not json 1") || !Files.readString(second).equals("not json 2")) failures.add("unreadable files not kept");
                Files.delete(first);
                Files.delete(second);

                if (before == null) Files.deleteIfExists(file);
                else Files.write(file, before);
                SUBS.load();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        failures.forEach(f -> LOG.error("FAILED: {}", f));
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " settings failures, first: " + failures.get(0));
        LOG.info("ALL CHECKS PASSED");
    }

    private static Substitutions.Profile profile() {
        return SUBS.getProfiles().getFirst();
    }

    private static void load(Path file, String group) throws IOException {
        Files.writeString(file, "{\"profiles\":[{\"id\":\"profile1\",\"name\":\"Test\",\"groups\":[" + group + "]}],\"placements\":{}}");
        SUBS.load();
    }

    /** What is in the groups of the file, once saved. */
    private static String save(Path file) throws IOException {
        SUBS.save();
        String text = Files.readString(file).replaceAll("\\s", "");
        return text.substring(text.indexOf("\"groups\":[") + 10, text.indexOf("]}],\"placements\""));
    }

    private static void check(List<String> failures, String what, String is, String wanted) {
        if (!is.equals(wanted)) failures.add(what + ": " + is + ", wanted " + wanted);
    }
}
