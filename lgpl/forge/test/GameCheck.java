import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

import com.google.common.collect.ImmutableSetMultimap;
import com.google.common.collect.Multimaps;
import com.google.common.collect.SetMultimap;
import modern189.ports.Headless;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockRedstoneTorch;
import net.minecraft.block.BlockSand;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerEnchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.DummyModContainer;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.ModMetadata;
import net.minecraftforge.fml.common.discovery.ASMDataTable;
import net.minecraftforge.fml.common.discovery.ContainerType;
import net.minecraftforge.fml.common.discovery.ModCandidate;

/** Run by build-forge.ps1 in the game's own classes, without a window: what 0035 and 0036 fix. */
public class GameCheck {
    private static int failed;

    public static void main(String[] args) throws Exception {
        Headless.start();
        World world = Headless.world();
        EntityPlayer player = Headless.player(world);

        ContainerEnchantment table = new ContainerEnchantment(player.inventory, world, new BlockPos(0, 64, 0));
        ItemStack books = new ItemStack(Items.book, 3);
        books.setStackDisplayName("Mine");
        player.inventory.mainInventory[9] = books;
        int from = 0;
        while (table.getSlot(from).getStack() != books) {
            from++;
        }
        table.transferStackInSlot(player, from);
        ItemStack moved = table.getSlot(0).getStack();
        check("one of a stack of named books", "1 Mine, 2 Mine", moved.stackSize + " " + moved.getDisplayName() + ", " + books.stackSize + " " + books.getDisplayName());

        world.setBlockState(new BlockPos(5, 60, 5), Blocks.stone.getDefaultState());
        IBlockState red = Blocks.sand.getDefaultState().withProperty(BlockSand.VARIANT, BlockSand.EnumType.RED_SAND);
        BlockFalling.fallInstantly = true;
        try {
            world.setBlockState(new BlockPos(5, 70, 5), red, 2);
            Blocks.sand.updateTick(world, new BlockPos(5, 70, 5), red, new Random(1));
        } finally {
            BlockFalling.fallInstantly = false;
        }
        check("red sand fallen at once", red, world.getBlockState(new BlockPos(5, 61, 5)));

        Chunk chunk = new Chunk(world, 9, 9);
        int[] heights = new int[256];
        Arrays.fill(heights, 70);
        heights[17] = 64;
        chunk.setHeightMap(heights);
        check("lowest height of a loaded chunk", 64, chunk.getLowestHeight());

        EnchantmentHelper.applyThornEnchantments(player, player);
        EnchantmentHelper.applyArthropodEnchantments(player, player);
        EnchantmentHelper.getEnchantmentModifierDamage(player.getInventory(), DamageSource.causePlayerDamage(player));
        List<String> kept = new ArrayList<String>();
        for (Field field : EnchantmentHelper.class.getDeclaredFields()) {
            field.setAccessible(true);
            Object iterator = field.get(null);
            for (Field inside : iterator.getClass().getDeclaredFields()) {
                inside.setAccessible(true);
                Object value = iterator.getClass().getName().contains("EnchantmentHelper") ? inside.get(iterator) : null;
                if (value == player || value instanceof DamageSource) {
                    kept.add(inside.getName());
                }
            }
        }
        check("entities kept after a hit", Collections.emptyList(), kept);

        Field toggles = BlockRedstoneTorch.class.getDeclaredField("toggles");
        toggles.setAccessible(true);
        check("torches hold no world", true, toggles.get(null) instanceof WeakHashMap);

        annotations();
        closing();
        System.out.println("RESULT game " + (failed == 0 ? "PASS" : "FAIL"));
        System.exit(failed);
    }

    private static void annotations() throws Exception {
        final ASMDataTable table = new ASMDataTable();
        List<ModContainer> mods = new ArrayList<ModContainer>();
        for (int i = 0; i < 100; i++) {
            final File jar = new File("mods/mod" + i / 2 + ".jar"); // two mods in each
            ModCandidate candidate = new ModCandidate(jar, jar, ContainerType.JAR);
            for (int a = 0; a < (i % 7 == 0 ? 0 : 200); a++) {
                table.addASMData(candidate, "Annotation" + a % 9, "a/Class" + i + "_" + a, "x", null);
            }
            ModMetadata data = new ModMetadata();
            data.modId = "mod" + i;
            mods.add(new DummyModContainer(data) {
                @Override
                public File getSource() {
                    return jar;
                }
            });
            table.addContainer(mods.get(i));
        }
        final ModContainer none = new DummyModContainer(new ModMetadata());
        table.addContainer(none);
        Field all = ASMDataTable.class.getDeclaredField("globalAnnotationData");
        all.setAccessible(true);
        @SuppressWarnings("unchecked")
        SetMultimap<String, ASMDataTable.ASMData> global = (SetMultimap<String, ASMDataTable.ASMData>) all.get(table);
        long start = System.nanoTime();
        table.getAnnotationsFor(mods.get(0));
        long now = System.nanoTime() - start, before = 0;
        boolean same = table.getAnnotationsFor(none).isEmpty();
        for (final ModContainer mod : mods) {
            start = System.nanoTime();
            Map<String, ?> old = ImmutableSetMultimap.copyOf(Multimaps.filterValues(global, data -> mod.getSource().equals(data.getCandidate().getModContainer()))).asMap();
            before += System.nanoTime() - start;
            same &= old.equals(table.getAnnotationsFor(mod).asMap()) && new ArrayList<Object>(old.keySet()).equals(new ArrayList<Object>(table.getAnnotationsFor(mod).keySet()));
        }
        check("annotations of each mod", true, same);
        System.out.println("annotations of 100 mods: " + now / 1000 + " us, one mod after the other " + before / 1000 + " us");
    }

    /** A closed game ends, also after a world that did not start: crashed(null), from IntegratedServer.finalTick. */
    private static void closing() throws Exception {
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Minecraft game = (Minecraft) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Minecraft.class);
        game.crashed(null);
        System.setSecurityManager(new SecurityManager() {
            @Override
            public void checkExit(int status) {
                throw new SecurityException("exit " + status);
            }

            @Override
            public void checkPermission(java.security.Permission permission) {
            }
        });
        try {
            game.shutdownMinecraftApplet();
            check("a closed game ends", "exit 0", "the method came back");
        } catch (RuntimeException e) {
            check("a closed game ends", "exit 0", e.getMessage());
        } finally {
            System.setSecurityManager(null);
        }
    }

    private static void check(String what, Object expected, Object got) {
        if (!expected.equals(got)) {
            failed++;
            System.out.println("FAIL " + what + ": " + got + ", not " + expected);
        }
    }
}
